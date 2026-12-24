package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.AccountState
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.ApiFailure
import io.github.leand12.grocy.client.data.BatchKind
import io.github.leand12.grocy.client.data.BatchSummary
import io.github.leand12.grocy.client.data.Catalog
import io.github.leand12.grocy.client.data.CategorySeed
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.ClientKind
import io.github.leand12.grocy.client.data.CodeLookup
import io.github.leand12.grocy.client.data.Devices
import io.github.leand12.grocy.client.data.HouseSettings
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.InvalidServer
import io.github.leand12.grocy.client.data.MealRef
import io.github.leand12.grocy.client.data.MemorySessionStorage
import io.github.leand12.grocy.client.data.MissingItem
import io.github.leand12.grocy.client.data.NamedKind
import io.github.leand12.grocy.client.data.NewProduct
import io.github.leand12.grocy.client.data.OffLookup
import io.github.leand12.grocy.client.data.People
import io.github.leand12.grocy.client.data.Plan
import io.github.leand12.grocy.client.data.Preparation
import io.github.leand12.grocy.client.data.ProductSeed
import io.github.leand12.grocy.client.data.Recipes
import io.github.leand12.grocy.client.data.RoomRowStore
import io.github.leand12.grocy.client.data.SessionExpired
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.data.isOpen
import io.github.leand12.grocy.client.data.converter
import io.github.leand12.grocy.client.data.doneMeal
import io.github.leand12.grocy.client.data.houseDatabase
import io.github.leand12.grocy.client.data.isActiveOn
import io.github.leand12.grocy.client.data.lotsInUse
import io.github.leand12.grocy.client.data.quickAmount
import io.github.leand12.grocy.client.data.shortfall
import io.github.leand12.grocy.client.data.shownImageId
import io.github.leand12.grocy.client.data.summary
import io.github.leand12.grocy.client.data.total
import io.github.leand12.grocy.client.data.weekOf
import io.github.leand12.grocy.off.OffProduct
import io.github.leand12.grocy.off.OpenFoodFacts
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.plan.RotationInput
import io.github.leand12.grocy.recipes.IngredientInput
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.MissingDto
import io.github.leand12.grocy.stock.PurchaseInput
import io.github.leand12.grocy.stock.TransferInput
import io.github.leand12.grocy.units.Quantity
import io.ktor.client.call.body
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.junit.jupiter.api.Assertions.assertArrayEquals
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
    fun `as operações de stock devolvem o batch, e o pull traz os lotes como ficaram`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val api = phone.account.api()
        val fridge = api.createNamed("/locations", NamedItemInput("Frigorífico"))
        val litre = phone.sync.pull().units.values.single { it.code == "l" }
        val milk = api.createProduct(ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = litre.id)).product
        val carton = api.createBarcode(milk.id, BarcodeInput("5601234000011", packQty = "1000"))
        val stock = Stock(phone.account, phone.sync)

        val purchase = stock.purchase(PurchaseInput(milk.id, qty = "2000", barcodeId = carton.id))
        val bought = purchase.summary()
        assertEquals(BatchSummary(BatchKind.Purchase, listOf(milk.id), Quantity.parse("2000"), null, null, purchase.lots.map { it.id }), bought)
        assertEquals(Quantity.parse("2000"), phone.store.house.value!!.total(milk.id))

        val moved = stock.transfer(TransferInput(milk.id, fridge.id, qty = "500")).summary()
        assertEquals(Triple(BatchKind.Transfer, Quantity.parse("500"), fridge.id), Triple(moved.kind, moved.amount, moved.locationId))

        val house = phone.store.house.value!!
        // Mudar 500 ml abriu o pacote, dos dois lados; o botão rápido acaba primeiro um aberto, com 500 ml.
        assertEquals(2, house.lotsInUse(milk.id).count { it.isOpen })
        val first = house.lotsInUse(milk.id).first()
        val consumed = stock.consume(ConsumeInput(milk.id, qty = house.quickAmount(milk, first).toString(), lotId = first.id))
        assertEquals(BatchKind.Consume to Quantity.parse("500"), consumed.summary().let { it.kind to it.amount })
        assertEquals(Quantity.parse("1500"), phone.store.house.value!!.total(milk.id))

        stock.undo(consumed.id)
        assertEquals(Quantity.parse("2000"), phone.store.house.value!!.total(milk.id))
        // O histórico mostra o consumo desfeito em cima, marcado como tal.
        val history = stock.history()
        assertEquals(listOf(BatchKind.Consume, BatchKind.Transfer, BatchKind.Purchase), history.map { it.summary().kind })
        assertTrue(history.first().undoneAt != null)
    }

    @Test
    fun `o plano junta a rotação e as alterações pontuais, com o nome das refeições e das receitas`() = apiTest {
        val token = firstUserToken()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val api = phone.account.api()
        val lunch = api.createNamed("/meal-slots", NamedItemInput("Almoço"))
        val dinner = api.createNamed("/meal-slots", NamedItemInput("Jantar", sortOrder = 1))
        val recipe = client.post("/api/v1/recipes") { bearer(token); json(RecipeInput("Arroz de tomate", servings = "2")) }.body<RecipeDto>()
        val plan = Plan(phone.account)
        val today = LocalDate.parse(TODAY.toString())

        // Uma rotação de duas semanas que começou na segunda passada: hoje, domingo, é a semana A.
        val winter = plan.createRotation(RotationInput("Inverno", weekCount = 2, startsOn = "2026-11-23"))
        plan.changeCell(winter.id, week = 0, weekday = 7, slotId = dinner.id, entries = listOf(MealEntryInput("recipe", recipeId = recipe.id, servings = "4")))
        val summary = plan.rotations().single()
        assertTrue(summary.isActiveOn(today))
        assertEquals(listOf(0, 1, 0), listOf(0, 7, 14).map { summary.weekOf(today.plus(DatePeriod(days = it))) })

        // O almoço muda só hoje.
        plan.changeDay(today, lunch.id, listOf(MealEntryInput("note", note = "Em casa da avó")))
        var day = plan.days(today, today)
        assertEquals(listOf("Almoço" to "override", "Jantar" to "rotation"), day.cells.map { day.slot(it.slotId)!!.name to it.source })
        assertEquals(mapOf(recipe.id to "Arroz de tomate"), day.recipes)

        // O jantar fica saltado, e o almoço volta à rotação, que não tem nada para ele.
        plan.changeDay(today, dinner.id, emptyList())
        plan.backToRotation(today, lunch.id)
        day = plan.days(today, today)
        assertEquals(listOf("Jantar" to "override"), day.cells.map { day.slot(it.slotId)!!.name to it.source })
        assertTrue(day.cells.single().entries.isEmpty())
    }

    @Test
    fun `atualizar com o que falta envia primeiro o que está por enviar`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val api = phone.account.api()
        val millilitre = phone.sync.pull().units.values.single { it.code == "ml" }
        val milk = api.createProduct(ProductInput("Leite", dimension = "volume", displayUnitId = millilitre.id, minStock = "2000")).product
        val list = api.createShoppingList("Mercado")
        phone.sync.pull()
        val lists = ShoppingLists(phone.account, phone.store, phone.sync)

        // Um item manual, feito sem rede: ainda está na outbox, mas já cobre 500 ml.
        lists.addItem(list.id, productId = milk.id, qty = "500", unitId = millilitre.id)
        assertEquals(1, phone.store.pendingCount.value)

        val result = lists.refresh(list.id, LocalDate.parse(TODAY.toString()).plus(DatePeriod(days = 7)))
        assertEquals(Triple(1, "1500", "500"), Triple(result.created, result.lines.single().toBuy, result.lines.single().covered))
        val auto = phone.store.house.value!!.shoppingListItems.values.single { it.source == "auto" }
        assertEquals(milk.id to "1500", auto.productId to auto.qty)
        assertEquals(0, phone.store.pendingCount.value)
    }

    @Test
    fun `o catálogo muda-se pela API e a casa guardada fica igual`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val units = phone.sync.pull().units.values
        val editor = CatalogEditor(phone.account, phone.sync, phone.store)

        val eggs = editor.createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = units.single { it.code == "pc" }.id))
        editor.saveBarcode(eggs, null, BarcodeInput("5601234000028", brand = "Quinta do Monte", packQty = "12"))
        editor.saveConversion(eggs, units.single { it.code == "g" }.id, ProductUnitInput("60", "1"))
        editor.setArchived(eggs, true)
        val house = phone.store.house.value!!
        assertTrue(house.products.getValue(eggs).archived)
        assertEquals(listOf("12"), house.barcodes.values.filter { it.productId == eggs }.map { it.packQty })
        assertEquals(Quantity.parse("120"), house.converter(house.products.getValue(eggs)).fromBase(Quantity.parse("2"), units.single { it.code == "g" }.id))

        // As setas mudam a ordem: cada localização fica com a sua posição.
        editor.saveNamed(NamedKind.Location, null, NamedItemInput("Frigorífico", 0))
        editor.saveNamed(NamedKind.Location, null, NamedItemInput("Despensa", 1))
        val locations = phone.store.house.value!!.locations.values.sortedBy { it.sortOrder }
        editor.reorder(NamedKind.Location, locations.reversed())
        assertEquals(listOf("Despensa", "Frigorífico"), phone.store.house.value!!.locations.values.sortedBy { it.sortOrder }.map { it.name })
    }

    @Test
    fun `um código desconhecido junta-se a um produto, com a sugestão do Open Food Facts`() = apiTest(openFoodFacts = mimosa) {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        phone.sync.pull()
        val catalog = Catalog(phone.account, phone.store, phone.sync)

        assertEquals(CodeLookup.Unknown("5601234000001"), catalog.lookup(" 5601234000001 ", online = true))
        val suggestion = (catalog.suggestion("5601234000001") as OffLookup.Found).suggestion
        val milk = catalog.create(NewProduct("Leite meio-gordo", "volume", null, 90), "5601234000001", suggestion, importImage = true)

        // O produto é genérico; a marca, a embalagem e a imagem ficam no código.
        val house = phone.store.house.value!!
        val product = house.products.getValue(milk.productId)
        // Os dias de validade ficam como regra do tipo de armazenamento do sítio (sem sítio, ambient), e o telemóvel calcula-os sem rede.
        val days = house.tree.dueDays(product.id, Storage.AMBIENT).value
        assertEquals(Triple("Leite meio-gordo", "l", 90), Triple(product.name, house.units.getValue(product.displayUnitId).code, days))
        val barcode = house.barcodes.getValue(milk.barcodeId)
        assertEquals(Triple("Mimosa", "1000", true), Triple(barcode.brand, barcode.packQty, barcode.imageId != null))

        // Outra marca, que o Open Food Facts não conhece, no mesmo produto.
        assertEquals(OffLookup.NotFound, catalog.suggestion("5609999999999"))
        val other = catalog.addTo(milk.productId, "5609999999999", null, importImage = true)
        val otherBarcode = phone.store.house.value!!.barcodes.getValue(other.barcodeId)
        assertEquals(milk.productId to null, otherBarcode.productId to otherBarcode.packQty)

        // Já conhecido: com rede pergunta ao servidor, sem rede procura no telemóvel.
        assertEquals(milk, catalog.lookup("5601234000001", online = true))
        assertEquals(other, catalog.lookup("5609999999999", online = false))
    }

    @Test
    fun `uma receita diz o que falta, põe-no na lista e desconta ao cozinhar`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val api = phone.account.api()
        val gram = phone.sync.pull().units.values.single { it.code == "g" }
        val flour = api.createProduct(ProductInput("Farinha", dimension = "mass", displayUnitId = gram.id)).product
        val salt = api.createProduct(ProductInput("Sal", dimension = "mass", stockMode = "presence", displayUnitId = gram.id)).product
        val token = phone.sessions.load()!!.token!!
        val recipe = client.post("/api/v1/recipes") {
            bearer(token)
            json(RecipeInput("Pão", servings = "2", ingredients = listOf(IngredientInput(flour.id, qty = "500"), IngredientInput(salt.id))))
        }.body<RecipeDto>()
        val list = api.createShoppingList("Mercado")
        val other = api.createShoppingList("Mercearia")
        val stock = Stock(phone.account, phone.sync)
        stock.purchase(PurchaseInput(flour.id, qty = "600"))
        val lists = ShoppingLists(phone.account, phone.store, phone.sync)
        val recipes = Recipes(phone.account, phone.sync, lists, phone.store)

        // A lista de receitas diz quantos faltam; para 4 porções, a farinha também deixa de chegar.
        assertEquals(listOf(1), recipes.list().map { it.missing })
        val forFour = recipes.availability(recipe.id, Quantity.parse("4"))
        val shortfall = phone.store.house.value!!.shortfall(forFour)
        assertEquals(listOf(MissingItem(flour.id, Quantity.parse("400")), MissingItem(salt.id, null)), shortfall.add)

        // Dos 400 g, 100 g já estão noutra lista. Os outros 300 g entram à parte no Mercado.
        lists.addItem(other.id, productId = flour.id, qty = "100", unitId = gram.id)
        val remaining = phone.store.house.value!!.shortfall(forFour)
        recipes.putOnList(list.id, remaining.add)
        phone.sync.sync()
        val house = phone.store.house.value!!
        val items = house.shoppingListItems.values
        assertEquals(setOf(flour.id to "300", salt.id to null), items.filter { it.listId == list.id }.map { it.productId to it.qty }.toSet())
        assertEquals("100", items.single { it.listId == other.id }.qty)
        assertTrue(house.shortfall(forFour).add.isEmpty())

        // Cozinhar 4 porções desconta os 600 g que há e diz que faltavam 400 g.
        val cooked = recipes.cook(recipe.id, Quantity.parse("4"))
        assertEquals(listOf(MissingDto(flour.id, "1000", "400")), cooked.missing)
        assertEquals(Quantity.ZERO, phone.store.house.value!!.total(flour.id))
        assertEquals(BatchKind.Cook, cooked.batch!!.summary().kind)
    }

    @Test
    fun `as imagens enviam-se, a mostrada segue as regras e lê-se com o token`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val units = phone.sync.pull().units.values
        val editor = CatalogEditor(phone.account, phone.sync, phone.store)
        val milk = editor.createProduct(ProductInput("Leite", dimension = "volume", displayUnitId = units.single { it.code == "l" }.id))
        editor.saveBarcode(milk, null, BarcodeInput("5601234000011", brand = "Mimosa"))
        val barcode = phone.store.house.value!!.barcodes.values.single { it.productId == milk }
        val pack = encode("jpg", 30, 40)
        val fruit = encode("png", 20, 20)

        // A da embalagem mostra-se até o produto ter a sua; tirando a do produto, volta a da embalagem.
        editor.setImage(milk, barcode.id, pack)
        val packId = phone.store.house.value!!.barcodes.getValue(barcode.id).imageId!!
        assertEquals(packId, phone.store.house.value!!.let { it.shownImageId(it.products.getValue(milk)) })
        editor.setImage(milk, null, fruit)
        val own = phone.store.house.value!!.products.getValue(milk).imageId!!
        assertEquals(own, phone.store.house.value!!.let { it.shownImageId(it.products.getValue(milk)) })
        editor.setImage(milk, null, null)
        assertEquals(packId, phone.store.house.value!!.let { it.shownImageId(it.products.getValue(milk)) })

        // O Coil lê-a com o cliente da conta, que leva o token.
        val response = phone.account.imageHttp.get(phone.account.imageUrl(packId))
        assertEquals(HttpStatusCode.OK, response.status)
        assertArrayEquals(pack, response.body<ByteArray>())

        // A da receita.
        val recipes = Recipes(phone.account, phone.sync, ShoppingLists(phone.account, phone.store, phone.sync), phone.store)
        val bread = recipes.create(RecipeInput("Pão"))
        val photo = recipes.setImage(bread.id, pack)
        assertEquals(photo, recipes.get(bread.id).imageId)
        assertEquals(null, recipes.setImage(bread.id, null))
        assertEquals(null, recipes.get(bread.id).imageId)
    }

    @Test
    fun `quem tem conta cria a de outra pessoa, desativa-a e muda a sua password`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val people = People(phone.account)

        // O nome de utilizador vai como se escreveu; o servidor passa-o a minúsculas.
        val ana = people.create(" Ana ", "Ana Silva", "password-inicial")
        assertEquals(listOf("Ana Silva", "Leandro"), people.list().map { it.displayName })
        assertEquals("cannot_disable_self", assertThrows<ApiFailure> { people.setDisabled((phone.account.current.value as AccountState.SignedIn).user.id, true) }.code)

        // Desativada, fica no fim da lista e já não entra.
        assertTrue(people.setDisabled(ana.id, true).disabled)
        assertEquals(listOf("Leandro" to false, "Ana Silva" to true), people.list().map { it.displayName to it.disabled })
        val other = device()
        assertEquals("invalid_credentials", assertThrows<ApiFailure> { other.account.signIn(server, "ana", "password-inicial") }.code)

        // Mudar a password: a errada não serve, e esta sessão continua depois de a mudar.
        assertEquals("wrong_password", assertThrows<ApiFailure> { people.changePassword("errada-errada", "nova-password") }.code)
        people.changePassword(PASSWORD, "nova-password")
        assertEquals(2, people.list().size)
    }

    @Test
    fun `os dispositivos mostram este primeiro, e terminar a sessão noutro leva-o à entrada`() = apiTest {
        setup()
        val tablet = device()
        tablet.account.signIn(server, "leandro", PASSWORD)
        val laptop = device()
        laptop.account.signIn(server, "leandro", PASSWORD)
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val devices = Devices(phone.account)

        // Este primeiro; os outros do usado há menos tempo para o usado há mais.
        laptop.sync.pull()
        val listed = devices.list()
        assertEquals(listOf(true, false, false), listed.map { it.current })
        assertEquals(listOf(phone, laptop, tablet).map { it.sessions.load()!!.tokenId }, listed.map { it.id })
        assertEquals(listOf("device"), listed.map { it.kind }.distinct())

        devices.revoke(listed[1].id)
        assertThrows<SessionExpired> { laptop.sync.pull() }
        assertEquals(2, devices.list().size)
        assertEquals("token_not_found", assertThrows<ApiFailure> { devices.revoke(listed[1].id) }.code)

        // Mudar a password deixa só este.
        People(phone.account).changePassword(PASSWORD, "nova-password")
        assertEquals(listOf(true), devices.list().map { it.current })
    }

    @Test
    fun `um produto entra no plano com a quantidade na unidade escolhida`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val api = phone.account.api()
        val units = phone.sync.pull().units.values
        val litre = units.single { it.code == "l" }
        val yogurt = api.createProduct(ProductInput("Iogurte líquido", dimension = "volume", displayUnitId = litre.id)).product
        val snack = api.createNamed("/meal-slots", NamedItemInput("Lanche"))
        phone.sync.pull()
        val plan = Plan(phone.account)
        val today = LocalDate.parse(TODAY.toString())

        // 1,5 L fica na base (ml) e mostra-se na unidade do produto.
        plan.changeDay(today, snack.id, listOf(MealEntryInput("product", productId = yogurt.id, qty = "1.5", unitId = litre.id)))
        val day = plan.days(today, today)
        val entry = day.cells.single().entries.single()
        assertEquals(Quantity.parse("1500"), Quantity.parse(entry.qty!!))
        val house = phone.store.house.value!!
        assertEquals(Amount(Quantity.parse("1.5"), litre), house.amount(house.products.getValue(yogurt.id), Quantity.parse(entry.qty!!)))
    }

    @Test
    fun `cozinhar para a refeição de hoje marca-a como feita por quem entrou`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        phone.sync.pull()
        val dinner = phone.account.api().createNamed("/meal-slots", NamedItemInput("Jantar"))
        val recipes = Recipes(phone.account, phone.sync, ShoppingLists(phone.account, phone.store, phone.sync), phone.store)
        val soup = recipes.create(RecipeInput("Sopa", servings = "2"))
        val plan = Plan(phone.account)
        val today = LocalDate.parse(TODAY.toString())
        plan.changeDay(today, dinner.id, listOf(MealEntryInput("recipe", recipeId = soup.id, servings = "2")))

        // Sem nada a descontar, o batch cria-se na mesma, e a refeição fica feita por quem entrou.
        val cooked = recipes.cook(soup.id, Quantity.parse("2"), MealRef(today.toString(), dinner.id))
        val cell = plan.days(today, today).cells.single()
        assertEquals(cooked.batch!!.id, cell.done!!.batchId)
        assertEquals(null, phone.store.house.value!!.doneMeal(cell.done, plan.me)!!.by)

        // Outra vez para o mesmo jantar, não.
        assertEquals("meal_already_done", assertThrows<ApiFailure> { recipes.cook(soup.id, Quantity.parse("2"), MealRef(today.toString(), dinner.id)) }.code)
    }

    @Test
    fun `uma receita escreve-se, arquiva-se e só se apaga fora do plano`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        val api = phone.account.api()
        val kilo = phone.sync.pull().units.values.single { it.code == "kg" }
        val flour = api.createProduct(ProductInput("Farinha", dimension = "mass", displayUnitId = kilo.id)).product
        val dinner = api.createNamed("/meal-slots", NamedItemInput("Jantar"))
        val recipes = Recipes(phone.account, phone.sync, ShoppingLists(phone.account, phone.store, phone.sync), phone.store)

        // A quantidade vai na unidade em que se escreveu e volta na base; sem quantidade, é q.b.
        val kneaded = IngredientInput(flour.id, qty = "0.5", unitId = kilo.id)
        val dusting = IngredientInput(flour.id, section = "Para polvilhar")
        val bread = recipes.create(RecipeInput("Pão", servings = "2", ingredients = listOf(kneaded, dusting)))
        assertEquals(listOf(Quantity.parse("500") to kilo.id, null to null), bread.ingredients.map { it.qty?.let(Quantity::parse) to it.unitId })

        // Guardar substitui tudo, com os ingredientes pela ordem nova.
        val edited = recipes.update(bread.id, RecipeInput("Pão caseiro", servings = "4", prepMinutes = 90, ingredients = listOf(dusting, kneaded)))
        assertEquals(listOf("Para polvilhar", null), edited.ingredients.map { it.section })
        assertEquals(Triple("Pão caseiro", Quantity.parse("4"), 2), Triple(edited.name, Quantity.parse(edited.servings), recipes.edits.value))

        // Arquivada, só aparece a pedido.
        recipes.setArchived(bread.id, true)
        assertTrue(recipes.list().isEmpty())
        assertTrue(recipes.list(includeArchived = true).single().archived)

        // No plano não se apaga; fora dele, sim.
        val plan = Plan(phone.account)
        val today = LocalDate.parse(TODAY.toString())
        plan.changeDay(today, dinner.id, listOf(MealEntryInput("recipe", recipeId = bread.id, servings = "4")))
        assertEquals("recipe_in_use", assertThrows<ApiFailure> { recipes.delete(bread.id) }.code)
        plan.backToRotation(today, dinner.id)
        recipes.delete(bread.id)
        assertTrue(recipes.list(includeArchived = true).isEmpty())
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
            Preparation(
                listOf("Pequeno-almoço", "Almoço", "Jantar"),
                listOf("Frigorífico" to Storage.FRIDGE, "Despensa" to Storage.AMBIENT),
                listOf("Mercado"),
                "Compras",
            ),
        )

        assertEquals(listOf("Pequeno-almoço", "Almoço", "Jantar"), phone.account.api().mealSlots().map { it.name })
        // As localizações levam o tipo de armazenamento, e o pull trá-lo
        assertEquals(
            listOf("Frigorífico" to Storage.FRIDGE, "Despensa" to Storage.AMBIENT),
            house.locations.values.sortedBy { it.sortOrder }.map { it.name to it.storage },
        )
        assertEquals(listOf("Mercado"), house.stores.values.map { it.name })
        assertEquals(listOf("Compras"), house.shoppingLists.values.map { it.name })
        assertFalse(phone.sync.isEmpty(house))
    }

    @Test
    fun `preparar a casa cria as categorias, com as regras de localização no primeiro sítio de cada tipo`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        phone.sync.pull()

        val house = phone.sync.prepare(
            Preparation(
                mealSlots = emptyList(),
                locations = listOf("Frigorífico" to Storage.FRIDGE, "Despensa" to Storage.AMBIENT, "Arrumos" to Storage.AMBIENT),
                stores = emptyList(),
                firstList = null,
                categories = listOf(
                    CategorySeed(
                        "Molhos e temperos",
                        dueRules = listOf(DueRuleInput(Storage.AMBIENT, 365), DueRuleInput(LotEvent.OPEN, 60)),
                        locationRules = listOf(LotEvent.PURCHASE to Storage.AMBIENT, LotEvent.OPEN to Storage.FRIDGE),
                        children = listOf(
                            CategorySeed("Molhos"),
                            CategorySeed(
                                "Sal e especiarias",
                                dueRules = listOf(DueRuleInput(Storage.AMBIENT, null), DueRuleInput(LotEvent.OPEN, null)),
                                locationRules = listOf(LotEvent.OPEN to null),
                                stockMode = "presence",
                            ),
                        ),
                    ),
                    CategorySeed("Congelados", locationRules = listOf(LotEvent.PURCHASE to Storage.FREEZER), dueKind = "use_by", displayUnit = "kg"),
                ),
            ),
        )

        val categories = house.categories.values.sortedBy { it.sortOrder }
        val byName = categories.associateBy { it.name }
        val sauces = byName.getValue("Molhos e temperos")
        assertEquals(listOf("Molhos e temperos", "Congelados"), categories.filter { it.parentId == null }.map { it.name })
        assertEquals(listOf("Molhos", "Sal e especiarias"), categories.filter { it.parentId == sauces.id }.map { it.name })

        val places = house.locations.values.associate { it.name to it.id }
        fun locationRules(name: String) =
            house.locationRules.values.filter { it.categoryId == byName.getValue(name).id }.associate { it.event to it.locationId }
        fun dueRules(name: String) = house.dueRules.values.filter { it.categoryId == byName.getValue(name).id }.associate { it.event to it.days }
        // Das duas localizações ambient, vale a primeira
        assertEquals(mapOf(LotEvent.PURCHASE to places["Despensa"], LotEvent.OPEN to places["Frigorífico"]), locationRules("Molhos e temperos"))
        assertEquals(mapOf(Storage.AMBIENT to 365, LotEvent.OPEN to 60), dueRules("Molhos e temperos"))
        // A filha que não diz nada herda; a que contraria a raiz tem regras suas, a NULL
        assertEquals(emptyMap<String, String?>(), locationRules("Molhos"))
        assertEquals(mapOf<String, String?>(LotEvent.OPEN to null), locationRules("Sal e especiarias"))
        assertEquals(mapOf<String, Int?>(Storage.AMBIENT to null, LotEvent.OPEN to null), dueRules("Sal e especiarias"))
        assertEquals("presence", byName.getValue("Sal e especiarias").stockMode)
        // Sem congelador, a regra de compra dos Congelados fica de fora; a unidade traz a dimensão
        val frozen = byName.getValue("Congelados")
        assertEquals(emptyMap<String, String?>(), locationRules("Congelados"))
        assertEquals("use_by", frozen.dueKind)
        assertEquals("mass", frozen.dimension)
        assertEquals("kg", house.units.getValue(frozen.displayUnitId!!).code)
    }

    @Test
    fun `preparar a casa cria os produtos básicos nas suas categorias, com as exceções e a conversão para unidades`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        phone.sync.pull()

        val house = phone.sync.prepare(
            Preparation(
                mealSlots = emptyList(),
                locations = listOf("Frigorífico" to Storage.FRIDGE, "Despensa" to Storage.AMBIENT),
                stores = emptyList(),
                firstList = null,
                categories = listOf(
                    CategorySeed(
                        "Fruta e legumes",
                        profileKey = "whole",
                        locationRules = listOf(LotEvent.PURCHASE to Storage.AMBIENT),
                        displayUnit = "kg",
                        products = listOf(
                            ProductSeed("Batata", displayUnit = "kg", perPiece = "150", basicKey = "potato"),
                            ProductSeed(
                                "Cogumelos",
                                displayUnit = "g",
                                profileKey = "produce",
                                dueRules = listOf(DueRuleInput(Storage.FRIDGE, 1)),
                                locationRules = listOf(LotEvent.PURCHASE to Storage.FRIDGE),
                            ),
                        ),
                        children = listOf(CategorySeed("Ervas aromáticas", products = listOf(ProductSeed("Salsa", displayUnit = "g", stockMode = "presence")))),
                    ),
                ),
                basicProducts = true,
            ),
        )

        val categoryNames = house.categories.values.associate { it.id to it.name }
        val products = house.products.values.associateBy { it.name }
        assertEquals(
            mapOf("Batata" to "Fruta e legumes", "Cogumelos" to "Fruta e legumes", "Salsa" to "Ervas aromáticas"),
            products.mapValues { (_, product) -> categoryNames[product.categoryId] },
        )
        // Cada produto diz a sua unidade, e a dimensão vem dela
        val potato = products.getValue("Batata")
        assertEquals("potato", potato.basicKey)
        assertEquals(14, house.tree.dueDays(potato.id, Storage.AMBIENT).value)
        assertEquals("whole", house.tree.profileKey(potato.id))
        assertEquals("produce", house.tree.profileKey(products.getValue("Cogumelos").id))
        assertEquals("whole", house.tree.suggestedProfileKey(potato.categoryId))
        assertEquals("mass", potato.dimension)
        assertEquals("kg", house.units.getValue(potato.displayUnitId).code)
        assertEquals("g", house.units.getValue(products.getValue("Cogumelos").displayUnitId).code)
        assertEquals("presence", products.getValue("Salsa").stockMode)
        // 1 un = 150 g, na unidade base das contagens
        val conversion = house.productUnits.values.single { it.productId == potato.id }
        assertEquals(Triple("pc", "1", "150"), Triple(house.units.getValue(conversion.unitId).code, conversion.unitQty, conversion.baseQty))
        // As exceções ficam no produto, com o sítio pelo tipo; o resto herda da categoria
        val mushrooms = products.getValue("Cogumelos").id
        assertEquals(mapOf<String, Int?>(Storage.FRIDGE to 1), house.dueRules.values.filter { it.productId == mushrooms }.associate { it.event to it.days })
        assertEquals(
            mapOf(LotEvent.PURCHASE to house.locations.values.single { it.name == "Frigorífico" }.id),
            house.locationRules.values.filter { it.productId == mushrooms }.associate { it.event to it.locationId },
        )
        assertTrue(house.dueRules.values.none { it.productId == potato.id } && house.locationRules.values.none { it.productId == potato.id })
    }

    @Test
    fun `sem os produtos básicos, preparar a casa só cria as categorias`() = apiTest {
        setup()
        val phone = device()
        phone.account.signIn(server, "leandro", PASSWORD)
        phone.sync.pull()

        val house = phone.sync.prepare(
            Preparation(
                mealSlots = emptyList(),
                locations = emptyList(),
                stores = emptyList(),
                firstList = null,
                categories = listOf(CategorySeed("Cereais e leguminosas", products = listOf(ProductSeed("Arroz", displayUnit = "kg")))),
            ),
        )

        assertEquals(listOf("Cereais e leguminosas"), house.categories.values.map { it.name })
        assertTrue(house.products.isEmpty())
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

    private companion object {
        const val MILK_IMAGE = "https://images.openfoodfacts.org/images/products/560/123/400/0001/front_pt.jpg"

        /** O Open Food Facts só conhece o leite Mimosa, com imagem. */
        val mimosa = object : OpenFoodFacts {
            override fun product(code: String) =
                if (code == "5601234000001") OffProduct(code, "Leite meio-gordo", "Mimosa", "1 l", "volume", Quantity.parse("1000"), MILK_IMAGE) else null

            override fun image(url: String) = encode("jpg", 40, 30)
        }
    }
}
