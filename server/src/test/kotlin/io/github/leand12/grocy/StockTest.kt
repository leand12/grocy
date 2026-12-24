package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.CategoryDetailDto
import io.github.leand12.grocy.catalog.CategoryInput
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.LocationRuleInput
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.stock.AdjustInput
import io.github.leand12.grocy.stock.AdjustPart
import io.github.leand12.grocy.stock.ApplyInput
import io.github.leand12.grocy.stock.ApplyResultDto
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.ItemVersion
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotInput
import io.github.leand12.grocy.stock.OpenInput
import io.github.leand12.grocy.stock.PurchaseInput
import io.github.leand12.grocy.stock.StockSummaryDto
import io.github.leand12.grocy.stock.TransferInput
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.client.request.get
import io.ktor.client.request.post
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.UUID

class StockTest {

    @Test
    fun `as operações sobre um pai tiram da família`() = loggedInTest {
        val grams = unitId("g")
        val potato = createProduct(ProductInput("Batata", dimension = "mass", displayUnitId = grams)).product.id
        val purple = createProduct(ProductInput("Batata roxa", parentId = potato, dimension = "mass", displayUnitId = grams)).product.id
        val white = createProduct(ProductInput("Batata branca", parentId = potato, dimension = "mass", displayUnitId = grams)).product.id
        val bag = barcode(white, "5601234000009", packQty = "2000")

        // Comprar o pai cria o lote no pai: a batata da horta. Sem códigos seus, uma embalagem é a da família.
        val garden = purchase(PurchaseInput(potato, dueDate = TODAY.plusDays(20).toString())).lots.single()
        assertEquals(Triple(potato, "2000", null), Triple(garden.productId, garden.qty, garden.barcodeId))
        val purpleLot = purchase(PurchaseInput(purple, qty = "1000", dueDate = TODAY.plusDays(5).toString())).lots.single().id
        val whiteLot = purchase(PurchaseInput(white, barcodeId = bag, dueDate = TODAY.plusDays(10).toString())).lots.single().id

        // O pai gasta pela ordem de uso da família: a roxa expira primeiro, e o saco começado da branca abre
        val used = consume(ConsumeInput(potato, qty = "1500"))
        val whiteOpen = used.lots.single { it.openedOn != null }.id
        assertEquals(mapOf(purpleLot to "0", whiteLot to "0", whiteOpen to "1500"), used.lots.associate { it.id to it.qty })

        // Uma variedade só tira dos lotes dela; o pai aceita um lote de qualquer variedade
        assertError(HttpStatusCode.Conflict, "not_enough_stock", post("/stock/consume", ConsumeInput(purple, qty = "1")))
        assertEquals("1000", consume(ConsumeInput(potato, qty = "500", lotId = whiteOpen)).lots.single().qty)
        assertError(HttpStatusCode.NotFound, "lot_not_found", post("/stock/consume", ConsumeInput(purple, lotId = whiteOpen)))

        // Acertar o pai acerta a família (2000 da horta e 1000 da branca aberta), e o que sobe fica no pai
        val up = adjust(AdjustInput(potato, qty = "4000")).lots.single()
        assertEquals(potato to "1000", up.productId to up.qty)
        val down = adjust(AdjustInput(potato, qty = "3500"))
        assertEquals(mapOf(whiteOpen to "500"), down.lots.associate { it.id to it.qty })
    }

    @Test
    fun `reclassificar um lote dentro da família`() = loggedInTest {
        val grams = unitId("g")
        val potato = createProduct(ProductInput("Batata", dimension = "mass", displayUnitId = grams)).product.id
        val purple = createProduct(ProductInput("Batata roxa", parentId = potato, dimension = "mass", displayUnitId = grams)).product.id
        val rice = createProduct(ProductInput("Arroz", dimension = "mass", displayUnitId = grams)).product.id
        val sack = barcode(potato, "5601234000010", packQty = "3000")
        val lot = purchase(PurchaseInput(potato, barcodeId = sack, dueDate = TODAY.plusDays(20).toString())).lots.single()

        // Afinal era roxa: a quantidade e a validade ficam; o código do pai não serve à variedade
        val keep = LotInput(dueDate = lot.dueDate, purchasedOn = lot.purchasedOn)
        assertError(HttpStatusCode.BadRequest, "invalid_reference", put("/stock/lots/${lot.id}", keep.copy(productId = purple, barcodeId = sack)))
        val moved = put("/stock/lots/${lot.id}", keep.copy(productId = purple)).body<LotDto>()
        assertEquals(Triple(purple, "3000", lot.dueDate), Triple(moved.productId, moved.qty, moved.dueDate))

        // Fora da família, não; sem productId, o produto fica o mesmo
        assertError(HttpStatusCode.BadRequest, "not_in_family", put("/stock/lots/${lot.id}", keep.copy(productId = rice)))
        assertEquals(purple, put("/stock/lots/${lot.id}", keep).body<LotDto>().productId)

        // De volta ao pai, com o código dele
        val back = put("/stock/lots/${lot.id}", keep.copy(productId = potato, barcodeId = sack)).body<LotDto>()
        assertEquals(potato to sack, back.productId to back.barcodeId)
    }

    @Test
    fun `as regras herdadas dão a validade e o sítio, e abrir muda de sítio`() = loggedInTest {
        val pantry = named("/locations", "Despensa")
        val fridge = named("/locations", "Frigorífico")
        val cans = category(
            CategoryInput(
                "Conservas",
                dueRules = listOf(DueRuleInput("ambient", 365), DueRuleInput("open", 2)),
                locationRules = listOf(LocationRuleInput("purchase", pantry), LocationRuleInput("open", fridge)),
            ),
        )
        val tunaInput = ProductInput("Atum", categoryId = cans, dimension = "count", displayUnitId = unitId("pc"))
        val tuna = createProduct(tunaInput).product.id

        val bought = purchase(PurchaseInput(tuna, qty = "3")).lots.single()
        assertEquals(TODAY.plusDays(365).toString() to pantry, bought.dueDate to bought.locationId)

        // Abrir uma lata leva-a para o frigorífico, com 2 dias
        val opened = post("/stock/open", OpenInput(tuna)).batch().lots.single { it.openedOn != null }
        assertEquals(Triple("1", TODAY.plusDays(2).toString(), fridge), Triple(opened.qty, opened.dueDate, opened.locationId))

        // Uma exceção no produto: sem validade depois de aberto, e fica onde está
        put("/products/$tuna", tunaInput.copy(dueRules = listOf(DueRuleInput("open", null)), locationRules = listOf(LocationRuleInput("open", null))))
        val again = post("/stock/open", OpenInput(tuna)).batch().lots.single { it.openedOn != null }
        // A alteração aplica-se às próximas compras. As outras latas conservam as regras originais.
        assertEquals(TODAY.plusDays(2).toString() to fridge, again.dueDate to again.locationId)
        val newCan = purchase(PurchaseInput(tuna, qty = "1")).lots.single()
        val latest = post("/stock/open", OpenInput(tuna, lotId = newCan.id)).batch().lots.single { it.openedOn != null }
        assertEquals(TODAY.plusDays(365).toString() to pantry, latest.dueDate to latest.locationId)

        // Só com a regra de localização, gastar parte de um frasco abre o resto, que vai para o frigorífico
        val sauces = category(CategoryInput("Molhos", locationRules = listOf(LocationRuleInput("open", fridge))))
        val sauce = createProduct(ProductInput("Molho de tomate", categoryId = sauces, dimension = "volume", displayUnitId = unitId("ml"))).product.id
        purchase(PurchaseInput(sauce, barcodeId = barcode(sauce, "5601234000030", packQty = "500"), locationId = pantry))
        val rest = post("/stock/consume", ConsumeInput(sauce, qty = "100")).batch().lots.single { it.openedOn != null }
        assertEquals("400" to fridge, rest.qty to rest.locationId)
    }

    @Test
    fun `comprar cria um lote com os valores por omissão do produto`() = loggedInTest {
        val fridge = named("/locations", "Frigorífico")
        val milk = createProduct(milk(defaultLocationId = fridge)).product.id
        val mimosa = barcode(milk, "5601234000001", packQty = "1000")

        val batch = purchase(PurchaseInput(milk, barcodeId = mimosa))
        val lot = batch.lots.single()
        assertEquals(listOf(Triple("purchase", "0", "1000")), batch.movements.map { Triple(it.kind, it.qtyBefore, it.qtyAfter) })
        assertEquals("1000", lot.qty)
        assertEquals(TODAY.plusDays(90).toString(), lot.dueDate)
        assertEquals(TODAY.toString(), lot.purchasedOn)
        assertEquals(fridge to mimosa, lot.locationId to lot.barcodeId)
        assertNull(lot.openedOn)

        // Noutra unidade; e um preço do lote inteiro fica guardado por quantidade
        assertEquals("2000", purchase(PurchaseInput(milk, qty = "2", unitId = unitId("l"))).lots.single().qty)
        val priced = purchase(PurchaseInput(milk, qty = "6", unitId = unitId("l"), price = "5.34", dueDate = "2027-01-15")).lots.single()
        assertEquals(Triple("5.34", "6000", "2027-01-15"), Triple(priced.price, priced.pricePerQty, priced.dueDate))
        val perLiter = purchase(PurchaseInput(milk, qty = "3000", price = "0.89", pricePerQty = "1000")).lots.single()
        assertEquals("0.89" to "1000", perLiter.price to perLiter.pricePerQty)
        assertEquals(StockSummaryDto(milk, "12000", "0", "0", "2027-01-15"), summary().single())
        // Com um código, não há meias embalagens: 1,5 L de pacotes de 1 L são 2
        assertEquals("2000", purchase(PurchaseInput(milk, qty = "1500", barcodeId = mimosa)).lots.single().qty)

        assertError(HttpStatusCode.BadRequest, "unit_not_convertible", post("/stock/purchase", PurchaseInput(milk, qty = "1", unitId = unitId("pc"))))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/stock/purchase", PurchaseInput(milk, qty = "0")))
        assertError(HttpStatusCode.BadRequest, "invalid_price", post("/stock/purchase", PurchaseInput(milk, qty = "1", price = "1.999")))
        assertError(HttpStatusCode.BadRequest, "invalid_price", post("/stock/purchase", PurchaseInput(milk, qty = "1", pricePerQty = "1000")))
        assertError(HttpStatusCode.BadRequest, "invalid_date", post("/stock/purchase", PurchaseInput(milk, dueDate = "15/01/2027")))
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val eggCode = barcode(eggs, "5609999000006", packQty = "12")
        assertError(HttpStatusCode.BadRequest, "invalid_reference", post("/stock/purchase", PurchaseInput(milk, barcodeId = eggCode)))
        assertError(HttpStatusCode.NotFound, "product_not_found", post("/stock/purchase", PurchaseInput(UUID.randomUUID().toString())))
    }

    @Test
    fun `sem quantidade compra uma embalagem do código ou do último comprado`() = loggedInTest {
        val milk = createProduct(milk()).product.id
        assertEquals("1000", purchase(PurchaseInput(milk)).lots.single().qty)   // 1 l, a unidade de visualização

        val single = barcode(milk, "5601234000001", packQty = "1000")
        val pack = barcode(milk, "5601234000002", packQty = "6000")
        assertEquals("1000", purchase(PurchaseInput(milk)).lots.single().qty)   // nenhum comprado: o código mais antigo
        purchase(PurchaseInput(milk, barcodeId = pack))
        assertEquals("6000", purchase(PurchaseInput(milk)).lots.single().qty)   // o último comprado
        purchase(PurchaseInput(milk, barcodeId = pack))
        purchase(PurchaseInput(milk, barcodeId = single))
        assertEquals("1000", purchase(PurchaseInput(milk)).lots.single().qty)   // o último, mesmo com menos compras

        // Conta a data de compra, e não quando se registou
        purchase(PurchaseInput(milk, barcodeId = pack, purchasedOn = TODAY.minusDays(3).toString()))
        assertEquals("1000", purchase(PurchaseInput(milk)).lots.single().qty)
    }

    @Test
    fun `consumir tira dos abertos, depois da validade mais próxima, depois da compra mais antiga`() = loggedInTest {
        val yogurt = createProduct(ProductInput("Iogurte", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val later = purchase(PurchaseInput(yogurt, qty = "4", dueDate = TODAY.plusDays(10).toString())).lots.single().id
        val sooner = purchase(PurchaseInput(yogurt, qty = "4", dueDate = TODAY.plusDays(5).toString())).lots.single().id
        val noDate = purchase(PurchaseInput(yogurt, qty = "4")).lots.single().id
        val opened = post("/stock/open", OpenInput(yogurt, qty = "1", lotId = later)).batch().lots.single { it.openedOn != null }.id

        val consumed = consume(ConsumeInput(yogurt, qty = "3"))
        assertEquals(listOf(opened to "0", sooner to "2"), consumed.movements.map { it.lotId to it.qtyAfter })
        assertEquals(listOf("consume", "consume"), consumed.movements.map { it.kind })

        // Sem stock suficiente, nada muda
        assertError(HttpStatusCode.Conflict, "not_enough_stock", post("/stock/consume", ConsumeInput(yogurt, qty = "10")))
        assertEquals("9", summary().single().qty)

        // Um lote inteiro, e deitar fora
        assertEquals("0", consume(ConsumeInput(yogurt, lotId = noDate)).lots.single().qty)
        assertEquals("spoil", consume(ConsumeInput(yogurt, qty = "1", spoiled = true)).movements.single().kind)
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/stock/consume", ConsumeInput(yogurt)))
        assertError(HttpStatusCode.NotFound, "lot_not_found", post("/stock/consume", ConsumeInput(yogurt, lotId = UUID.randomUUID().toString())))

        // Os lotes esgotados ficam, mas só aparecem a pedido
        assertEquals(listOf(sooner, later), lots(yogurt).map { it.id })
        assertEquals(4, get("/stock/lots?productId=$yogurt&includeEmpty=true").body<List<LotDto>>().size)
    }

    @Test
    fun `abrir cria um lote aberto com a validade encurtada`() = loggedInTest {
        val milk = createProduct(milk().copy(dueRules = listOf(DueRuleInput("ambient", 90), DueRuleInput("open", 3)))).product.id
        val mimosa = barcode(milk, "5601234000001", packQty = "1000")
        val closed = purchase(PurchaseInput(milk, qty = "2000", barcodeId = mimosa, price = "1.78")).lots.single()

        // Sem quantidade, abre uma embalagem
        val batch = post("/stock/open", OpenInput(milk)).batch()
        assertEquals(listOf("open" to "1000", "open" to "1000"), batch.movements.map { it.kind to it.qtyAfter })
        val opened = batch.lots.single { it.id != closed.id }
        assertEquals(Triple("1000", TODAY.toString(), TODAY.plusDays(3).toString()), Triple(opened.qty, opened.openedOn, opened.dueDate))
        assertEquals(Triple(closed.id, "1.78", "2000"), Triple(opened.sourceLotId, opened.price, opened.pricePerQty))
        assertEquals(StockSummaryDto(milk, "2000", "1000", "0", TODAY.plusDays(3).toString()), summary().single())

        assertError(HttpStatusCode.Conflict, "lot_already_opened", post("/stock/open", OpenInput(milk, lotId = opened.id)))
        assertError(HttpStatusCode.Conflict, "not_enough_stock", post("/stock/open", OpenInput(milk, qty = "5000")))

        // Uma validade mais próxima do que a de aberto mantém-se
        purchase(PurchaseInput(milk, qty = "1000", dueDate = TODAY.plusDays(1).toString()))
        assertEquals(TODAY.plusDays(1).toString(), post("/stock/open", OpenInput(milk)).batch().lots.single { it.openedOn != null }.dueDate)
    }

    @Test
    fun `consumir parte de uma embalagem fechada abre o resto dela`() = loggedInTest {
        val milk = createProduct(milk().copy(dueRules = listOf(DueRuleInput("ambient", 90), DueRuleInput("open", 3)))).product.id
        val mimosa = barcode(milk, "5601234000001", packQty = "1000")
        val lot = purchase(PurchaseInput(milk, qty = "2000", barcodeId = mimosa)).lots.single().id

        // 2 L em pacotes de 1 L: consumir 250 ml abre 750 ml e deixa 1 L fechado
        val first = consume(ConsumeInput(milk, qty = "250"))
        assertEquals(listOf("consume" to "1750", "open" to "1000", "open" to "750"), first.movements.map { it.kind to it.qtyAfter })
        val opened = first.lots.single { it.openedOn != null }
        assertEquals(TODAY.plusDays(3).toString(), opened.dueDate)

        // Primeiro acaba o aberto, depois começa o pacote seguinte
        val second = consume(ConsumeInput(milk, qty = "1000"))
        assertEquals(
            listOf(opened.id to "0", lot to "750", lot to "0"),
            second.movements.take(3).map { it.lotId to it.qtyAfter },
        )
        assertEquals(listOf("750"), lots(milk).map { it.qty })
        assertNotNull(lots(milk).single().openedOn)

        // Arroz sem regra de abertura: o pacote começado abre na mesma, e a validade fica
        val rice = createProduct(ProductInput("Arroz", dimension = "mass", displayUnitId = unitId("g"), dueRules = listOf(DueRuleInput("ambient", 365)))).product.id
        purchase(PurchaseInput(rice, qty = "2000", barcodeId = barcode(rice, "5601234000003", packQty = "1000")))
        val rest = consume(ConsumeInput(rice, qty = "300")).lots.single { it.openedOn != null }
        assertEquals("700" to TODAY.plusDays(365).toString(), rest.qty to rest.dueDate)

        // Num produto contado à unidade, abre-se uma unidade, e não o pack: comer um iogurte não abre nada, e meio
        // abre a outra metade, mesmo sem regra de abertura
        val yogurt = createProduct(ProductInput("Iogurte", dimension = "count", displayUnitId = unitId("pc"))).product.id
        purchase(PurchaseInput(yogurt, barcodeId = barcode(yogurt, "5601234000004", packQty = "4")))
        assertEquals(listOf("consume"), consume(ConsumeInput(yogurt, qty = "1")).movements.map { it.kind })
        val half = consume(ConsumeInput(yogurt, qty = "0.5"))
        assertEquals(listOf("consume" to "2.5", "open" to "2", "open" to "0.5"), half.movements.map { it.kind to it.qtyAfter })
        assertEquals("1", post("/stock/open", OpenInput(yogurt)).batch().lots.single { it.openedOn != null }.qty)

        // Molho caseiro sem código: pode ser um frasco ou muitos, por isso nada abre sozinho
        val sauce = createProduct(ProductInput("Molho de tomate", dimension = "volume", displayUnitId = unitId("ml"), dueRules = listOf(DueRuleInput("open", 5)))).product.id
        purchase(PurchaseInput(sauce, qty = "500"))
        assertEquals(listOf("consume"), consume(ConsumeInput(sauce, qty = "100")).movements.map { it.kind })
    }

    @Test
    fun `abrir e gastar logo parte do aberto, num batch`() = loggedInTest {
        val onion = createProduct(ProductInput("Cebola", dimension = "mass", displayUnitId = unitId("g"))).product.id
        val lot = purchase(PurchaseInput(onion, qty = "600")).lots.single().id

        // Cortar uma cebola (150 g) e usar um terço: abre 150 g e gasta logo 50 g deles
        val batch = post("/stock/open", OpenInput(onion, qty = "150", lotId = lot, usedQty = "50")).batch()
        assertEquals(listOf("open" to "450", "open" to "150", "consume" to "100"), batch.movements.map { it.kind to it.qtyAfter })
        assertEquals(listOf("100" to true, "450" to false), lots(onion).map { it.qty to (it.openedOn != null) })

        // Não se gasta mais do que se abre
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/stock/open", OpenInput(onion, qty = "150", lotId = lot, usedQty = "200")))
    }

    @Test
    fun `gastar parte de uma unidade que se corta abre o resto dela`() = loggedInTest {
        val pieces = unitId("pc")
        val onion = createProduct(ProductInput("Cebola", dimension = "mass", displayUnitId = unitId("g"))).product.id
        put("/products/$onion/units/$pieces", ProductUnitInput("1", "150"))
        purchase(PurchaseInput(onion, qty = "450"))

        // Meia cebola, em unidades: tiram-se 75 g, e a outra metade dessa cebola fica aberta
        val half = consume(ConsumeInput(onion, qty = "0.5", unitId = pieces))
        assertEquals(listOf("consume" to "375", "open" to "300", "open" to "75"), half.movements.map { it.kind to it.qtyAfter })
        // Mais uma: acaba a metade aberta e corta outra, de que fica meia aberta
        consume(ConsumeInput(onion, qty = "1", unitId = pieces))
        assertEquals(listOf("75" to true, "150" to false), lots(onion).map { it.qty to (it.openedOn != null) })
        // Em gramas não se corta
        assertEquals(listOf("consume"), consume(ConsumeInput(onion, qty = "10", unitId = unitId("g"))).movements.map { it.kind })
    }

    @Test
    fun `congelar cria um aviso de qualidade e descongelar não repõe os dias do fresco`() = loggedInTest {
        val pantry = named("/locations", "Despensa")
        val freezer = named("/locations", "Congelador", "freezer")
        val fridge = named("/locations", "Frigorífico", "fridge")
        val grams = unitId("g")
        // As regras ficam no pai e servem as variedades
        val onion = createProduct(
            ProductInput(
                "Cebola",
                dimension = "mass",
                displayUnitId = grams,
                dueRules = listOf(DueRuleInput("ambient", 30), DueRuleInput("fridge", 10), DueRuleInput("freezer", 180), DueRuleInput("open", 3)),
                locationRules = listOf(LocationRuleInput("purchase", pantry), LocationRuleInput("open", fridge)),
            ),
        ).product.id
        val white = createProduct(ProductInput("Cebola branca", parentId = onion, dimension = "mass", displayUnitId = grams)).product.id
        val fresh = purchase(PurchaseInput(white, qty = "600")).lots.single()
        assertEquals(TODAY.plusDays(30).toString() to pantry, fresh.dueDate to fresh.locationId)

        // A congelação confirmada começa o prazo de qualidade
        val moving = post("/stock/transfer", TransferInput(white, freezer, qty = "300", freezeConfirmed = true)).batch()
        assertEquals(listOf("transfer", "transfer"), moving.movements.map { it.kind })
        val frozen = moving.lots.single { it.id != fresh.id }
        assertEquals(listOf(TODAY.plusDays(180).toString(), freezer, fresh.id), listOf(frozen.dueDate, frozen.locationId, frozen.sourceLotId))
        assertEquals(StockSummaryDto(white, "600", "0", "300", TODAY.plusDays(30).toString()), summary().single())

        // Abrir no congelador só marca a abertura: a validade e o sítio ficam
        val opened = post("/stock/open", OpenInput(white, qty = "100", lotId = frozen.id)).batch().lots.single { it.openedOn != null }
        assertEquals(listOf(TODAY.toString(), TODAY.plusDays(180).toString(), freezer), listOf(opened.openedOn, opened.dueDate, opened.locationId))

        // Só se conhece o início, não o fim da descongelação
        val thawed = post("/stock/transfer", TransferInput(white, fridge, qty = "100", lotId = frozen.id)).batch().lots.single { it.locationId == fridge }
        assertNull(thawed.dueDate)
        assertEquals("thawing", thawed.preservation?.issue)

        // Entre a despensa e o frigorífico, a validade fica
        val cooled = post("/stock/transfer", TransferInput(white, fridge, lotId = fresh.id)).batch().lots.single { it.locationId == fridge }
        assertEquals(TODAY.plusDays(30).toString(), cooled.dueDate)

        // Por presença, os lotes inteiros, com a mesma regra
        val bread = createProduct(
            ProductInput("Pão", dimension = "count", stockMode = "presence", displayUnitId = unitId("pc"), dueRules = listOf(DueRuleInput("freezer", 90))),
        ).product.id
        purchase(PurchaseInput(bread, locationId = pantry))
        assertEquals(TODAY.plusDays(90).toString(), post("/stock/transfer", TransferInput(bread, freezer, freezeConfirmed = true)).batch().lots.single { it.qty == null }.dueDate)
    }

    @Test
    fun `um código pode mandar a compra para um sítio de outro tipo`() = loggedInTest {
        val pantry = named("/locations", "Despensa")
        val freezer = named("/locations", "Congelador", "freezer")
        val chest = post("/locations", NamedItemInput("Arca", sortOrder = 5, storage = "freezer")).body<NamedItemDto>().id
        val fridge = named("/locations", "Frigorífico", "fridge")
        val onion = createProduct(
            ProductInput(
                "Cebola",
                dimension = "mass",
                displayUnitId = unitId("g"),
                dueRules = listOf(DueRuleInput("ambient", 30), DueRuleInput("freezer", 180)),
                locationRules = listOf(LocationRuleInput("purchase", pantry)),
            ),
        ).product.id
        val net = barcode(onion, "5601234000011", packQty = "600")
        val bag = barcode(onion, "5601234000012", packQty = "400", storage = "freezer")

        // Sem tipo, segue o produto; o saco vai para o primeiro congelador, com os dias de congelador
        val fresh = purchase(PurchaseInput(onion, barcodeId = net)).lots.single()
        assertEquals(TODAY.plusDays(30).toString() to pantry, fresh.dueDate to fresh.locationId)
        val frozen = purchase(PurchaseInput(onion, barcodeId = bag)).lots.single()
        assertEquals(Triple("400", TODAY.plusDays(180).toString(), freezer), Triple(frozen.qty, frozen.dueDate, frozen.locationId))

        // São só uma proposta: o sítio e a validade do pedido ganham, e a validade é a do tipo do sítio
        assertEquals("2027-03-01", purchase(PurchaseInput(onion, barcodeId = bag, dueDate = "2027-03-01")).lots.single().dueDate)
        assertNull(purchase(PurchaseInput(onion, barcodeId = bag, locationId = fridge)).lots.single().dueDate)
        // O peixe que já se compra congelado compra-se para o congelador
        assertEquals(TODAY.plusDays(180).toString(), purchase(PurchaseInput(onion, qty = "500", locationId = chest)).lots.single().dueDate)

        // Se o sítio da regra do produto já for desse tipo, fica lá
        val peas = createProduct(ProductInput("Ervilhas", dimension = "mass", displayUnitId = unitId("g"), locationRules = listOf(LocationRuleInput("purchase", chest)))).product.id
        val peasBag = barcode(peas, "5601234000013", packQty = "1000", storage = "freezer")
        assertEquals(chest, purchase(PurchaseInput(peas, barcodeId = peasBag)).lots.single().locationId)

        // Aplicar a lista com o código do saco também o manda para o congelador
        db.sql("INSERT INTO shopping_list (id, name) VALUES ('$LIST', 'Continente')")
        db.sql("INSERT INTO shopping_list_item (id, list_id, product_id, barcode_id, in_cart, carted_at) VALUES ('$ONION_ITEM', '$LIST', '$onion', '$bag', true, now())")
        val applied = post("/shopping-lists/apply", ApplyInput(listOf(ItemVersion(ONION_ITEM, version(ONION_ITEM))))).body<ApplyResultDto>()
        val bagLot = applied.batch.lots.single()
        assertEquals(Triple("400", TODAY.plusDays(180).toString(), freezer), Triple(bagLot.qty, bagLot.dueDate, bagLot.locationId))
    }

    @Test
    fun `transferir cria lotes novos na outra localização`() = loggedInTest {
        val pantry = named("/locations", "Despensa")
        val fridge = named("/locations", "Frigorífico")
        val milk = createProduct(milk(defaultLocationId = pantry)).product.id
        val a = purchase(PurchaseInput(milk, qty = "1000", dueDate = TODAY.plusDays(5).toString())).lots.single().id
        val b = purchase(PurchaseInput(milk, qty = "1000", dueDate = TODAY.plusDays(9).toString())).lots.single().id

        val batch = post("/stock/transfer", TransferInput(milk, toLocationId = fridge, qty = "1500")).batch()
        assertEquals(List(4) { "transfer" }, batch.movements.map { it.kind })
        val moved = batch.lots.filter { it.locationId == fridge }
        assertEquals(listOf(a to "1000", b to "500"), moved.map { it.sourceLotId to it.qty })
        assertEquals(listOf(TODAY.plusDays(5).toString(), TODAY.plusDays(9).toString()), moved.map { it.dueDate })

        assertError(HttpStatusCode.BadRequest, "same_location", post("/stock/transfer", TransferInput(milk, fridge, lotId = moved.first().id)))
        assertEquals("500", post("/stock/transfer", TransferInput(milk, fridge, lotId = b)).batch().lots.single { it.locationId == fridge }.qty)
        assertEquals(listOf(fridge), lots(milk).map { it.locationId }.distinct())
        assertError(HttpStatusCode.Conflict, "not_enough_stock", post("/stock/transfer", TransferInput(milk, fridge, qty = "1")))
        assertError(
            HttpStatusCode.BadRequest,
            "invalid_reference",
            post("/stock/transfer", TransferInput(milk, UUID.randomUUID().toString(), qty = "1")),
        )
    }

    @Test
    fun `acertar o inventário diz quanto há`() = loggedInTest {
        val milk = createProduct(milk()).product.id
        val sooner = purchase(PurchaseInput(milk, qty = "1000", dueDate = TODAY.plusDays(5).toString())).lots.single().id
        val later = purchase(PurchaseInput(milk, qty = "500", dueDate = TODAY.plusDays(9).toString())).lots.single().id

        // A mais: um lote novo com a diferença, sem data de compra
        val up = adjust(AdjustInput(milk, qty = "2", unitId = unitId("l"))).lots.single()
        assertEquals(Triple("500", null, null), Triple(up.qty, up.dueDate, up.purchasedOn))

        // A menos: tira a diferença pela ordem de uso
        val down = adjust(AdjustInput(milk, qty = "700"))
        assertEquals(listOf(sooner to "0", later to "200"), down.movements.map { it.lotId to it.qtyAfter })
        assertError(HttpStatusCode.BadRequest, "no_change", post("/stock/adjust", AdjustInput(milk, qty = "700")))

        // Um lote em concreto, que pode voltar de esgotado
        assertEquals("adjust" to "300", adjust(AdjustInput(milk, lotId = sooner, qty = "300")).movements.single().let { it.kind to it.qtyAfter })
        assertEquals("1000", summary().single().qty)

        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/stock/adjust", AdjustInput(milk)))
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/stock/adjust", AdjustInput(milk, present = true)))

        // Sem regra de sítio, o que sobe vai para onde estão os outros lotes
        val pantry = named("/locations", "Despensa")
        val flour = createProduct(ProductInput("Farinha", dimension = "mass", displayUnitId = unitId("g"))).product.id
        val bag = barcode(flour, "5601234000050", packQty = "1000")
        purchase(PurchaseInput(flour, barcodeId = bag, locationId = pantry))
        assertEquals(pantry, adjust(AdjustInput(flour, parts = listOf(AdjustPart(barcodeId = bag, openedQty = "300")))).lots.single().locationId)
        assertEquals(pantry, adjust(AdjustInput(flour, qty = "2000")).lots.single().locationId)
    }

    @Test
    fun `acertar por partes diz o que há fechado e aberto de cada código e dos lotes sem código`() = loggedInTest {
        val milk = createProduct(milk().copy(dueRules = listOf(DueRuleInput("ambient", 90), DueRuleInput("open", 3)))).product.id
        val mimosa = barcode(milk, "5601234000001", packQty = "1000")
        val agros = barcode(milk, "5601234000002", packQty = "1000")
        purchase(PurchaseInput(milk, qty = "2000", barcodeId = mimosa))
        val agrosLot = purchase(PurchaseInput(milk, qty = "1000", barcodeId = agros)).lots.single().id
        val loose = purchase(PurchaseInput(milk, qty = "500")).lots.single().id
        fun parts(vararg parts: AdjustPart) = AdjustInput(milk, parts = parts.toList())

        // Há 4 pacotes fechados da Mimosa: o que sobe fica com o código, fechado, e os outros lotes não mudam
        val up = adjust(parts(AdjustPart(barcodeId = mimosa, closedQty = "4000"))).lots.single()
        assertEquals(Triple("2000", mimosa, null), Triple(up.qty, up.barcodeId, up.openedOn))
        // E um aberto com 300 ml, sem fingir que foi aberto hoje
        val opened = adjust(parts(AdjustPart(barcodeId = mimosa, openedQty = "300"))).lots.single()
        assertEquals("unknown_open", opened.preservation?.issue)
        assertEquals(listOf("300", mimosa, null, null), listOf(opened.qty, opened.barcodeId, opened.openedOn, opened.dueDate))
        // Num batch só, 1 fechado e o aberto com 100 ml: tira só dos da Mimosa, pela ordem de uso
        val down = adjust(parts(AdjustPart(barcodeId = mimosa, closedQty = "1000", openedQty = "100")))
        assertEquals(setOf(mimosa), down.lots.map { it.barcodeId }.toSet())
        assertEquals("100", lots(milk).single { it.preservation?.openingUnknown == true }.qty)
        assertEquals("2600", summary().single().qty)
        assertError(HttpStatusCode.BadRequest, "no_change", post("/stock/adjust", parts(AdjustPart(barcodeId = mimosa, closedQty = "1000", openedQty = "100"))))

        // Sem código: só os lotes sem código, e o que sobe fica sem código
        assertEquals(mapOf(loose to "200"), adjust(parts(AdjustPart(withoutBarcode = true, closedQty = "200"))).lots.associate { it.id to it.qty })
        val looseUp = adjust(parts(AdjustPart(withoutBarcode = true, closedQty = "900"))).lots.single()
        assertEquals("700" to null, looseUp.qty to looseUp.barcodeId)
        assertEquals("1000", lots(milk).single { it.id == agrosLot }.qty)

        // Fechadas que não são embalagens inteiras: o resto abre
        assertEquals("500", adjust(parts(AdjustPart(barcodeId = agros, closedQty = "1500"))).lots.single { it.preservation?.openingUnknown == true }.qty)

        // As partes não se repetem nem vêm com 'qty'; uma parte diz o que acerta; um código de outro produto não serve
        val bad = listOf(
            parts(AdjustPart(barcodeId = agros, closedQty = "1"), AdjustPart(barcodeId = agros, openedQty = "1")),
            parts(AdjustPart(closedQty = "1"), AdjustPart(withoutBarcode = true, closedQty = "1")),
            parts(AdjustPart(barcodeId = agros, withoutBarcode = true, closedQty = "1")),
            parts(AdjustPart(barcodeId = agros, closedQty = "1")).copy(qty = "1"),
        )
        for (input in bad) assertError(HttpStatusCode.BadRequest, "bad_request", post("/stock/adjust", input))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/stock/adjust", parts(AdjustPart(barcodeId = agros))))
        val other = createProduct(ProductInput("Natas", dimension = "volume", displayUnitId = unitId("ml"))).product.id
        assertError(HttpStatusCode.BadRequest, "invalid_reference", post("/stock/adjust", AdjustInput(other, parts = listOf(AdjustPart(barcodeId = mimosa, closedQty = "1")))))

        // Num pai, o código de uma variedade acerta os lotes dela, e o que sobe fica na variedade
        val grams = unitId("g")
        val potato = createProduct(ProductInput("Batata", dimension = "mass", displayUnitId = grams)).product.id
        val purple = createProduct(ProductInput("Batata roxa", parentId = potato, dimension = "mass", displayUnitId = grams)).product.id
        val bag = barcode(purple, "5601234000020", packQty = "2000")
        val purpleUp = adjust(AdjustInput(potato, parts = listOf(AdjustPart(barcodeId = bag, closedQty = "4000")))).lots.single()
        assertEquals(Triple(purple, "4000", bag), Triple(purpleUp.productId, purpleUp.qty, purpleUp.barcodeId))

        // Num produto contado à unidade, a parte é o produto todo: 3 iogurtes fechados e meio aberto
        val yogurt = createProduct(ProductInput("Iogurte", dimension = "count", displayUnitId = unitId("pc"))).product.id
        purchase(PurchaseInput(yogurt, barcodeId = barcode(yogurt, "5601234000040", packQty = "4")))
        adjust(AdjustInput(yogurt, parts = listOf(AdjustPart(closedQty = "3", openedQty = "0.5"))))
        assertEquals(listOf("0.5" to true, "3" to false), lots(yogurt).map { it.qty to it.preservation?.openingUnknown })
    }

    @Test
    fun `um produto por presença só tem há ou não há`() = loggedInTest {
        val pantry = named("/locations", "Despensa")
        val thyme = createProduct(
            ProductInput("Tomilho seco", dimension = "mass", stockMode = "presence", keepInStock = true, displayUnitId = unitId("g")),
        ).product.id

        val lot = purchase(PurchaseInput(thyme, price = "1.99")).lots.single()
        assertEquals(Triple(null, "1.99", null), Triple(lot.qty, lot.price, lot.pricePerQty))
        assertEquals(StockSummaryDto(thyme, null, null, null, null), summary().single())
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/stock/purchase", PurchaseInput(thyme, qty = "10")))

        val opened = post("/stock/open", OpenInput(thyme)).batch()
        assertEquals(listOf("0", null), opened.movements.map { it.qtyAfter })
        assertEquals(TODAY.toString(), opened.lots.single { it.qty == null }.openedOn)
        val moved = post("/stock/transfer", TransferInput(thyme, pantry)).batch().lots.single { it.qty == null }
        assertEquals(pantry, moved.locationId)

        // Consumir quer dizer que acabou
        assertEquals(listOf(null to "0"), consume(ConsumeInput(thyme)).movements.map { it.qtyBefore to it.qtyAfter })
        assertError(HttpStatusCode.Conflict, "not_enough_stock", post("/stock/consume", ConsumeInput(thyme)))

        assertEquals(listOf("0" to null), adjust(AdjustInput(thyme, present = true)).movements.map { it.qtyBefore to it.qtyAfter })
        assertError(HttpStatusCode.BadRequest, "no_change", post("/stock/adjust", AdjustInput(thyme, present = true)))
        assertEquals(listOf("0"), adjust(AdjustInput(thyme, present = false)).movements.map { it.qtyAfter })
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/stock/adjust", AdjustInput(thyme)))
    }

    @Test
    fun `editar um lote muda os atributos mas não o stock`() = loggedInTest {
        val store = named("/stores", "Continente")
        val milk = createProduct(milk()).product.id
        val lot = purchase(PurchaseInput(milk, qty = "1000", note = "da promoção")).lots.single()

        val edited = put("/stock/lots/${lot.id}", LotInput(dueDate = "2027-02-01", storeId = store)).body<LotDto>()
        val unconfirmed = lot.preservation!!.copy(legacyOn = "2027-02-01", reviewOn = null, dueReason = "legacy")
        assertEquals(lot.copy(dueDate = "2027-02-01", storeId = store, purchasedOn = null, note = null, preservation = unconfirmed), edited)
        assertEquals(1, history(milk).size)
        assertError(HttpStatusCode.NotFound, "lot_not_found", put("/stock/lots/${UUID.randomUUID()}", LotInput()))

        // A embalagem só muda para um código de que o lote fechado tenha embalagens inteiras
        val mimosa = barcode(milk, "5601234000001", packQty = "1000")
        val small = barcode(milk, "5601234000002", packQty = "300")
        assertError(HttpStatusCode.BadRequest, "not_whole_packs", put("/stock/lots/${lot.id}", LotInput(barcodeId = small)))
        assertEquals(mimosa, put("/stock/lots/${lot.id}", LotInput(barcodeId = mimosa)).body<LotDto>().barcodeId)
    }

    @Test
    fun `editar o preço de um lote guarda-o como ao comprar`() = loggedInTest {
        val milk = createProduct(milk()).product.id
        val lot = purchase(PurchaseInput(milk, qty = "6000")).lots.single()

        // Sem pricePerQty, o preço é do lote como está; com ele, de uma embalagem.
        val whole = put("/stock/lots/${lot.id}", LotInput(price = "5.34")).body<LotDto>()
        assertEquals("5.34" to "6000", whole.price to whole.pricePerQty)
        val pack = put("/stock/lots/${lot.id}", LotInput(price = "0.89", pricePerQty = "1000")).body<LotDto>()
        assertEquals("0.89" to "1000", pack.price to pack.pricePerQty)
        // Representação completa: sem preço, fica sem preço.
        val cleared = put("/stock/lots/${lot.id}", LotInput()).body<LotDto>()
        assertEquals(null to null, cleared.price to cleared.pricePerQty)
        assertError(HttpStatusCode.BadRequest, "invalid_price", put("/stock/lots/${lot.id}", LotInput(pricePerQty = "1000")))
        assertError(HttpStatusCode.BadRequest, "invalid_price", put("/stock/lots/${lot.id}", LotInput(price = "0.899")))
    }

    @Test
    fun `desfazer devolve as quantidades e apaga os lotes que o batch criou`() = loggedInTest {
        val milk = createProduct(milk().copy(dueRules = listOf(DueRuleInput("ambient", 90), DueRuleInput("open", 3)))).product.id
        val bought = purchase(PurchaseInput(milk, qty = "2000", price = "1.78"))
        val lot = bought.lots.single().id
        val opened = post("/stock/open", OpenInput(milk, qty = "500")).batch()
        val drank = consume(ConsumeInput(milk, qty = "100"))
        assertEquals(listOf(drank.id, opened.id, bought.id), history(milk).map { it.id })

        // Só se desfaz pela ordem inversa
        assertError(HttpStatusCode.Conflict, "undo_conflict", undo(opened.id))
        assertEquals(HttpStatusCode.OK, undo(drank.id).status)
        assertError(HttpStatusCode.Conflict, "already_undone", undo(drank.id))

        // Desfazer a abertura devolve o leite ao lote fechado e apaga o lote aberto
        val undone = undo(opened.id).body<BatchDto>()
        assertNotNull(undone.undoneAt)
        assertEquals(listOf(lot to "2000"), lots(milk).map { it.id to it.qty })
        assertEquals(1L, db.long("SELECT count(*) FROM sync_tombstone WHERE entity = 'stock_lot'"))

        // Uma compra desfeita desaparece: nem lote, nem histórico, nem último preço
        undo(bought.id)
        assertEquals(emptyList<LotDto>(), get("/stock/lots?productId=$milk&includeEmpty=true").body<List<LotDto>>())
        assertEquals(emptyList<BatchDto>(), history(milk))
        assertEquals(HttpStatusCode.NoContent, delete("/products/$milk").status)

        assertError(HttpStatusCode.NotFound, "batch_not_found", undo(UUID.randomUUID().toString()))
    }

    @Test
    fun `um lote mexido por um batch desfeito pode ser apagado ao desfazer a compra`() = loggedInTest {
        val milk = createProduct(milk()).product.id
        val bought = purchase(PurchaseInput(milk, qty = "1000"))
        val drank = consume(ConsumeInput(milk, qty = "200"))
        val more = purchase(PurchaseInput(milk, qty = "1000"))

        undo(drank.id)
        undo(bought.id)
        assertEquals(listOf(more.lots.single().id), get("/stock/lots?productId=$milk&includeEmpty=true").body<List<LotDto>>().map { it.id })
    }

    @Test
    fun `aplicar a lista cria os lotes e desfazer devolve os itens`() = loggedInTest {
        val continente = named("/stores", "Continente")
        val fridge = named("/locations", "Frigorífico")
        val milk = createProduct(milk(defaultLocationId = fridge)).product.id
        val mimosa = barcode(milk, "5601234000001", packQty = "1000")
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        barcode(eggs, "5609999000006", packQty = "12")
        val thyme = createProduct(
            ProductInput("Tomilho seco", dimension = "mass", stockMode = "presence", keepInStock = true, displayUnitId = unitId("g")),
        ).product.id

        db.sql("INSERT INTO shopping_list (id, name, store_id) VALUES ('$LIST', 'Continente', '$continente')")
        db.sql(
            """
            INSERT INTO shopping_list_item (id, list_id, product_id, free_text, qty, barcode_id, price, in_cart, carted_at) VALUES
                ('$MILK_ITEM', '$LIST', '$milk', NULL, 1500, '$mimosa', 1.78, true, now()),
                ('$EGGS_ITEM', '$LIST', '$eggs', NULL, NULL, NULL, NULL, true, now()),
                ('$THYME_ITEM', '$LIST', '$thyme', NULL, NULL, NULL, NULL, true, now()),
                ('$BATTERIES_ITEM', '$LIST', NULL, 'Pilhas', NULL, NULL, NULL, true, now()),
                ('$BREAD_ITEM', '$LIST', NULL, 'Pão', NULL, NULL, NULL, false, NULL)
            """,
        )
        val shown = listOf(MILK_ITEM, EGGS_ITEM, THYME_ITEM, BATTERIES_ITEM).map { ItemVersion(it, version(it)) }

        // A app tem de estar a mostrar exatamente os itens riscados, nas mesmas versões
        assertError(HttpStatusCode.Conflict, "list_changed", post("/shopping-lists/apply", ApplyInput(shown.drop(1))))
        val stale = shown.map { if (it.id == MILK_ITEM) it.copy(version = it.version - 1) else it }
        assertError(HttpStatusCode.Conflict, "list_changed", post("/shopping-lists/apply", ApplyInput(stale)))

        val response = post("/shopping-lists/apply", ApplyInput(shown))
        assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
        val result = response.body<ApplyResultDto>()
        assertEquals(listOf(BATTERIES_ITEM), result.pendingItemIds)
        assertEquals(List(3) { "purchase" }, result.batch.movements.map { it.kind })
        val byProduct = result.batch.lots.associateBy { it.productId }
        val milkLot = byProduct.getValue(milk)
        // 1,5 L com o código de 1 L: arruma-se em embalagens inteiras
        assertEquals(listOf("2000", "1.78", "2000"), listOf(milkLot.qty, milkLot.price, milkLot.pricePerQty))
        assertEquals(listOf(continente, mimosa, fridge), listOf(milkLot.storeId, milkLot.barcodeId, milkLot.locationId))
        assertEquals(TODAY.plusDays(90).toString() to TODAY.toString(), milkLot.dueDate to milkLot.purchasedOn)
        assertEquals("12", byProduct.getValue(eggs).qty)   // sem quantidade: uma embalagem do único código
        assertNull(byProduct.getValue(thyme).qty)
        assertEquals(3L, db.long("SELECT count(*) FROM shopping_list_item WHERE applied_batch_id = '${result.batch.id}'"))

        // Só ficam os itens em texto livre
        assertError(
            HttpStatusCode.BadRequest,
            "nothing_to_apply",
            post("/shopping-lists/apply", ApplyInput(listOf(ItemVersion(BATTERIES_ITEM, version(BATTERIES_ITEM))))),
        )

        undo(result.batch.id)
        assertEquals(0L, db.long("SELECT count(*) FROM shopping_list_item WHERE applied_batch_id IS NOT NULL"))
        assertEquals(emptyList<StockSummaryDto>(), summary())
    }

    @Test
    fun `o stock exige autenticação`() = apiTest {
        firstUserToken()
        for (path in listOf("/stock", "/stock/lots", "/stock/batches")) {
            assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1$path").status, path)
        }
    }

    private companion object {
        const val LIST = "01900000-0000-7000-8000-000000000050"
        const val MILK_ITEM = "01900000-0000-7000-8000-000000000051"
        const val EGGS_ITEM = "01900000-0000-7000-8000-000000000052"
        const val THYME_ITEM = "01900000-0000-7000-8000-000000000053"
        const val BATTERIES_ITEM = "01900000-0000-7000-8000-000000000054"
        const val BREAD_ITEM = "01900000-0000-7000-8000-000000000055"
        const val ONION_ITEM = "01900000-0000-7000-8000-000000000056"
    }
}

private suspend fun LoggedInApi.milk(defaultLocationId: String? = null) = ProductInput(
    "Leite meio-gordo",
    dimension = "volume",
    displayUnitId = unitId("l"),
    dueRules = listOf(DueRuleInput("ambient", 90)),
    locationRules = listOfNotNull(defaultLocationId?.let { LocationRuleInput("purchase", it) }),
)

private suspend fun LoggedInApi.named(path: String, name: String, storage: String? = null): String =
    post(path, NamedItemInput(name, storage = storage)).body<NamedItemDto>().id

private suspend fun LoggedInApi.barcode(productId: String, code: String, packQty: String, storage: String? = null): String =
    post("/products/$productId/barcodes", BarcodeInput(code, packQty = packQty, storage = storage)).body<BarcodeDto>().id

private suspend fun HttpResponse.batch(): BatchDto {
    assertEquals(HttpStatusCode.Created, status, bodyAsText())
    return body()
}

private suspend fun LoggedInApi.purchase(input: PurchaseInput) = post("/stock/purchase", input).batch()

private suspend fun LoggedInApi.consume(input: ConsumeInput) = post("/stock/consume", input).batch()

private suspend fun LoggedInApi.adjust(input: AdjustInput) = post("/stock/adjust", input).batch()

private suspend fun LoggedInApi.undo(batchId: String) = client.post("/api/v1/stock/batches/$batchId/undo") { bearer(token) }

private suspend fun LoggedInApi.lots(productId: String) = get("/stock/lots?productId=$productId").body<List<LotDto>>()

private suspend fun LoggedInApi.summary() = get("/stock").body<List<StockSummaryDto>>()

private suspend fun LoggedInApi.history(productId: String) = get("/stock/batches?productId=$productId").body<List<BatchDto>>()

private fun LoggedInApi.version(itemId: String) = db.long("SELECT version FROM shopping_list_item WHERE id = '$itemId'")

private suspend fun LoggedInApi.category(input: CategoryInput): String = post("/categories", input).body<CategoryDetailDto>().category.id
