package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.AccountState
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.ClientKind
import io.github.leand12.grocy.client.data.HouseSettings
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.InvalidServer
import io.github.leand12.grocy.client.data.MemorySessionStorage
import io.github.leand12.grocy.client.data.Preparation
import io.github.leand12.grocy.client.data.RoomRowStore
import io.github.leand12.grocy.client.data.SessionExpired
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.houseDatabase
import io.github.leand12.grocy.settings.SettingsDto
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.delete
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** O módulo client-data, como o usa a app, contra o servidor de teste (docs/clientes.md, Testes). */
class ClientTest {

    private val server = "http://localhost"

    private class Device(val account: Account, val store: HouseStore, val sync: Sync, val sessions: MemorySessionStorage)

    /** Um telemóvel acabado de instalar: a casa guardada num Room em memória. */
    private fun ApiTest.device(sessions: MemorySessionStorage = MemorySessionStorage()): Device {
        val store = HouseStore(RoomRowStore(houseDatabase()))
        val account = Account(client, ClientKind.Device("Pixel 8a", allowHttp = true), sessions, store)
        return Device(account, store, Sync(account, store), sessions)
    }

    @Test
    fun `primeira utilização cria o primeiro utilizador, entra e descarrega a casa`() = apiTest {
        val phone = device()
        phone.account.restore()
        assertEquals(AccountState.SignedOut(null, null), phone.account.current.value)

        val server = phone.account.checkServer("http://localhost/")
        assertTrue(phone.account.setupRequired(server))
        phone.account.setup(server, SETUP_CODE, "leandro", "Leandro", PASSWORD)
        assertEquals("leandro", (phone.account.current.value as AccountState.SignedIn).user.username)

        val house = phone.sync.pull()
        assertTrue(house.cursor > 0)
        assertEquals(11, house.units.size)
        assertEquals(listOf("leandro"), house.users.values.map { it.username })
        assertTrue(phone.sync.isEmpty(house))
    }

    @Test
    fun `um código de configuração errado vem com o código do erro`() = apiTest {
        val phone = device()
        val failure = assertThrows<ApiFailure> { phone.account.setup(server, "AAAA-AAAA-AAAA-AAAA", "leandro", "Leandro", PASSWORD) }
        assertEquals("invalid_setup_code", failure.code)
    }

    @Test
    fun `o endereço tem de ser HTTPS, a não ser numa versão de desenvolvimento`() = apiTest {
        val release = Account(client, ClientKind.Device("Pixel 8a", allowHttp = false), MemorySessionStorage(), HouseStore(RoomRowStore(houseDatabase())))
        assertEquals("https://casa.exemplo.pt", release.checkServer(" https://casa.exemplo.pt/ "))
        assertEquals(InvalidServer.Reason.NotHttps, assertThrows<InvalidServer> { release.checkServer("http://casa.exemplo.pt") }.reason)
        assertEquals(InvalidServer.Reason.NotUrl, assertThrows<InvalidServer> { release.checkServer("casa.exemplo.pt") }.reason)
    }

    @Test
    fun `depois do primeiro pull só vem o que mudou, incluindo o que foi apagado`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val first = phone.sync.pull()

        val fridge = phone.account.api().createNamed("/locations", NamedItemInput("Frigorífico"))
        val second = phone.sync.pull()
        assertTrue(second.cursor > first.cursor)
        assertEquals(listOf("Frigorífico"), second.locations.values.map { it.name })

        val token = phone.sessions.load()!!.token!!
        assertEquals(HttpStatusCode.NoContent, client.delete("/api/v1/locations/${fridge.id}") { bearer(token) }.status)
        assertTrue(phone.sync.pull().locations.isEmpty())
    }

    @Test
    fun `um token revogado volta à entrada sem apagar a casa`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        phone.account.api().createNamed("/stores", NamedItemInput("Mercado"))
        val house = phone.sync.pull()

        val session = phone.sessions.load()!!
        client.delete("/api/v1/auth/tokens/${session.tokenId}") { bearer(session.token!!) }
        assertThrows<SessionExpired> { phone.sync.pull() }

        assertEquals(AccountState.SignedOut(server, "leandro", expired = true), phone.account.current.value)
        assertEquals(house, phone.store.house.value)

        phone.account.signIn(server, "leandro", PASSWORD)
        assertEquals(house.stores, phone.sync.pull().stores)
    }

    @Test
    fun `as definições da casa gravam-se e chegam à casa guardada`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        assertEquals(5, phone.sync.pull().settings.dueSoonDays)

        HouseSettings(phone.account, phone.sync).save(SettingsDto(dueSoonDays = 3))
        assertEquals(3, phone.store.house.value!!.settings.dueSoonDays)
    }

    @Test
    fun `a sessão guardada volta ao arrancar, sem precisar de rede`() = apiTest {
        setup()
        val sessions = MemorySessionStorage()
        device(sessions).account.signIn(server, "leandro", PASSWORD)

        val restarted = device(sessions)
        restarted.account.restore()
        assertEquals("leandro", (restarted.account.current.value as AccountState.SignedIn).user.username)
    }

    @Test
    fun `entrar noutro servidor esquece a casa anterior`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        assertTrue(phone.sync.pull().cursor > 0)

        // O servidor de teste só responde em localhost; com a porta escrita, o endereço já é outro.
        phone.account.signIn("http://localhost:80", "leandro", PASSWORD)
        assertEquals(0, phone.store.load().cursor)
    }

    @Test
    fun `preparar a casa cria as refeições, as localizações, as lojas e a primeira lista`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        assertTrue(phone.sync.isEmpty(phone.sync.pull()))

        val house = phone.sync.prepare(
            Preparation(listOf("Pequeno-almoço", "Almoço", "Jantar"), listOf("Frigorífico", "Despensa"), listOf("Mercado"), "Compras"),
        )

        assertEquals(listOf("Pequeno-almoço", "Almoço", "Jantar"), phone.account.api().mealSlots().map { it.name })
        assertEquals(listOf("Frigorífico", "Despensa"), house.locations.values.sortedBy { it.sortOrder }.map { it.name })
        assertEquals(listOf("Mercado"), house.stores.values.map { it.name })
        assertEquals(listOf("Compras"), house.shoppingLists.values.map { it.name })
        assertFalse(phone.sync.isEmpty(house))
    }

    @Test
    fun `na web entra-se com o cookie, que vale também para o pull`() = apiTest {
        setup()
        val cookies = AcceptAllCookiesStorage()
        val browser = client.config { install(HttpCookies) { storage = cookies } }
        val store = HouseStore(RoomRowStore(houseDatabase()))
        val web = Account(browser, ClientKind.Web(server), MemorySessionStorage(), store)
        web.restore()
        assertEquals(AccountState.SignedOut(server, null), web.current.value)

        web.signIn(server, "leandro", PASSWORD)
        assertEquals(11, Sync(web, store).pull().units.size)

        // A página recarregada: o cookie continua lá, e o servidor reconhece-o.
        val reloaded = Account(browser, ClientKind.Web(server), MemorySessionStorage(), HouseStore(RoomRowStore(houseDatabase())))
        reloaded.restore()
        assertEquals("leandro", (reloaded.current.value as AccountState.SignedIn).user.username)
    }
}
