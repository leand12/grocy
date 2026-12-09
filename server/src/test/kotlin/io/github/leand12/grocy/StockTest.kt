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
import io.github.leand12.grocy.stock.AdjustInput
import io.github.leand12.grocy.stock.ApplyInput
import io.github.leand12.grocy.stock.ApplyResultDto
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.FreezeInput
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

        // O pai gasta pela ordem de uso da família: a roxa expira primeiro
        val used = consume(ConsumeInput(potato, qty = "1500"))
        assertEquals(mapOf(purpleLot to "0", whiteLot to "1500"), used.lots.associate { it.id to it.qty })

        // Uma variedade só tira dos lotes dela; o pai aceita um lote de qualquer variedade
        assertError(HttpStatusCode.Conflict, "not_enough_stock", post("/stock/consume", ConsumeInput(purple, qty = "1")))
        assertEquals("1000", consume(ConsumeInput(potato, qty = "500", lotId = whiteLot)).lots.single().qty)
        assertError(HttpStatusCode.NotFound, "lot_not_found", post("/stock/consume", ConsumeInput(purple, lotId = whiteLot)))

        // Acertar o pai acerta a família (2000 da horta e 1000 da branca), e o que sobe fica no pai
        val up = adjust(AdjustInput(potato, qty = "4000")).lots.single()
        assertEquals(potato to "1000", up.productId to up.qty)
        val down = adjust(AdjustInput(potato, qty = "3500"))
        assertEquals(mapOf(whiteLot to "500"), down.lots.associate { it.id to it.qty })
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
                dueRules = listOf(DueRuleInput("purchase", 365), DueRuleInput("open", 2)),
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
        assertEquals(TODAY.plusDays(365).toString() to pantry, again.dueDate to again.locationId)

        // Só com a regra de localização, gastar parte de um frasco abre o resto, que vai para o frigorífico
        val sauces = category(CategoryInput("Molhos", locationRules = listOf(LocationRuleInput("open", fridge))))
        val sauce = createProduct(ProductInput("Molho de tomate", categoryId = sauces, dimension = "volume", displayUnitId = unitId("ml"))).product.id
        purchase(PurchaseInput(sauce, qty = "500", locationId = pantry))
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
    fun `sem quantidade compra uma embalagem do código, do favorito ou do mais comprado`() = loggedInTest {
        val milk = createProduct(milk()).product.id
        assertEquals("1000", purchase(PurchaseInput(milk)).lots.single().qty)   // 1 l, a unidade de visualização

        val single = barcode(milk, "5601234000001", packQty = "1000")
        val pack = barcode(milk, "5601234000002", packQty = "6000")
        assertEquals("1000", purchase(PurchaseInput(milk)).lots.single().qty)   // empate: o código mais antigo
        purchase(PurchaseInput(milk, barcodeId = pack))
        purchase(PurchaseInput(milk, barcodeId = pack))
        assertEquals("6000", purchase(PurchaseInput(milk)).lots.single().qty)   // o mais comprado

        put("/products/$milk", milk().copy(favoriteBarcodeId = single))
        assertEquals("1000", purchase(PurchaseInput(milk)).lots.single().qty)   // o favorito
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
        val milk = createProduct(milk().copy(dueRules = listOf(DueRuleInput("purchase", 90), DueRuleInput("open", 3)))).product.id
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
        val milk = createProduct(milk().copy(dueRules = listOf(DueRuleInput("purchase", 90), DueRuleInput("open", 3)))).product.id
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

        // Peras do pomar: sem dias depois de aberto, nada abre
        val pears = createProduct(ProductInput("Pêras", dimension = "count", displayUnitId = unitId("pc"))).product.id
        purchase(PurchaseInput(pears, qty = "3"))
        assertEquals(listOf("consume"), consume(ConsumeInput(pears, qty = "1")).movements.map { it.kind })

        // Frascos de doce sem código: cada unidade é uma embalagem
        val jam = createProduct(ProductInput("Doce de abóbora", dimension = "count", displayUnitId = unitId("pc"), dueRules = listOf(DueRuleInput("open", 30)))).product.id
        purchase(PurchaseInput(jam, qty = "3"))
        assertEquals(listOf("consume"), consume(ConsumeInput(jam, qty = "1")).movements.map { it.kind })
        val half = consume(ConsumeInput(jam, qty = "0.5"))
        assertEquals(listOf("consume" to "1.5", "open" to "1", "open" to "0.5"), half.movements.map { it.kind to it.qtyAfter })

        // Molho caseiro sem código: o lote é um só recipiente
        val sauce = createProduct(ProductInput("Molho de tomate", dimension = "volume", displayUnitId = unitId("ml"), dueRules = listOf(DueRuleInput("open", 5)))).product.id
        purchase(PurchaseInput(sauce, qty = "500"))
        assertEquals(listOf("400"), consume(ConsumeInput(sauce, qty = "100")).lots.filter { it.openedOn != null }.map { it.qty })
    }

    @Test
    fun `congelar e descongelar criam lotes novos com as regras de congelado`() = loggedInTest {
        val pantry = named("/locations", "Despensa")
        val freezer = named("/locations", "Congelador")
        val fridge = named("/locations", "Frigorífico")
        val grams = unitId("g")
        // As regras ficam no pai e servem as variedades
        val onion = createProduct(
            ProductInput(
                "Cebola",
                dimension = "mass",
                displayUnitId = grams,
                dueRules = listOf(DueRuleInput("purchase", 30), DueRuleInput("freeze", 180), DueRuleInput("thaw", 1)),
                locationRules = listOf(LocationRuleInput("purchase", pantry), LocationRuleInput("freeze", freezer), LocationRuleInput("thaw", fridge)),
            ),
        ).product.id
        val white = createProduct(ProductInput("Cebola branca", parentId = onion, dimension = "mass", displayUnitId = grams)).product.id
        val fresh = purchase(PurchaseInput(white, qty = "600")).lots.single()

        // Congelar alarga a validade e muda de sítio
        val freezing = post("/stock/freeze", FreezeInput(white, qty = "300")).batch()
        assertEquals(listOf("freeze" to "300", "freeze" to "300"), freezing.movements.map { it.kind to it.qtyAfter })
        val frozen = freezing.lots.single { it.id != fresh.id }
        assertEquals(
            listOf(TODAY.toString(), TODAY.plusDays(180).toString(), freezer, fresh.id),
            listOf(frozen.frozenOn, frozen.dueDate, frozen.locationId, frozen.sourceLotId),
        )
        assertEquals(StockSummaryDto(white, "600", "0", "300", TODAY.plusDays(30).toString()), summary().single())

        assertError(HttpStatusCode.Conflict, "lot_already_frozen", post("/stock/freeze", FreezeInput(white, lotId = frozen.id)))
        assertError(HttpStatusCode.Conflict, "lot_not_frozen", post("/stock/thaw", FreezeInput(white, lotId = fresh.id)))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/stock/freeze", FreezeInput(white)))
        // Só se congela o que ainda não está congelado
        assertError(HttpStatusCode.Conflict, "not_enough_stock", post("/stock/freeze", FreezeInput(white, qty = "400")))

        // O pai descongela da família; descongelar encurta a validade e muda de sítio
        val thawed = post("/stock/thaw", FreezeInput(onion, qty = "100")).batch().lots.single { it.id != frozen.id }
        assertEquals(
            listOf(null, TODAY.plusDays(1).toString(), fridge, frozen.id),
            listOf(thawed.frozenOn, thawed.dueDate, thawed.locationId, thawed.sourceLotId),
        )

        // Transferir não congela nem descongela
        val moved = post("/stock/transfer", TransferInput(white, toLocationId = pantry, lotId = frozen.id)).batch().lots.single { it.id != frozen.id }
        assertEquals(TODAY.toString(), moved.frozenOn)

        // Com o lote e sem quantidade, congela-o inteiro; desfazer devolve-o
        val whole = post("/stock/freeze", FreezeInput(white, lotId = fresh.id)).batch()
        assertEquals("0", whole.lots.single { it.id == fresh.id }.qty)
        undo(whole.id)
        assertEquals("300", lots(white).single { it.id == fresh.id }.qty)

        // Num produto por presença, congela os lotes inteiros
        val bread = createProduct(ProductInput("Pão", dimension = "count", stockMode = "presence", displayUnitId = unitId("pc"))).product.id
        purchase(PurchaseInput(bread))
        assertEquals(TODAY.toString(), post("/stock/freeze", FreezeInput(bread)).batch().lots.single { it.qty == null }.frozenOn)
    }

    @Test
    fun `uma embalagem congelada entra congelada, e abrir um lote congelado só marca a abertura`() = loggedInTest {
        val pantry = named("/locations", "Despensa")
        val freezer = named("/locations", "Congelador")
        val fridge = named("/locations", "Frigorífico")
        val onion = createProduct(
            ProductInput(
                "Cebola",
                dimension = "mass",
                displayUnitId = unitId("g"),
                dueRules = listOf(DueRuleInput("purchase", 30), DueRuleInput("freeze", 180), DueRuleInput("open", 3)),
                locationRules = listOf(LocationRuleInput("purchase", pantry), LocationRuleInput("freeze", freezer), LocationRuleInput("open", fridge)),
            ),
        ).product.id
        val net = barcode(onion, "5601234000011", packQty = "600")
        val bag = barcode(onion, "5601234000012", packQty = "400", frozen = true)

        // O código diz se a embalagem vem congelada, e o lote fica com as regras freeze
        val fresh = purchase(PurchaseInput(onion, barcodeId = net)).lots.single()
        assertEquals(listOf(null, TODAY.plusDays(30).toString(), pantry), listOf(fresh.frozenOn, fresh.dueDate, fresh.locationId))
        val frozen = purchase(PurchaseInput(onion, barcodeId = bag)).lots.single()
        assertEquals(
            listOf("400", TODAY.toString(), TODAY.plusDays(180).toString(), freezer),
            listOf(frozen.qty, frozen.frozenOn, frozen.dueDate, frozen.locationId),
        )

        // As regras são só uma proposta: a validade impressa no saco ganha, e o pedido ganha ao código
        assertEquals("2027-03-01", purchase(PurchaseInput(onion, barcodeId = bag, dueDate = "2027-03-01")).lots.single().dueDate)
        assertEquals(TODAY.toString(), purchase(PurchaseInput(onion, qty = "500", frozen = true)).lots.single().frozenOn)
        assertNull(purchase(PurchaseInput(onion, barcodeId = bag, frozen = false)).lots.single().frozenOn)

        // Abrir o saco congelado só marca a abertura: a validade e o sítio ficam
        val opened = post("/stock/open", OpenInput(onion, lotId = frozen.id)).batch().lots.single { it.id != frozen.id }
        assertEquals(
            listOf(TODAY.toString(), TODAY.toString(), TODAY.plusDays(180).toString(), freezer),
            listOf(opened.openedOn, opened.frozenOn, opened.dueDate, opened.locationId),
        )

        // Aplicar a lista com o código do saco também o congela
        db.sql("INSERT INTO shopping_list (id, name) VALUES ('$LIST', 'Continente')")
        db.sql("INSERT INTO shopping_list_item (id, list_id, product_id, barcode_id, in_cart, carted_at) VALUES ('$ONION_ITEM', '$LIST', '$onion', '$bag', true, now())")
        val applied = post("/shopping-lists/apply", ApplyInput(listOf(ItemVersion(ONION_ITEM, version(ONION_ITEM))))).body<ApplyResultDto>()
        val bagLot = applied.batch.lots.single()
        assertEquals(listOf("400", TODAY.toString(), freezer), listOf(bagLot.qty, bagLot.frozenOn, bagLot.locationId))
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
        assertEquals(Triple("500", TODAY.plusDays(90).toString(), null), Triple(up.qty, up.dueDate, up.purchasedOn))

        // A menos: tira a diferença pela ordem de uso
        val down = adjust(AdjustInput(milk, qty = "700"))
        assertEquals(listOf(sooner to "0", later to "200"), down.movements.map { it.lotId to it.qtyAfter })
        assertError(HttpStatusCode.BadRequest, "no_change", post("/stock/adjust", AdjustInput(milk, qty = "700")))

        // Um lote em concreto, que pode voltar de esgotado
        assertEquals("adjust" to "300", adjust(AdjustInput(milk, lotId = sooner, qty = "300")).movements.single().let { it.kind to it.qtyAfter })
        assertEquals("1000", summary().single().qty)

        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/stock/adjust", AdjustInput(milk)))
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/stock/adjust", AdjustInput(milk, present = true)))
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
        assertEquals(lot.copy(dueDate = "2027-02-01", storeId = store, purchasedOn = null, note = null), edited)
        assertEquals(1, history(milk).size)
        assertError(HttpStatusCode.NotFound, "lot_not_found", put("/stock/lots/${UUID.randomUUID()}", LotInput()))
    }

    @Test
    fun `desfazer devolve as quantidades e apaga os lotes que o batch criou`() = loggedInTest {
        val milk = createProduct(milk().copy(dueRules = listOf(DueRuleInput("purchase", 90), DueRuleInput("open", 3)))).product.id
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
        val dozen = barcode(eggs, "5609999000006", packQty = "12")
        put("/products/$eggs", ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"), favoriteBarcodeId = dozen))
        val thyme = createProduct(
            ProductInput("Tomilho seco", dimension = "mass", stockMode = "presence", keepInStock = true, displayUnitId = unitId("g")),
        ).product.id

        db.sql("INSERT INTO shopping_list (id, name, store_id) VALUES ('$LIST', 'Continente', '$continente')")
        db.sql(
            """
            INSERT INTO shopping_list_item (id, list_id, product_id, free_text, qty, barcode_id, price, in_cart, carted_at) VALUES
                ('$MILK_ITEM', '$LIST', '$milk', NULL, 2000, '$mimosa', 1.78, true, now()),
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
        assertEquals(listOf("2000", "1.78", "2000"), listOf(milkLot.qty, milkLot.price, milkLot.pricePerQty))
        assertEquals(listOf(continente, mimosa, fridge), listOf(milkLot.storeId, milkLot.barcodeId, milkLot.locationId))
        assertEquals(TODAY.plusDays(90).toString() to TODAY.toString(), milkLot.dueDate to milkLot.purchasedOn)
        assertEquals("12", byProduct.getValue(eggs).qty)   // sem quantidade: uma embalagem do favorito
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
    dueRules = listOf(DueRuleInput("purchase", 90)),
    locationRules = listOfNotNull(defaultLocationId?.let { LocationRuleInput("purchase", it) }),
)

private suspend fun LoggedInApi.named(path: String, name: String): String = post(path, NamedItemInput(name)).body<NamedItemDto>().id

private suspend fun LoggedInApi.barcode(productId: String, code: String, packQty: String, frozen: Boolean = false): String =
    post("/products/$productId/barcodes", BarcodeInput(code, packQty = packQty, frozen = frozen)).body<BarcodeDto>().id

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
