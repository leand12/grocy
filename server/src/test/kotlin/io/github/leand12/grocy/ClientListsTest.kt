package io.github.leand12.grocy

import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.ClientKind
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.MemorySessionStorage
import io.github.leand12.grocy.client.data.RoomRowStore
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.houseDatabase
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.ktor.client.call.body
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** As listas escritas pelo client-data, sem rede e com rede, contra o servidor de teste (docs/lista-de-compras.md). */
class ClientListsTest {

    private val server = "http://localhost"

    private class Phone(val account: Account, val store: HouseStore, val sync: Sync, val lists: ShoppingLists) {
        val house: House get() = store.house.value!!
        fun item(text: String) = house.shoppingListItems.values.single { it.freeText == text }
    }

    /** Um telemóvel que já entrou. As escritas ficam na outbox até um [Sync.sync], como sem rede. */
    private suspend fun ApiTest.phone(name: String = "Pixel 8a", now: (() -> Long)? = null): Phone {
        val store = HouseStore(RoomRowStore(houseDatabase()))
        val account = Account(client, ClientKind.Device(name, allowHttp = true), MemorySessionStorage(), store)
        account.signIn(server, "leandro", PASSWORD)
        val sync = if (now == null) Sync(account, store) else Sync(account, store, now)
        sync.pull()
        return Phone(account, store, sync, ShoppingLists(account, store, sync))
    }

    private suspend fun ApiTest.serverItems(): List<ShoppingListItemDto> =
        client.get("/api/v1/shopping-list-items") { bearer(deviceLogin().token) }.body()

    @Test
    fun `o que se faz sem rede aparece logo e chega ao servidor no push seguinte`() = apiTest {
        setup()
        val phone = phone()
        phone.lists.createList("Supermercado")
        val listId = phone.house.shoppingLists.values.single().id
        phone.lists.addItem(listId, freeText = "Guardanapos")
        phone.lists.addItem(listId, freeText = "Pão", inCart = true)

        // Ainda sem push: o telemóvel já mostra tudo, e o servidor ainda não tem nada.
        assertEquals(setOf("Guardanapos", "Pão"), phone.house.shoppingListItems.values.map { it.freeText }.toSet())
        assertTrue(phone.item("Pão").inCart)
        assertEquals(3, phone.store.pendingCount.value)
        assertTrue(serverItems().isEmpty())

        phone.sync.sync()
        assertEquals(0, phone.store.pendingCount.value)
        val pao = serverItems().single { it.freeText == "Pão" }
        assertTrue(pao.inCart)
        assertEquals(pao, phone.item("Pão"))
    }

    @Test
    fun `duas pessoas mexem em grupos diferentes do mesmo item e ficam as duas alterações`() = apiTest {
        setup()
        val leandro = phone("Pixel 8a")
        leandro.lists.createList("Mercado")
        leandro.lists.addItem(leandro.house.shoppingLists.values.single().id, freeText = "Tomate")
        leandro.sync.sync()
        val ana = phone("Pixel 7")

        leandro.lists.setInCart(leandro.item("Tomate").id, true)
        ana.lists.setNote(ana.item("Tomate").id, "maduros")
        leandro.sync.sync()
        ana.sync.sync()
        leandro.sync.sync()

        for (phone in listOf(leandro, ana)) {
            assertTrue(phone.item("Tomate").inCart)
            assertEquals("maduros", phone.item("Tomate").note)
        }
    }

    @Test
    fun `apagar ganha a uma edição feita depois`() = apiTest {
        setup()
        val leandro = phone("Pixel 8a")
        leandro.lists.createList("Mercado")
        leandro.lists.addItem(leandro.house.shoppingLists.values.single().id, freeText = "Bananas")
        leandro.sync.sync()
        val ana = phone("Pixel 7")
        val id = leandro.item("Bananas").id

        leandro.lists.delete(id)
        ana.lists.setNote(id, "maduras")
        leandro.sync.sync()
        ana.sync.sync()

        assertFalse(id in ana.house.shoppingListItems)
        assertTrue(serverItems().isEmpty())
    }

    @Test
    fun `um telemóvel com o relógio atrasado ganha na mesma a uma alteração que já viu`() = apiTest {
        setup()
        val future = phone("Pixel 7", now = { 4_000_000_000_000 })
        future.lists.createList("Mercado")
        future.lists.addItem(future.house.shoppingLists.values.single().id, freeText = "Ovos")
        future.lists.setInCart(future.item("Ovos").id, true)
        future.sync.sync()

        // Este telemóvel vive em 1970, mas já viu o carimbo do outro: o seu "desriscar" ganha.
        val late = phone("Pixel 8a", now = { 1_000 })
        late.lists.setInCart(late.item("Ovos").id, false)
        late.sync.sync()

        assertFalse(serverItems().single().inCart)
    }

    @Test
    fun `na web as escritas vão direto à API, com o cookie`() = apiTest {
        setup()
        val cookies = AcceptAllCookiesStorage()
        val browser = client.config { install(HttpCookies) { storage = cookies } }
        val store = HouseStore(RoomRowStore(houseDatabase()))
        val web = Account(browser, ClientKind.Web(server), MemorySessionStorage(), store)
        web.signIn(server, "leandro", PASSWORD)
        val sync = Sync(web, store)
        val lists = ShoppingLists(web, store, sync)

        lists.createList("Supermercado")
        val listId = store.house.value!!.shoppingLists.values.single().id
        lists.addItem(listId, freeText = "Detergente")
        val item = store.house.value!!.shoppingListItems.values.single()
        lists.setInCart(item.id, true)

        assertEquals(0, store.pendingCount.value)
        assertTrue(serverItems().single().inCart)
        assertTrue(store.house.value!!.shoppingListItems.getValue(item.id).inCart)
    }
}
