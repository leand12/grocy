package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.ProductDetailDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.recipes.IngredientInput
import io.github.leand12.grocy.recipes.RecipeAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.github.leand12.grocy.shopping.RefreshInput
import io.github.leand12.grocy.shopping.RefreshResultDto
import io.github.leand12.grocy.shopping.ShoppingListDto
import io.github.leand12.grocy.stock.AdjustInput
import io.github.leand12.grocy.stock.AdjustPart
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.ConsumeInput
import io.github.leand12.grocy.stock.CookInput
import io.github.leand12.grocy.stock.CookResultDto
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotInput
import io.github.leand12.grocy.stock.OpenInput
import io.github.leand12.grocy.stock.PurchaseInput
import io.github.leand12.grocy.stock.TransferInput
import io.github.leand12.grocy.stock.canUseAutomatically
import io.github.leand12.grocy.stock.isPastLimit
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.put
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PreservationTest {
    @Test
    fun `editar desligar e repor o aviso não altera compras anteriores nem depende do nome`() = loggedInTest {
        val input = ProductInput("Maçã", dimension = "mass", displayUnitId = unitId("g"), profileKey = Profiles.PRODUCE, basicKey = "apple")
        assertError(HttpStatusCode.BadRequest, "invalid_basic", post("/products", input.copy(basicKey = "banana")))
        val product = createProduct(input).product
        assertEquals("apple", product.basicKey)
        val purchase = PurchaseInput(product.id, qty = "100", purchasedOn = "2026-11-01")
        val original = buy(purchase)
        assertEquals("2026-12-01", original.dueDate)
        suspend fun edit(vararg rules: DueRuleInput) {
            val updated = input.copy(name = "Maçã da quinta", basicKey = null, dueRules = rules.toList())
            val detail = put("/products/${product.id}", updated).body<ProductDetailDto>()
            assertEquals("apple", detail.product.basicKey)
            assertEquals(rules.toList(), detail.dueRules)
        }
        edit(DueRuleInput("fridge", 12))
        assertEquals("2026-11-13", buy(purchase).dueDate)
        edit(DueRuleInput("fridge", null))
        assertNull(buy(purchase).dueDate)
        edit()
        assertEquals(original.dueDate, buy(purchase).dueDate)
        assertEquals(original, get("/stock/lots").body<List<LotDto>>().single { it.id == original.id })
        val printed = buy(purchase.copy(dateMode = "label", labelKind = "best_before", dueDate = "2026-11-30"))
        assertNull(printed.preservation.reviewOn)
    }

    @Test
    fun `o aviso opcional do café pode ser ativado e reposto e conta desde a abertura`() = loggedInTest {
        val input = ProductInput("Café", dimension = "mass", displayUnitId = unitId("g"), profileKey = Profiles.PANTRY, basicKey = "coffee")
        val id = createProduct(input).product.id
        suspend fun purchase() = buy(PurchaseInput(id, qty = "250"))
        suspend fun open(lot: LotDto) = post("/stock/open", OpenInput(id, lotId = lot.id)).body<BatchDto>().lots.single { it.openedOn != null }
        assertNull(open(purchase()).dueDate)
        put("/products/$id", input.copy(dueRules = listOf(DueRuleInput("open", 21))))
        val custom = purchase()
        put("/products/$id", input)
        assertEquals("2026-12-20", open(custom).dueDate)
        assertNull(open(purchase()).dueDate)
    }

    @Test
    fun `o aviso do fiambre pede revisão depois de três dias e cede a uma instrução em horas`() = loggedInTest {
        val input = ProductInput("Fiambre", dimension = "mass", displayUnitId = unitId("g"), profileKey = Profiles.CHILLED, basicKey = "ham")
        val id = createProduct(input).product.id
        val code = post("/products/$id/barcodes", BarcodeInput("567", packQty = "400", openingQty = "200")).body<BarcodeDto>().id
        val lot = buy(PurchaseInput(id, barcodeId = code, dateMode = "label", labelKind = "use_by", dueDate = "2026-12-07"))
        val opened = post("/stock/open", OpenInput(id, lotId = lot.id)).body<BatchDto>().lots.single { it.openedOn != null }
        assertEquals("2026-12-02", opened.preservation.priorityOpenReviewOn)
        assertTrue(opened.canUseAutomatically("2026-12-02", Instant.parse("2026-12-02T12:00:00Z")))
        val later = Instant.parse("2026-12-03T12:00:00Z")
        assertFalse(opened.canUseAutomatically("2026-12-03", later))
        assertFalse(opened.isPastLimit("2026-12-03", later))
        val other = post("/stock/open", OpenInput(id, lotId = lot.id, afterOpenHours = 24)).body<BatchDto>().lots.single { it.openedOn != null }
        assertNull(other.preservation.priorityOpenReviewOn)
        assertEquals("2026-11-30T12:00:00Z", other.preservation.instructionUntil)
    }

    @Test
    fun `a estimativa conta da compra, pode dispensar-se e não substitui o rótulo`() = loggedInTest {
        val food = food("Cogumelos", Profiles.PRODUCE, "fridge", 1)
        val purchase = PurchaseInput(food, qty = "200", purchasedOn = "2026-11-25")
        val estimated = buy(purchase)
        assertEquals(Storage.FRIDGE, estimated.storage)
        assertEquals("2026-11-26", estimated.dueDate)
        assertEquals("review", estimated.preservation.dueReason)
        assertNull(estimated.preservation.labelDate)
        assertNull(buy(purchase.copy(dateMode = "skip")).dueDate)
        val printed = buy(purchase.copy(dateMode = "label", labelKind = "use_by", dueDate = "2026-11-30"))
        assertEquals("2026-11-30", printed.dueDate)
        assertNull(printed.preservation.reviewOn)
        // Noutro sítio que não o do perfil, fica por verificar e sem lembrete, e só se confirma no sítio certo
        val outside = buy(purchase.copy(storage = Storage.AMBIENT))
        assertEquals(Storage.AMBIENT to "storage", outside.storage to outside.preservation.issue)
        assertNull(outside.dueDate)
        assertError(HttpStatusCode.BadRequest, "invalid_preservation", put("/stock/lots/${outside.id}", LotInput(verifyConditions = true)))
    }

    @Test
    fun `um congelado comprado fora de prazo mantém o limite ao sair da arca`() = loggedInTest {
        val fridge = Storage.FRIDGE
        val frozen = food("Congelado embalado", Profiles.FROZEN)
        val lot = buy(PurchaseInput(frozen, qty = "400", dueDate = "2026-11-28", dateMode = "label", labelKind = "use_by"))
        val moved = move(lot, fridge)
        assertEquals("expired", moved.preservation.issue)
        assertEquals(lot.dueDate, moved.dueDate)
        assertTrue(moved.preservation.labelActive)
        assertNull(moved.preservation.thawStartedAt)
    }

    @Test
    fun `corrigir o código de um lote fechado preserva o sítio e muda as instruções`() = loggedInTest {
        val pantry = Storage.AMBIENT
        val fridge = Storage.FRIDGE
        val milk = food("Leite", Profiles.AFTER_OPEN)
        val code = post("/products/$milk/barcodes", BarcodeInput("123", packQty = "1000", profileKey = Profiles.CHILLED, afterOpenHours = 24))
            .body<BarcodeDto>().id
        val original = buy(PurchaseInput(milk, qty = "1000", dueDate = "2026-12-01", dateMode = "label", labelKind = "use_by"))
        val corrected = put("/stock/lots/${original.id}", LotInput(barcodeId = code)).body<LotDto>()
        assertEquals(pantry, corrected.storage)
        assertEquals("storage", corrected.preservation.issue)
        assertEquals(24, corrected.preservation.afterOpenHours)
        assertEquals(original.dueDate, corrected.dueDate)
        val moved = move(corrected, fridge)
        assertEquals("verify", moved.preservation.issue)
        val checked = put("/stock/lots/${moved.id}", LotInput(barcodeId = code, verifyConditions = true)).body<LotDto>()
        assertNull(checked.preservation.issue)
    }

    @Test
    fun `só a lata usada passa para o frio e recebe as 24 horas captadas na compra`() = loggedInTest {
        val pantry = Storage.AMBIENT
        val fridge = Storage.FRIDGE
        val food = food("Atum", Profiles.COUNTER, "fridge", 1)
        val input = BarcodeInput("123", packQty = "480", openingQty = "120", profileKey = Profiles.AFTER_OPEN, afterOpenHours = 24)
        val code = post("/products/$food/barcodes", input).body<BarcodeDto>().id
        val closed = buy(PurchaseInput(food, barcodeId = code, dueDate = "2027-01-31", dateMode = "label", labelKind = "best_before", labelPrecision = "month"))
        assertEquals(pantry, closed.storage)
        assertEquals("month", closed.preservation.labelPrecision)
        put("/products/$food/barcodes/$code", input.copy(afterOpenHours = 96))
        val batch = post("/stock/consume", ConsumeInput(food, qty = "40")).body<BatchDto>()
        val opened = batch.lots.single { it.openedOn != null }
        val rest = batch.lots.single { it.id == closed.id }
        assertEquals("360", rest.qty)
        assertEquals(closed.preservation, rest.preservation)
        assertEquals("80", opened.qty)
        assertEquals(fridge, opened.storage)
        assertEquals("2026-11-30T12:00:00Z", opened.preservation.instructionUntil)
        assertEquals("open", opened.preservation.dueReason)
        assertEquals("2027-01-31", opened.preservation.labelDate)
        val corrected = put("/stock/lots/${opened.id}", LotInput(barcodeId = code, note = "noutra caixa")).body<LotDto>()
        assertEquals(opened.preservation, corrected.preservation)
        client.post("/api/v1/stock/batches/${batch.id}/undo") { bearer(token) }
        assertEquals(closed, get("/stock/lots").body<List<LotDto>>().single())
    }

    @Test
    fun `o prazo indicado ao abrir fica só na porção aberta e desfazer recupera o lote fechado`() = loggedInTest {
        val fridge = Storage.FRIDGE
        val food = food("Polpa", Profiles.AFTER_OPEN)
        val code = post("/products/$food/barcodes", BarcodeInput("567", packQty = "400", openingQty = "200")).body<BarcodeDto>().id
        val closed = buy(PurchaseInput(food, barcodeId = code))
        assertEquals("fridge", closed.preservation.openStorage)
        val input = OpenInput(food, lotId = closed.id, usedQty = "50", afterOpenHours = 24)
        assertError(HttpStatusCode.BadRequest, "invalid_preservation", post("/stock/open", input.copy(afterOpenHours = 0)))
        assertError(HttpStatusCode.BadRequest, "invalid_preservation", post("/stock/open", input.copy(lotId = null)))
        val batch = post("/stock/open", input).body<BatchDto>()
        val opened = batch.lots.single { it.openedOn != null }
        assertEquals(fridge, opened.storage)
        assertEquals("150", opened.qty)
        assertEquals("2026-11-30T12:00:00Z", opened.preservation.instructionUntil)
        assertEquals(closed.copy(qty = "200"), batch.lots.single { it.id == closed.id })
        client.post("/api/v1/stock/batches/${batch.id}/undo") { bearer(token) }
        assertEquals(closed, get("/stock/lots").body<List<LotDto>>().single())
    }

    @Test
    fun `abrir não concede mais tempo do que a data limite, mesmo com uma instrução própria`() = loggedInTest {
        val food = food("Queijo", Profiles.CHILLED)
        val code = post("/products/$food/barcodes", BarcodeInput("456", packQty = "250", afterOpenHours = 72)).body<BarcodeDto>().id
        val input = PurchaseInput(food, barcodeId = code, dateMode = "label", labelKind = "use_by", dueDate = TODAY.toString())
        assertError(HttpStatusCode.BadRequest, "invalid_preservation", post("/stock/purchase", input.copy(labelPrecision = "month")))
        val closed = buy(input)
        assertError(HttpStatusCode.Conflict, "invalid_preservation", post("/stock/open", OpenInput(food, lotId = closed.id, afterOpenHours = 96)))
        val opened = post("/stock/open", OpenInput(food)).body<BatchDto>().lots.single { it.openedOn != null }
        assertEquals(TODAY.toString(), opened.dueDate)
        assertEquals("use_by", opened.preservation.dueReason)
        assertEquals("2026-12-02T12:00:00Z", opened.preservation.instructionUntil)
    }

    @Test
    fun `congelar pede confirmação e a descongelação tem instrução própria`() = loggedInTest {
        val fridge = Storage.FRIDGE
        val freezer = Storage.FREEZER
        val food = food("Bifes", Profiles.CHILLED, "freezer", 60)
        val code = post("/products/$food/barcodes", BarcodeInput("456", packQty = "250", afterThawHours = 12)).body<BarcodeDto>().id
        val input = PurchaseInput(food, barcodeId = code, dateMode = "label", labelKind = "use_by", dueDate = TODAY.toString())
        val closed = buy(input.copy(qty = "500"))
        // Congelar em casa pede a confirmação das condições
        assertError(
            HttpStatusCode.BadRequest,
            "freeze_not_confirmed",
            post("/stock/transfer", TransferInput(food, freezer, lotId = closed.id)),
        )
        val frozen = move(closed, freezer, confirmed = true)
        assertEquals(TODAY.toString(), frozen.preservation.labelDate)
        assertFalse(frozen.preservation.labelActive)
        assertEquals(TODAY.plusDays(60).toString(), frozen.dueDate)
        assertError(HttpStatusCode.BadRequest, "same_place", post("/stock/transfer", TransferInput(food, freezer, lotId = frozen.id)))
        val split = post("/stock/transfer", TransferInput(food, fridge, lotId = frozen.id, qty = "250")).body<BatchDto>().lots
        val remaining = split.single { it.id == frozen.id }
        assertEquals(frozen.copy(qty = "250"), remaining)
        val dated = LotInput(barcodeId = code, dateMode = "label", labelKind = "use_by", dueDate = "2026-11-28")
        val corrected = put("/stock/lots/${remaining.id}", dated).body<LotDto>()
        assertEquals("expired", corrected.preservation.issue)
        assertEquals(dated.dueDate, corrected.dueDate)
        assertNull(corrected.preservation.reviewOn)
        val defrost = split.single { it.id != frozen.id }
        assertEquals("250", defrost.qty)
        // A instrução depois de descongelado conta logo da saída do Congelador, sem confirmar o fim
        assertNull(defrost.preservation.issue)
        assertEquals("2026-11-30T00:00:00Z", defrost.preservation.instructionUntil)
        assertEquals("thaw" to "2026-11-30", defrost.preservation.dueReason to defrost.dueDate)
        assertEquals("refreeze", move(defrost, freezer, confirmed = true).preservation.issue)
        // Descongelar fora do frio fica por verificar, também depois de ir para o Frigorífico
        val outside = move(move(buy(input.copy(qty = "250")), freezer, confirmed = true), Storage.AMBIENT)
        assertEquals("storage", outside.preservation.issue)
        assertEquals("verify", move(outside, fridge).preservation.issue)
        val expired = move(buy(input.copy(dueDate = "2026-11-28")), freezer, confirmed = true)
        assertEquals("expired", expired.preservation.issue)
        assertEquals("2026-11-28", expired.dueDate)
    }

    @Test
    fun `mais frio do que o perfil pede não fica por verificar, e as sobras sem data também não`() = loggedInTest {
        // O leite UHT fechado pede a Despensa, mas no Frigorífico não faz mal, nem ao voltar para a Despensa
        val cold = buy(PurchaseInput(food("Leite UHT", Profiles.AFTER_OPEN), qty = "1000", storage = Storage.FRIDGE))
        assertNull(cold.preservation.issue)
        assertNull(move(cold, Storage.AMBIENT).preservation.issue)
        // Um refrigerado na Despensa esteve fora do frio: fica por verificar, também depois de ir para o Frigorífico
        val warm = buy(PurchaseInput(food("Fiambre", Profiles.CHILLED), qty = "200", storage = Storage.AMBIENT))
        assertEquals("storage", warm.preservation.issue)
        assertEquals("verify", move(warm, Storage.FRIDGE).preservation.issue)
        // As sobras sem data acabaram de ser feitas
        assertNull(buy(PurchaseInput(food("Sopa", Profiles.PREPARED), qty = "500")).preservation.issue)
    }

    @Test
    fun `descongelado sem instrução tem o lembrete da casa do frigorífico`() = loggedInTest {
        // 2 dias no Frigorífico, e a embalagem sem prazo depois de descongelado
        val food = food("Frango", Profiles.CHILLED, Storage.FRIDGE, 2)
        val frozen = move(buy(PurchaseInput(food, qty = "500")), Storage.FREEZER, confirmed = true)
        val thawed = move(frozen, Storage.FRIDGE)
        assertNull(thawed.preservation.issue)
        assertEquals(2, thawed.preservation.thawReviewDays)
        assertEquals(TODAY.plusDays(2).toString() to "review", thawed.dueDate to thawed.preservation.dueReason)
    }

    @Test
    fun `a instrução da unidade aberta condiciona a lista de amanhã e não a de hoje`() = loggedInTest {
        val food = createProduct(ProductInput("Iogurte", dimension = "mass", displayUnitId = unitId("g"),
            profileKey = Profiles.CHILLED, minStock = "200")).product.id
        val code = post("/products/$food/barcodes", BarcodeInput("123", packQty = "200", afterOpenHours = 24)).body<BarcodeDto>().id
        val list = post("/shopping-lists", fields { put("name", "Compras") }).body<ShoppingListDto>().id
        buy(PurchaseInput(food, barcodeId = code))
        val opened = post("/stock/open", OpenInput(food)).body<BatchDto>().lots.single { it.openedOn != null }
        suspend fun missing(day: String) = post("/shopping-lists/refresh", RefreshInput(list, day)).body<RefreshResultDto>().lines.size
        assertEquals(0, missing(TODAY.toString()))
        assertEquals(1, missing(TODAY.plusDays(1).toString()))
        val corrected = put("/stock/lots/${opened.id}", LotInput(barcodeId = code, afterOpenHours = 48)).body<LotDto>()
        assertEquals(opened.preservation.openedAt, corrected.preservation.openedAt)
        assertEquals(0, missing(TODAY.plusDays(1).toString()))
    }

    @Test
    fun `dispensar o lembrete de abertura não apaga o rótulo`() = loggedInTest {
        val food = food("Manteiga", Profiles.CHILLED, "open", 2)
        val label = "2026-12-10"
        buy(PurchaseInput(food, qty = "250", dateMode = "label", labelKind = "use_by", dueDate = label))
        val opened = post("/stock/open", OpenInput(food)).body<BatchDto>().lots.single { it.openedOn != null }
        assertEquals("review", opened.preservation.dueReason)
        assertEquals("2026-12-01", opened.dueDate)
        val edited = put("/stock/lots/${opened.id}", LotInput(skipReview = true)).body<LotDto>()
        assertEquals(label, edited.dueDate)
        assertEquals("use_by", edited.preservation.dueReason)
        assertEquals(label, edited.preservation.labelDate)
    }

    @Test
    fun `um acerto sem data de abertura não inventa uma janela de consumo`() = loggedInTest {
        val food = food("Grão em conserva", Profiles.AFTER_OPEN)
        val code = post("/products/$food/barcodes", BarcodeInput("789", packQty = "400", afterOpenHours = 24)).body<BarcodeDto>().id
        val batch = post("/stock/adjust", AdjustInput(food, parts = listOf(AdjustPart(barcodeId = code, openedQty = "200")))).body<BatchDto>()
        val opened = batch.lots.single()
        assertNull(opened.openedOn)
        assertNull(opened.dueDate)
        assertTrue(opened.preservation.openingUnknown)
        assertEquals("unknown_open", opened.preservation.issue)
        // Um prazo em horas precisa da hora: só o dia não chega.
        assertEquals(HttpStatusCode.BadRequest, put("/stock/lots/${opened.id}", LotInput(barcodeId = code, openedOn = "2026-11-28")).status)
        val corrected = put("/stock/lots/${opened.id}", LotInput(barcodeId = code, openedAt = "2026-11-28T15:00:00Z")).body<LotDto>()
        assertNull(corrected.preservation.issue)
        assertEquals("2026-11-29T15:00:00Z", corrected.preservation.instructionUntil)
    }

    @Test
    fun `um acerto sem data de abertura só pede o que é preciso para contar`() = loggedInTest {
        // O leite UHT vai para o frio ao abrir, mas sem prazo nem lembrete não há nada para contar.
        val milk = food("Leite", Profiles.AFTER_OPEN)
        val milkLot = post("/stock/adjust", AdjustInput(milk, parts = listOf(AdjustPart(openedQty = "1000")))).body<BatchDto>().lots.single()
        assertTrue(milkLot.preservation.openingUnknown)
        assertNull(milkLot.preservation.issue)
        // O lembrete de três dias do fiambre depois de aberto só precisa do dia.
        val ham = createProduct(ProductInput("Fiambre", dimension = "mass", displayUnitId = unitId("g"), profileKey = Profiles.CHILLED, basicKey = "ham")).product.id
        val hamLot = post("/stock/adjust", AdjustInput(ham, parts = listOf(AdjustPart(openedQty = "200")))).body<BatchDto>().lots.single()
        assertEquals("unknown_open", hamLot.preservation.issue)
        // O lote diz quantos dias, para o ecrã explicar porque pede o dia.
        assertEquals(3, hamLot.preservation.openReviewDays)
        assertNull(milkLot.preservation.openReviewDays)
        assertEquals(HttpStatusCode.BadRequest, put("/stock/lots/${hamLot.id}", LotInput(openedOn = "2026-11-30")).status)
        val dated = put("/stock/lots/${hamLot.id}", LotInput(openedOn = "2026-11-28")).body<LotDto>()
        assertNull(dated.preservation.issue)
        assertEquals("2026-11-28", dated.openedOn)
        assertNull(dated.preservation.openedAt)
        assertEquals("2026-12-01", dated.preservation.reviewOn)
    }

    @Test
    fun `lista, receita e desconto ignoram o limite ultrapassado mas contam uma data de preferência`() = loggedInTest {
        val food = createProduct(ProductInput("Arroz", dimension = "mass", displayUnitId = unitId("g"), minStock = "200")).product.id
        val recipe = post("/recipes", RecipeInput("Arroz doce", ingredients = listOf(IngredientInput(food, qty = "200")))).body<RecipeDto>().id
        val list = post("/shopping-lists", fields { put("name", "Compras") }).body<ShoppingListDto>().id
        suspend fun enough() = get("/recipes/$recipe/availability").body<RecipeAvailabilityDto>().allAvailable
        suspend fun missing() = post("/shopping-lists/refresh", RefreshInput(list)).body<RefreshResultDto>().lines.size
        val input = PurchaseInput(food, qty = "200", dateMode = "label", labelKind = "use_by", dueDate = "2026-11-27")
        val expired = buy(input)
        assertFalse(enough())
        assertEquals(1, missing())
        val usable = buy(input.copy(labelKind = "best_before", dueDate = "2026-11-28"))
        assertTrue(enough())
        assertEquals(0, missing())
        val cooked = post("/recipes/$recipe/cook", CookInput()).body<CookResultDto>()
        assertEquals(usable.id, cooked.batch!!.movements.single().lotId)
        assertEquals(expired, get("/stock/lots").body<List<LotDto>>().single())
    }
}

private suspend fun LoggedInApi.food(name: String, profile: String, storage: String? = null, days: Int = 0) = createProduct(
    ProductInput(name, dimension = "mass", displayUnitId = unitId("g"), profileKey = profile, dueRules = listOfNotNull(storage?.let { DueRuleInput(it, days) })),
).product.id

private suspend fun LoggedInApi.buy(input: PurchaseInput) = post("/stock/purchase", input).body<BatchDto>().lots.single()

private suspend fun LoggedInApi.move(lot: LotDto, to: String, confirmed: Boolean = false) =
    post("/stock/transfer", TransferInput(lot.productId, to, lotId = lot.id, freezeConfirmed = confirmed)).body<BatchDto>().lots.single { it.id != lot.id }
