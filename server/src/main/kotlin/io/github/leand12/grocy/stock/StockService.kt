package io.github.leand12.grocy.stock

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.catalog.toBigDecimal
import io.github.leand12.grocy.catalog.toMoney
import io.github.leand12.grocy.catalog.toProductBase
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.enums.IngredientStockRule
import io.github.leand12.grocy.db.enums.ListItemSource
import io.github.leand12.grocy.db.enums.MovementKind
import io.github.leand12.grocy.db.enums.StockMode
import io.github.leand12.grocy.db.enums.StorageKind
import io.github.leand12.grocy.db.enums.UnitDimension
import io.github.leand12.grocy.db.tables.records.ProductBarcodeRecord
import io.github.leand12.grocy.db.tables.records.ProductRecord
import io.github.leand12.grocy.db.tables.records.StockLotRecord
import io.github.leand12.grocy.db.tables.records.StockMovementRecord
import io.github.leand12.grocy.db.tables.references.APP_USER
import io.github.leand12.grocy.db.tables.references.LOCATION
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_BARCODE
import io.github.leand12.grocy.db.tables.references.RECIPE
import io.github.leand12.grocy.db.tables.references.RECIPE_INGREDIENT
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.db.tables.references.STOCK_BATCH
import io.github.leand12.grocy.db.tables.references.STOCK_LOT
import io.github.leand12.grocy.db.tables.references.STOCK_MOVEMENT
import io.github.leand12.grocy.db.tables.references.UNIT
import io.github.leand12.grocy.io
import io.github.leand12.grocy.joinWriteQueue
import io.github.leand12.grocy.money.Money
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.parseDate
import io.github.leand12.grocy.parseMoney
import io.github.leand12.grocy.parseNonNegativeQuantity
import io.github.leand12.grocy.parsePositiveQuantity
import io.github.leand12.grocy.parseServings
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.plan.doneMeals
import io.github.leand12.grocy.plan.resolvePlan
import io.github.leand12.grocy.units.Quantity
import io.ktor.http.HttpStatusCode
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.exception.DataAccessException
import org.jooq.impl.DSL

/**
 * Lotes, operações de stock, histórico, desfazer e aplicar a lista de compras. As regras estão em
 * docs/stock.md; em resumo:
 * - cada operação é um batch, que se desfaz de uma vez;
 * - abrir e transferir criam sempre um lote novo, e os outros atributos de um lote não mudam em operações;
 * - o lote guarda o rótulo, os lembretes e as condições de conservação (docs/conservacao.md);
 * - cada operação bloqueia a linha do produto, por isso as operações sobre um produto ficam em fila.
 */
class StockService(private val db: DSLContext, private val clock: Clock) {

    suspend fun summary(): List<StockSummaryDto> = db.io { ctx ->
        val freezers = ctx.select(LOCATION.ID).from(LOCATION).where(LOCATION.STORAGE.eq(StorageKind.freezer)).fetchSet(LOCATION.ID)
        ctx.selectFrom(STOCK_LOT).where(inStock).orderBy(STOCK_LOT.PRODUCT_ID).fetch()
            .groupBy { it.productId }
            .map { (productId, lots) ->
                val byQuantity = lots.first().stockMode == StockMode.quantity
                StockSummaryDto(
                    productId = productId.toString(),
                    qty = if (byQuantity) lots.total().toString() else null,
                    openedQty = if (byQuantity) lots.filter { it.isOpen }.total().toString() else null,
                    frozenQty = if (byQuantity) lots.filter { it.locationId in freezers }.total().toString() else null,
                    nextDueDate = lots.mapNotNull { it.dueDate }.minByOrNull { it.toEpochDay() }?.toString(),
                )
            }
    }

    suspend fun lots(productId: UUID?, locationId: UUID?, includeEmpty: Boolean): List<LotDto> = db.io { ctx ->
        ctx.selectFrom(STOCK_LOT)
            .where(
                productId?.let { STOCK_LOT.PRODUCT_ID.eq(it) } ?: DSL.noCondition(),
                locationId?.let { STOCK_LOT.LOCATION_ID.eq(it) } ?: DSL.noCondition(),
                if (includeEmpty) DSL.noCondition() else inStock,
            )
            .orderBy(listOf(STOCK_LOT.PRODUCT_ID.asc()) + useOrder)
            .fetch { it.toDto() }
    }

    /**
     * Muda só os atributos que não são stock; não fica no histórico. Com `productId`, reclassifica o lote
     * dentro da família ("afinal era roxa"): a dimensão é a mesma, por isso a quantidade não muda. O preço
     * guarda-se como ao comprar: sem `pricePerQty`, é do lote como está agora (docs/stock.md, Preços).
     */
    suspend fun editLot(id: UUID, input: LotInput): LotDto {
        val dueDate = input.dueDate?.let { parseDate("dueDate", it) }
        val purchasedOn = input.purchasedOn?.let { parseDate("purchasedOn", it) }
        val storeId = input.storeId?.let { parseUuid("storeId", it) }
        val barcodeId = input.barcodeId?.let { parseUuid("barcodeId", it) }
        val productId = input.productId?.let { parseUuid("productId", it) }
        val price = input.price?.let { parseMoney("price", it) }
        val pricePerQty = input.pricePerQty?.let { parsePositiveQuantity("pricePerQty", it) }
        if (pricePerQty != null && price == null) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_price", "'pricePerQty' só vem com 'price'")
        }
        return db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                val current = tx.fetchOne(STOCK_LOT, STOCK_LOT.ID.eq(id)) ?: throw lotNotFound()
                // Reclassificar mexe nos lotes da família, por isso espera pelas operações sobre ela.
                tx.lockFamilies(listOf(current.productId))
                val lot = tx.selectFrom(STOCK_LOT).where(STOCK_LOT.ID.eq(id)).forUpdate().fetchSingle()
                val target = productId ?: lot.productId
                if (target != lot.productId && tx.topOf(target) != tx.topOf(lot.productId)) {
                    throw ApiException(HttpStatusCode.BadRequest, "not_in_family", "O lote só muda para outro produto da mesma família")
                }
                val barcode = barcodeId?.let { tx.barcodeOf(target, it) }
                // Um lote fechado tem embalagens inteiras do código (docs/stock.md, Lotes abertos): trocá-lo não pode deixar um resto.
                if (barcode != null && barcode.id != lot.barcodeId && !lot.isOpen && lot.qty != null) {
                    val dimension = tx.fetchSingle(PRODUCT, PRODUCT.ID.eq(target)).dimension
                    val unit = openingUnit(dimension, barcode.openingQty ?: barcode.packQty)
                    if (unit != null && lot.quantity % unit > Quantity.ZERO) {
                        throw ApiException(HttpStatusCode.BadRequest, "not_whole_packs", "O lote não é um número certo de embalagens desse código")
                    }
                }
                // Um lote esgotado não tem quantidade a que o preço se refira, por isso fica como veio.
                val per = pricePerQty ?: lot.qty?.takeIf { price != null && it.signum() > 0 }?.toQuantity()
                val reclassified = lot.productId != target || lot.barcodeId != barcodeId
                lot.productId = target
                lot.purchasedOn = purchasedOn
                lot.storeId = storeId
                lot.barcodeId = barcodeId
                lot.note = input.note?.trim()?.ifEmpty { null }
                lot.price = price?.toBigDecimal()
                lot.pricePerQty = per?.toBigDecimal()
                val plan = StoragePlan(tx)
                if (reclassified && !lot.isOpen && lot.frozenAt == null && lot.thawStartedAt == null) {
                    // Corrigir a identidade antes da primeira abertura muda as instruções, nunca o sítio físico.
                    if (lot.preservationIssue == "storage") lot.preservationIssue = null
                    plan.capture(lot, barcode, choosePlace = false)
                }
                if (input.verifyConditions && lot.requiredStorage != null && lot.requiredStorage != plan.storageOf(lot.locationId)) {
                    throw ApiException(HttpStatusCode.BadRequest, "invalid_preservation", "O local não respeita a conservação indicada")
                }
                lot.correct(input, dueDate, clock)
                lot.update()
                tx.fetchSingle(STOCK_LOT, STOCK_LOT.ID.eq(id)).toDto()
            }
        }
    }

    suspend fun purchase(userId: UUID, input: PurchaseInput): BatchDto {
        val productId = parseUuid("productId", input.productId)
        val values = NewLot(
            dueDate = input.dueDate?.let { parseDate("dueDate", it) },
            dateMode = input.dateMode,
            labelKind = input.labelKind,
            labelPrecision = input.labelPrecision,
            locationId = input.locationId?.let { parseUuid("locationId", it) },
            purchasedOn = input.purchasedOn?.let { parseDate("purchasedOn", it) },
            storeId = input.storeId?.let { parseUuid("storeId", it) },
            barcodeId = input.barcodeId?.let { parseUuid("barcodeId", it) },
            price = input.price?.let { parseMoney("price", it) },
            pricePerQty = input.pricePerQty?.let { parsePositiveQuantity("pricePerQty", it) },
            note = input.note,
        )
        return operate(userId, productId) { product ->
            val barcode = values.barcodeId?.let { tx.barcodeOf(productId, it) }
            val inputQty = input.qty
            val qty = when {
                product.stockMode == StockMode.presence -> noQuantity(inputQty)
                inputQty != null -> wholePacks(tx.toBase(product, inputQty, input.unitId), barcode)
                else -> tx.onePack(product, barcode)
            }
            val lot = create(newLot(product, qty, values.copy(purchasedOn = values.purchasedOn ?: today, barcode = barcode)), MovementKind.purchase)
            openRest(lot, product.dimension)
        }
    }

    suspend fun consume(userId: UUID, input: ConsumeInput): BatchDto {
        val productId = parseUuid("productId", input.productId)
        val lotId = input.lotId?.let { parseUuid("lotId", it) }
        val locationId = input.locationId?.let { parseUuid("locationId", it) }
        val kind = if (input.spoiled) MovementKind.spoil else MovementKind.consume
        return operate(userId, productId) { product ->
            val lots = tx.lotsInUse(tx.servedBy(product), lotId, locationId)
                .filter { input.spoiled || lotId != null || it.canUse(clock) }
            if (product.stockMode == StockMode.presence) {
                noQuantity(input.qty)
                if (lots.isEmpty()) throw notEnoughStock(null)
                lots.forEach { change(it, Quantity.ZERO, kind) }
                return@operate
            }
            val qty = input.qty?.let { tx.toBase(product, it, input.unitId) } ?: wholeLot(lotId, lots)
            consumeFrom(product, lots, qty, kind, cutUnit = input.unitId?.let { tx.cutUnit(product, it) })
        }
    }

    suspend fun open(userId: UUID, input: OpenInput): BatchDto {
        val productId = parseUuid("productId", input.productId)
        val lotId = input.lotId?.let { parseUuid("lotId", it) }
        val locationId = input.locationId?.let { parseUuid("locationId", it) }
        return operate(userId, productId) { product ->
            val lots = tx.lotsInUse(tx.servedBy(product), lotId, locationId)
            if (lotId != null && lots.singleOrNull()?.isOpen == true) {
                throw ApiException(HttpStatusCode.Conflict, "lot_already_opened", "O lote já está aberto")
            }
            val closed = lots.filter { !it.isOpen && (lotId != null || it.canUse(clock)) }
            val hours = input.afterOpenHours
            if (hours != null) {
                if (lotId == null || hours <= 0) {
                    throw ApiException(HttpStatusCode.BadRequest, "invalid_preservation", "Indica o lote e um número positivo de horas")
                }
                val saved = closed.singleOrNull()?.afterOpenHours
                if (saved != null && saved != hours) {
                    throw ApiException(HttpStatusCode.Conflict, "invalid_preservation", "Confirma a instrução já guardada no lote")
                }
            }
            if (product.stockMode == StockMode.presence) {
                noQuantity(input.qty)
                noQuantity(input.usedQty)
                open(closed.firstOrNull() ?: throw notEnoughStock(null), null, hours = hours)
                return@operate
            }
            // Sem quantidade, abre uma unidade de abertura do primeiro lote fechado; um lote sem código, inteiro.
            val qty = input.qty?.let { tx.toBase(product, it, input.unitId) }
                ?: closed.firstOrNull()?.let { lot -> minOf(openingUnit(product.dimension, lot.openingQty) ?: lot.quantity, lot.quantity) }
                ?: throw notEnoughStock(Quantity.ZERO)
            val used = input.usedQty?.let { tx.toBase(product, it, input.unitId, allowZero = true) }
            if (used != null && used > qty) {
                throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "'usedQty' não pode passar do que se abre")
            }
            val opened = portions(closed, qty).map { (lot, part) ->
                open(lot, part, hours = hours).also { openRest(lot, product.dimension, hours = hours) }
            }
            // O que se gastou logo do que se abriu (a cebola cortada, de que se usou um terço).
            if (used != null && used > Quantity.ZERO) consumeFrom(product, opened, used, MovementKind.consume)
        }
    }

    suspend fun transfer(userId: UUID, input: TransferInput): BatchDto {
        val productId = parseUuid("productId", input.productId)
        val to = parseUuid("toLocationId", input.toLocationId)
        val lotId = input.lotId?.let { parseUuid("lotId", it) }
        val from = input.fromLocationId?.let { parseUuid("fromLocationId", it) }
        return operate(userId, productId) { product ->
            val lots = tx.lotsInUse(tx.servedBy(product), lotId, from)
            if (lotId != null && lots.singleOrNull()?.locationId == to) {
                throw ApiException(HttpStatusCode.BadRequest, "same_location", "O lote já está nessa localização")
            }
            val movable = lots.filter { it.locationId != to }
            if (product.stockMode == StockMode.presence) {
                noQuantity(input.qty)
                if (movable.isEmpty()) throw notEnoughStock(null)
                movable.forEach { lot -> transfer(lot, null, to, input.freezeConfirmed) }
                return@operate
            }
            val qty = input.qty?.let { tx.toBase(product, it, input.unitId) } ?: wholeLot(lotId, movable)
            // Levar parte de uma embalagem fechada abre-a, dos dois lados.
            for ((lot, part) in portions(movable, qty)) {
                val moved = transfer(lot, part, to, input.freezeConfirmed)
                openRest(lot, product.dimension)
                openRest(moved, product.dimension)
            }
        }
    }

    /**
     * Diz-se quanto há, e não quanto mudou (docs/stock.md, Acertar o inventário): o total do produto ou de um lote, ou
     * o que há fechado e aberto de cada parte (os lotes de um código, os sem código ou todos), num batch só.
     */
    suspend fun adjust(userId: UUID, input: AdjustInput): BatchDto {
        val productId = parseUuid("productId", input.productId)
        val lotId = input.lotId?.let { parseUuid("lotId", it) }
        val parts = input.parts.map { part ->
            val barcodeId = part.barcodeId?.let { parseUuid("parts.barcodeId", it) }
            if (barcodeId != null && part.withoutBarcode) {
                throw ApiException(HttpStatusCode.BadRequest, "bad_request", "Uma parte tem um código ou é a dos lotes sem código")
            }
            if (part.closedQty == null && part.openedQty == null) {
                throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "Uma parte leva 'closedQty', 'openedQty' ou os dois")
            }
            PartTarget(barcodeId, part.withoutBarcode, part.closedQty, part.openedQty)
        }
        if (parts.isNotEmpty() && (lotId != null || input.qty != null)) {
            throw ApiException(HttpStatusCode.BadRequest, "bad_request", "'parts' não vem com 'lotId' nem com 'qty'")
        }
        // As partes não se sobrepõem: cada código uma vez, os sem código uma vez, e "todos" só sozinha.
        val selections = parts.map { it.barcodeId?.toString() ?: if (it.withoutBarcode) "sem código" else "todos" }
        if (selections.size != selections.toSet().size || ("todos" in selections && parts.size > 1)) {
            throw ApiException(HttpStatusCode.BadRequest, "bad_request", "As partes repetem lotes")
        }
        val values = NewLot(
            dueDate = input.dueDate?.let { parseDate("dueDate", it) },
            locationId = input.locationId?.let { parseUuid("locationId", it) },
            note = input.note,
        )
        val kind = MovementKind.adjust
        return operate(userId, productId) { product ->
            if (product.stockMode == StockMode.presence) {
                noQuantity(input.qty)
                if (parts.isNotEmpty()) {
                    throw ApiException(HttpStatusCode.BadRequest, "bad_request", "Num produto por presença, acerta-se o produto ou um lote")
                }
                val present = input.present
                    ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "Num produto por presença, acertar leva 'present'")
                if (lotId != null) {
                    val lot = tx.lotOf(tx.servedBy(product), lotId)
                    val target = if (present) null else Quantity.ZERO
                    if (lot.qty?.toQuantity() == target) throw noChange()
                    change(lot, target, kind)
                    return@operate
                }
                val lots = tx.lotsInUse(tx.servedBy(product), null, null)
                when {
                    !present && lots.isNotEmpty() -> lots.forEach { change(it, Quantity.ZERO, kind) }
                    present && lots.isEmpty() -> create(newLot(product, null, values), kind)
                    else -> throw noChange()
                }
                return@operate
            }
            if (input.present != null) {
                throw ApiException(HttpStatusCode.BadRequest, "invalid_value", "'present' é só para produtos por presença; usa 'qty'")
            }
            val served = tx.servedBy(product)
            if (parts.isNotEmpty()) {
                // Todas as partes, mesmo depois de uma que mudou: map em vez de any.
                val changed = parts.map { adjustPart(product, served, it, values, input.unitId) }
                if (changed.none { it }) throw noChange()
                return@operate
            }
            val qty = input.qty?.let { tx.toBase(product, it, input.unitId, allowZero = true) }
                ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "Falta 'qty', a quantidade que há")
            if (lotId != null) {
                val lot = tx.lotOf(served, lotId)
                if (lot.quantity == qty) throw noChange()
                change(lot, qty, kind)
                openRest(lot, product.dimension, known = false)
                return@operate
            }
            // O total: o que sobe é um lote sem código, no produto, onde estão os outros; o que desce sai pela ordem de uso.
            val lots = tx.lotsInUse(served, null, null)
            val total = lots.total()
            when {
                qty > total -> openRest(create(newLot(product, qty - total, values.copy(nearLocationId = lots.firstOrNull()?.locationId)), kind), product.dimension, known = false)
                qty < total -> for ((lot, part) in portions(lots, total - qty)) {
                    change(lot, lot.quantity - part, kind)
                    openRest(lot, product.dimension, known = false)
                }
                else -> throw noChange()
            }
        }
    }

    /**
     * Cozinha uma receita: desconta os ingredientes `consume` com quantidade de produtos por quantidade,
     * escalados para as porções pedidas, num batch com a receita. Se o stock de um produto não chega,
     * desconta o que há e diz o que faltava: se se cozinhou, o stock é que estava errado. Para uma
     * refeição do plano, o batch liga-se a ela e cria-se sempre, porque é ele que a marca como feita.
     * Um ingrediente genérico (um pai) tira da família, ou só da variedade escolhida em `choices`.
     */
    suspend fun cook(userId: UUID, recipeId: UUID, input: CookInput): CookResultDto {
        val requested = input.servings?.let { parseServings("servings", it) }
        val meal = mealOf(input)
        val choices = input.choices.entries.associate { (product, chosen) -> parseUuid("choices", product) to parseUuid("choices", chosen) }
        val (batchId, missing) = mealDoneOnRace {
            db.io { ctx ->
                ctx.transactionResult { cfg ->
                    val tx = DSL.using(cfg)
                    val recipe = tx.fetchOne(RECIPE, RECIPE.ID.eq(recipeId)) ?: throw notFound("recipe_not_found", "Receita não encontrada")
                    meal?.let { (date, slotId) -> tx.requireMealToCook(recipeId, date, slotId) }
                    val base = recipe.servings!!.toQuantity()
                    val servings = requested ?: base
                    // O mesmo produto pode aparecer em duas secções: soma-se antes de descontar.
                    val needs = tx.selectFrom(RECIPE_INGREDIENT)
                        .where(
                            RECIPE_INGREDIENT.RECIPE_ID.eq(recipeId),
                            RECIPE_INGREDIENT.STOCK_RULE.eq(IngredientStockRule.consume),
                            RECIPE_INGREDIENT.QTY.isNotNull,
                        )
                        .fetch()
                        .groupBy({ it.productId }, { it.qty!!.toQuantity().scale(servings, base) })
                        .mapValues { (_, parts) -> parts.fold(Quantity.ZERO, Quantity::plus) }
                    val products = tx.lockFamilies(needs.keys)

                    // De onde tira cada produto: a variedade escolhida, a família de um pai, ou ele próprio.
                    val served = needs.keys.associateWith { tx.servedBy(products.getValue(it)) }
                    val sources = served.mapValues { (productId, family) ->
                        choices[productId]?.let { chosen ->
                            if (chosen !in family) {
                                throw ApiException(HttpStatusCode.BadRequest, "not_in_family", "O produto escolhido não é da família do ingrediente")
                            }
                            listOf(chosen)
                        } ?: family
                    }
                    // Primeiro vê o que há, para só abrir um batch se houver alguma coisa a descontar. As
                    // variedades e os produtos simples ficam primeiro com o stock deles; os pais, com o que sobra.
                    val order = needs.keys.sortedWith(compareBy({ served.getValue(it).size > 1 }, { it }))
                    val totals = mutableMapOf<UUID, Quantity>()
                    val taken = mutableMapOf<UUID, Quantity>()
                    val takes = mutableListOf<Pair<ProductRecord, Quantity>>()
                    val missing = mutableListOf<MissingDto>()
                    for (productId in order) {
                        val product = products.getValue(productId)
                        val needed = needs.getValue(productId)
                        // Num produto por presença, consume comporta-se como check: nunca se desconta.
                        if (product.stockMode != StockMode.quantity || needed == Quantity.ZERO) continue
                        val source = sources.getValue(productId)
                        val available = source.fold(Quantity.ZERO) { sum, id ->
                            sum + totals.getOrPut(id) { tx.lotsInUse(listOf(id), null, null).filter { it.canUse(clock) }.total() } - (taken[id] ?: Quantity.ZERO)
                        }
                        if (available < needed) missing += MissingDto(productId.toString(), needed.toString(), (needed - available).toString())
                        val take = minOf(needed, available)
                        if (take == Quantity.ZERO) continue
                        takes += product to take
                        // Quem tira de vários produtos (um pai) vem depois de todos os outros: chega saber o total.
                        if (source.size == 1) taken[source.single()] = (taken[source.single()] ?: Quantity.ZERO) + take
                    }
                    val batchId = if (takes.isEmpty() && meal == null) {
                        null
                    } else {
                        Ledger.start(tx, userId, clock, recipeId, meal).run {
                            // Os lotes leem-se outra vez antes de cada desconto: gastar parte de uma embalagem
                            // abre-a num lote novo, que o desconto seguinte da família tem de ver.
                            for ((product, qty) in takes) {
                                consumeFrom(product, tx.lotsInUse(sources.getValue(product.id!!), null, null).filter { it.canUse(clock) }, qty, MovementKind.consume)
                            }
                            batchId
                        }
                    }
                    batchId to missing
                }
            }
        }
        return CookResultDto(batchId?.let { batch(it) }, missing)
    }

    /** Duas pessoas a cozinhar a mesma refeição ao mesmo tempo: o índice único só deixa passar uma. */
    private suspend fun <T> mealDoneOnRace(block: suspend () -> T): T = try {
        block()
    } catch (e: DataAccessException) {
        if (e.message?.contains("stock_batch_meal_done") == true) throw mealAlreadyDone("A refeição já foi feita") else throw e
    }

    private fun mealAlreadyDone(message: String) = ApiException(HttpStatusCode.Conflict, "meal_already_done", message)

    /** A refeição de [input], se vier: a data e a refeição do dia, as duas ou nenhuma. */
    private fun mealOf(input: CookInput): Pair<LocalDate, UUID>? {
        if ((input.mealDate == null) != (input.slotId == null)) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_meal", "'mealDate' e 'slotId' vêm os dois ou nenhum")
        }
        val date = input.mealDate?.let { parseDate("mealDate", it) } ?: return null
        return date to parseUuid("slotId", input.slotId!!)
    }

    /**
     * Cozinhar para uma refeição: a receita tem de estar no plano dela, e a refeição ainda não pode estar
     * feita. Duas pessoas ao mesmo tempo esbarram no índice único, que dá o mesmo erro.
     */
    private fun DSLContext.requireMealToCook(recipeId: UUID, date: LocalDate, slotId: UUID) {
        val planned = resolvePlan(date, date).any { meal -> meal.slotId == slotId && meal.entries.any { it.recipeId == recipeId } }
        if (!planned) throw ApiException(HttpStatusCode.BadRequest, "recipe_not_planned", "A receita não está no plano de $date nessa refeição")
        doneMeals(date, date)[date to slotId]?.let { done ->
            val who = done.userId?.let { id -> fetchOne(APP_USER, APP_USER.ID.eq(UUID.fromString(id)))?.displayName }
            val time = OffsetDateTime.parse(done.cookedAt).atZoneSameInstant(clock.zone).toLocalTime().withSecond(0).withNano(0)
            throw mealAlreadyDone("A refeição de $date já foi feita${who?.let { " por $it" }.orEmpty()} às $time")
        }
    }

    /**
     * Do mais recente para o mais antigo. Os batches sem movimentos, como uma compra desfeita, não aparecem,
     * a não ser os que marcam uma refeição como feita (cozinhar sem nada a descontar), e só no histórico geral.
     */
    suspend fun batches(productId: UUID?, limit: Int): List<BatchDto> = db.io { ctx ->
        val touched = DSL.selectOne()
            .from(STOCK_MOVEMENT)
            .join(STOCK_LOT).on(STOCK_LOT.ID.eq(STOCK_MOVEMENT.LOT_ID))
            .where(STOCK_MOVEMENT.BATCH_ID.eq(STOCK_BATCH.ID), productId?.let { STOCK_LOT.PRODUCT_ID.eq(it) } ?: DSL.noCondition())
        val meal = if (productId == null) STOCK_BATCH.MEAL_DATE.isNotNull else DSL.falseCondition()
        ctx.batchDtos(DSL.exists(touched).or(meal), limit)
    }

    /**
     * Devolve cada lote à quantidade de antes, do último movimento para o primeiro, se ainda estiver
     * como o batch o deixou. Depois apaga os lotes que o batch criou e devolve à lista os itens que aplicou.
     */
    suspend fun undo(batchId: UUID): BatchDto {
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                tx.joinWriteQueue()
                val batch = tx.selectFrom(STOCK_BATCH).where(STOCK_BATCH.ID.eq(batchId)).forUpdate().fetchOne()
                    ?: throw notFound("batch_not_found", "Batch não encontrado")
                if (batch.undoneAt != null) throw ApiException(HttpStatusCode.Conflict, "already_undone", "Este batch já foi desfeito")

                val movements = tx.selectFrom(STOCK_MOVEMENT)
                    .where(STOCK_MOVEMENT.BATCH_ID.eq(batchId))
                    .orderBy(STOCK_MOVEMENT.ID.desc())
                    .fetch()
                val lotIds = movements.map { it.lotId }.toSet()
                tx.lockFamilies(tx.selectDistinct(STOCK_LOT.PRODUCT_ID).from(STOCK_LOT).where(STOCK_LOT.ID.`in`(lotIds)).fetch(STOCK_LOT.PRODUCT_ID).filterNotNull())
                val lots = tx.selectFrom(STOCK_LOT).where(STOCK_LOT.ID.`in`(lotIds)).forUpdate().fetch().associateBy { it.id!! }

                val restored = lots.mapValuesTo(mutableMapOf()) { (_, lot) -> lot.qty?.toQuantity() }
                for (movement in movements) {
                    if (restored.getValue(movement.lotId) != movement.qtyAfter?.toQuantity()) {
                        throw ApiException(
                            HttpStatusCode.Conflict,
                            "undo_conflict",
                            "O lote ${movement.lotId} mudou depois deste batch: desfaz primeiro o que veio a seguir",
                        )
                    }
                    restored[movement.lotId] = movement.qtyBefore?.toQuantity()
                }
                for ((id, qty) in restored) {
                    if (qty != lots.getValue(id).qty?.toQuantity()) {
                        tx.update(STOCK_LOT).set(STOCK_LOT.QTY, qty?.toBigDecimal()).where(STOCK_LOT.ID.eq(id)).execute()
                    }
                }

                // Os lotes que só existiam por causa deste batch: voltam a 0 e não têm movimentos de outros
                // batches por desfazer. Apagados (com os seus movimentos), uma compra desfeita não fica no
                // histórico nem conta para o último preço, que o telemóvel calcula a partir dos lotes.
                val other = STOCK_MOVEMENT.`as`("other")
                tx.deleteFrom(STOCK_LOT)
                    .where(
                        STOCK_LOT.ID.`in`(lotIds),
                        STOCK_LOT.QTY.eq(BigDecimal.ZERO),
                        DSL.notExists(
                            DSL.selectOne()
                                .from(other)
                                .join(STOCK_BATCH).on(STOCK_BATCH.ID.eq(other.BATCH_ID))
                                .where(other.LOT_ID.eq(STOCK_LOT.ID), other.BATCH_ID.ne(batchId), STOCK_BATCH.UNDONE_AT.isNull),
                        ),
                    )
                    .execute()

                tx.restoreItems(batchId)
                tx.update(STOCK_BATCH).set(STOCK_BATCH.UNDONE_AT, DSL.currentOffsetDateTime()).where(STOCK_BATCH.ID.eq(batchId)).execute()
            }
        }
        return batch(batchId)
    }

    /**
     * Aplica ao stock os itens riscados de todas as listas, desde que sejam exatamente os que a app
     * está a mostrar, nas mesmas versões. Cada item com produto passa a um lote comprado; os itens em
     * texto livre ficam na lista.
     */
    suspend fun applyShoppingList(userId: UUID, input: ApplyInput): ApplyResultDto {
        val shown = input.items.associate { parseUuid("items.id", it.id) to it.version }
        val (batchId, pending) = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                tx.joinWriteQueue()
                val carted = tx.selectFrom(SHOPPING_LIST_ITEM)
                    .where(SHOPPING_LIST_ITEM.IN_CART.isTrue, SHOPPING_LIST_ITEM.APPLIED_BATCH_ID.isNull)
                    .orderBy(SHOPPING_LIST_ITEM.ID)
                    .forUpdate()
                    .fetch()
                if (shown.size != input.items.size || carted.associate { it.id!! to it.version } != shown) {
                    throw ApiException(HttpStatusCode.Conflict, "list_changed", "Os itens riscados mudaram entretanto: sincroniza e tenta outra vez")
                }
                val items = carted.filter { it.productId != null }
                if (items.isEmpty()) throw ApiException(HttpStatusCode.BadRequest, "nothing_to_apply", "Não há itens riscados com produto")

                val products = tx.lockFamilies(items.map { it.productId!! })
                val stores = tx.select(SHOPPING_LIST.ID, SHOPPING_LIST.STORE_ID)
                    .from(SHOPPING_LIST)
                    .where(SHOPPING_LIST.ID.`in`(items.map { it.listId }))
                    .fetchMap(SHOPPING_LIST.ID, SHOPPING_LIST.STORE_ID)
                // run: chama o bloco com o Ledger como `this` e devolve o resultado do bloco.
                val batchId = Ledger.start(tx, userId, clock).run {
                    for (item in items) {
                        val product = products.getValue(item.productId!!)
                        val barcode = item.barcodeId?.let { tx.barcodeOf(product.id!!, it) }
                        val qty = when (product.stockMode) {
                            StockMode.presence -> null
                            else -> item.qty?.toQuantity()?.let { wholePacks(it, barcode) } ?: tx.onePack(product, barcode)
                        }
                        val values = NewLot(
                            purchasedOn = today,
                            storeId = stores[item.listId],
                            barcodeId = item.barcodeId,
                            price = item.price?.toMoney(),
                            pricePerQty = item.pricePerQty?.toQuantity(),
                            barcode = barcode,
                        )
                        openRest(create(newLot(product, qty, values), MovementKind.purchase), product.dimension)
                    }
                    batchId
                }
                tx.update(SHOPPING_LIST_ITEM)
                    .set(SHOPPING_LIST_ITEM.APPLIED_BATCH_ID, batchId)
                    .where(SHOPPING_LIST_ITEM.ID.`in`(items.map { it.id }))
                    .execute()
                batchId to carted.filter { it.productId == null }.map { it.id.toString() }
            }
        }
        return ApplyResultDto(batch(batchId), pending)
    }

    /** Uma operação sobre um produto: bloqueia a família dele, abre um batch e devolve-o no fim. */
    private suspend fun operate(userId: UUID, productId: UUID, block: Ledger.(ProductRecord) -> Unit): BatchDto {
        val batchId = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                val product = tx.lockFamilies(listOf(productId))[productId] ?: throw notFound("product_not_found", "Produto não encontrado")
                Ledger.start(tx, userId, clock).apply { block(product) }.batchId
            }
        }
        return batch(batchId)
    }

    private suspend fun batch(id: UUID): BatchDto = db.io { it.batchDtos(STOCK_BATCH.ID.eq(id), limit = 1).single() }

}

/** Com quantidade, ou "há" (NULL). */
internal val inStock: Condition = STOCK_LOT.QTY.isNull.or(STOCK_LOT.QTY.gt(BigDecimal.ZERO))

/** A ordem de uso: os abertos primeiro, depois a validade mais próxima e a compra mais antiga. */
internal val useOrder = listOf(
    DSL.field(STOCK_LOT.OPENED_ON.isNull.and(STOCK_LOT.OPENING_UNKNOWN.isFalse)).asc(),
    STOCK_LOT.DUE_DATE.asc().nullsLast(),
    STOCK_LOT.INSTRUCTION_UNTIL.asc().nullsLast(),
    STOCK_LOT.PURCHASED_ON.asc().nullsLast(),
    STOCK_LOT.ID.asc(),
)

/** A quantidade de um lote por quantidade (num lote por presença, é NULL). */
private val StockLotRecord.quantity: Quantity get() = qty!!.toQuantity()

private fun List<StockLotRecord>.total() = fold(Quantity.ZERO) { sum, lot -> sum + lot.quantity }

/**
 * Devolve à lista os itens que o batch aplicou. Só pode haver um item automático por produto: se,
 * entretanto, o cálculo do que falta criou outro, esse novo é apagado, porque foi calculado a partir de
 * um stock que se está a desfazer; se já estiver no carrinho, fica, e o antigo volta como manual.
 */
private fun DSLContext.restoreItems(batchId: UUID) {
    val restored = selectFrom(SHOPPING_LIST_ITEM).where(SHOPPING_LIST_ITEM.APPLIED_BATCH_ID.eq(batchId)).forUpdate().fetch()
    val autoByProduct = restored.filter { it.source == ListItemSource.auto }.associateBy { it.productId!! }
    val newer = selectFrom(SHOPPING_LIST_ITEM)
        .where(
            SHOPPING_LIST_ITEM.PRODUCT_ID.`in`(autoByProduct.keys),
            SHOPPING_LIST_ITEM.SOURCE.eq(ListItemSource.auto),
            SHOPPING_LIST_ITEM.APPLIED_BATCH_ID.isNull,
        )
        .forUpdate()
        .fetch()
    for (item in newer) {
        if (item.inCart == true) {
            update(SHOPPING_LIST_ITEM).set(SHOPPING_LIST_ITEM.SOURCE, ListItemSource.manual)
                .where(SHOPPING_LIST_ITEM.ID.eq(autoByProduct.getValue(item.productId!!).id))
                .execute()
        } else {
            item.delete()
        }
    }
    update(SHOPPING_LIST_ITEM).setNull(SHOPPING_LIST_ITEM.APPLIED_BATCH_ID).where(SHOPPING_LIST_ITEM.APPLIED_BATCH_ID.eq(batchId)).execute()
}

/**
 * Tira [qty] de um produto por quantidade, dos [lots] pela ordem dada. A embalagem começada de um lote fechado
 * fica aberta (openRest); as embalagens inteiras continuam fechadas. Com [cutUnit], gastou-se numa unidade que se
 * corta (a cebola em un), e o resto da última unidade tirada de um lote fechado sem código fica aberto.
 */
private fun Ledger.consumeFrom(product: ProductRecord, lots: List<StockLotRecord>, qty: Quantity, kind: MovementKind, cutUnit: Quantity? = null) {
    for ((lot, part) in portions(lots, qty)) {
        val closed = !lot.isOpen
        change(lot, lot.quantity - part, kind)
        openRest(lot, product.dimension)
        if (cutUnit != null && closed && lot.barcodeId == null && storage.storageOf(lot.locationId) != StorageKind.freezer) {
            // 0,5 un de 450 g de cebolas: tiram-se 75 g, e os outros 75 g dessa cebola ficam abertos.
            val rest = minOf((cutUnit - part % cutUnit) % cutUnit, lot.quantity)
            if (rest > Quantity.ZERO) open(lot, rest)
        }
    }
}

/**
 * A unidade que se corta, ao gastar numa unidade de contagem (un) um produto em massa ou volume (docs/stock.md,
 * Consumir): a cebola em un. Na unidade base; null noutra unidade, ou num produto contado à unidade.
 */
private fun DSLContext.cutUnit(product: ProductRecord, unitId: String): Quantity? {
    if (product.dimension == UnitDimension.count) return null
    val unit = fetchOne(UNIT, UNIT.ID.eq(parseUuid("unitId", unitId))) ?: return null
    if (unit.dimension == UnitDimension.mass || unit.dimension == UnitDimension.volume) return null
    return toProductBase(product.id!!, product.dimension, Quantity.ONE, unit.id!!)
}

/** Uma parte do acertar, já com o código lido; as quantidades leem-se dentro da operação, com o produto. */
private class PartTarget(val barcodeId: UUID?, val withoutBarcode: Boolean, val closedQty: String?, val openedQty: String?)

/**
 * Acerta o que há fechado e aberto numa parte (docs/stock.md, Acertar o inventário). O que sobe fica com o código, no
 * produto dele, e vai para o sítio do tipo do código, como ao comprar; o aberto que sobe abre logo, com as regras de
 * abrir. O que desce sai pela ordem de uso. Devolve false se a parte já estava assim.
 */
private fun Ledger.adjustPart(product: ProductRecord, served: List<UUID>, part: PartTarget, values: NewLot, unitId: String?): Boolean {
    val barcode = part.barcodeId?.let { id ->
        tx.fetchOne(PRODUCT_BARCODE, PRODUCT_BARCODE.ID.eq(id), PRODUCT_BARCODE.PRODUCT_ID.`in`(served))
            ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_reference", "O código de barras não é deste produto")
    }
    val closedTarget = part.closedQty?.let { tx.toBase(product, it, unitId, allowZero = true) }
    val openedTarget = part.openedQty?.let { tx.toBase(product, it, unitId, allowZero = true) }
    // Lidos outra vez para o aberto: acertar o fechado pode ter aberto um resto.
    fun lots(opened: Boolean) = tx.lotsInUse(served, null, null).filter { lot ->
        (lot.isOpen) == opened && when {
            barcode != null -> lot.barcodeId == barcode.id
            part.withoutBarcode -> lot.barcodeId == null
            else -> true
        }
    }
    val owner = barcode?.let { tx.fetchSingle(PRODUCT, PRODUCT.ID.eq(it.productId)) } ?: product
    // Sem regra, o que sobe vai para onde estão os lotes da parte e, sem eles, os do produto.
    val all = tx.lotsInUse(served, null, null)
    val near = (lots(opened = false) + lots(opened = true)).firstOrNull()?.locationId ?: all.firstOrNull()?.locationId
    val fresh = values.copy(barcodeId = barcode?.id, barcode = barcode, nearLocationId = near)
    val kind = MovementKind.adjust
    var changed = false
    closedTarget?.let { target ->
        val closed = lots(opened = false)
        val now = closed.total()
        if (target > now) openRest(create(newLot(owner, target - now, fresh), kind), product.dimension, known = false)
        if (target < now) {
            for ((lot, taken) in portions(closed, now - target)) {
                change(lot, lot.quantity - taken, kind)
                openRest(lot, product.dimension, known = false)
            }
        }
        changed = changed || target != now
    }
    openedTarget?.let { target ->
        val opened = lots(opened = true)
        val now = opened.total()
        if (target > now) createOpened(newLot(owner, target - now, fresh), kind)
        if (target < now) for ((lot, taken) in portions(opened, now - target)) change(lot, lot.quantity - taken, kind)
        changed = changed || target != now
    }
    return changed
}

/** Os atributos de um lote novo que o pedido pode trazer. */
private data class NewLot(
    val dueDate: LocalDate? = null,
    val dateMode: String? = null,
    val labelKind: String? = null,
    val labelPrecision: String? = null,
    val locationId: UUID? = null,
    val purchasedOn: LocalDate? = null,
    val storeId: UUID? = null,
    val barcodeId: UUID? = null,
    val price: Money? = null,
    val pricePerQty: Quantity? = null,
    val note: String? = null,
    val barcode: ProductBarcodeRecord? = null,
    /** Ao acertar, sem sítio pedido nem regra: o sítio dos outros lotes, onde o que se contou está. */
    val nearLocationId: UUID? = null,
)

/**
 * Um lote novo de [product] (docs/stock.md, Comprar). Sem localização, vai para um sítio do tipo do código, se
 * ele tiver tipo, ou segue o perfil. A data impressa fica separada do lembrete. Num lote por
 * quantidade, um preço sem pricePerQty é do lote inteiro e fica guardado por
 * essa quantidade, para continuar certo quando o lote for dividido ao abrir ou transferir.
 */
private fun Ledger.newLot(product: ProductRecord, qty: Quantity?, values: NewLot): StockLotRecord {
    if (values.pricePerQty != null && values.price == null) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_price", "'pricePerQty' só vem com 'price'")
    }
    return tx.newRecord(STOCK_LOT).apply {
        productId = product.id!!
        stockMode = product.stockMode!!
        this.qty = qty?.toBigDecimal()
        setDate(values.dateMode, values.dueDate, values.labelKind, values.labelPrecision)
        locationId = values.locationId
        purchasedOn = values.purchasedOn
        storeId = values.storeId
        barcodeId = values.barcodeId
        price = values.price?.toBigDecimal()
        pricePerQty = (values.pricePerQty ?: qty?.takeIf { values.price != null })?.toBigDecimal()
        note = values.note?.trim()?.ifEmpty { null }
        storage.capture(this, values.barcode, values.nearLocationId)
        project(clock.zone)
    }
}

/**
 * Bloqueia o topo da família de cada produto (o pai, ou o próprio produto), pela ordem dos ids: duas
 * operações com vários produtos nunca se bloqueiam uma à outra, e quem gasta "Batata" e quem gasta
 * "Batata roxa" esperam um pelo outro. NO KEY UPDATE não impede outras transações de criar linhas que
 * referem o produto (itens da lista). Devolve os produtos pedidos.
 */
private fun DSLContext.lockFamilies(ids: Collection<UUID>): Map<UUID, ProductRecord> {
    val tops = select(DSL.coalesce(PRODUCT.PARENT_ID, PRODUCT.ID)).from(PRODUCT).where(PRODUCT.ID.`in`(ids)).fetch { it.value1()!! }
    selectFrom(PRODUCT).where(PRODUCT.ID.`in`(tops)).orderBy(PRODUCT.ID).forNoKeyUpdate().fetch()
    return selectFrom(PRODUCT).where(PRODUCT.ID.`in`(ids)).fetch().associateBy { it.id!! }
}

/** Os produtos cujos lotes servem a [product] (docs/stock.md, Ordem de uso): num pai, a família; noutro, só ele. */
private fun DSLContext.servedBy(product: ProductRecord): List<UUID> =
    listOf(product.id!!) + select(PRODUCT.ID).from(PRODUCT).where(PRODUCT.PARENT_ID.eq(product.id)).fetch { it.value1()!! }

/** Os lotes com stock de [products], pela ordem de uso. Com [lotId], só esse lote (404 se não for de nenhum deles). */
private fun DSLContext.lotsInUse(products: Collection<UUID>, lotId: UUID?, locationId: UUID?): List<StockLotRecord> {
    if (lotId != null) lotOf(products, lotId)
    return selectFrom(STOCK_LOT)
        .where(
            STOCK_LOT.PRODUCT_ID.`in`(products),
            inStock,
            lotId?.let { STOCK_LOT.ID.eq(it) } ?: DSL.noCondition(),
            locationId?.let { STOCK_LOT.LOCATION_ID.eq(it) } ?: DSL.noCondition(),
        )
        .orderBy(useOrder)
        .fetch()
}

private fun DSLContext.lotOf(products: Collection<UUID>, lotId: UUID): StockLotRecord =
    fetchOne(STOCK_LOT, STOCK_LOT.ID.eq(lotId), STOCK_LOT.PRODUCT_ID.`in`(products)) ?: throw lotNotFound()

/** Reparte [qty] pelos lotes, pela ordem dada. Se não chegarem, falha antes de mudar alguma coisa. */
private fun portions(lots: List<StockLotRecord>, qty: Quantity): List<Pair<StockLotRecord, Quantity>> {
    val available = lots.total()
    if (available < qty) throw notEnoughStock(available)
    var remaining = qty
    return buildList {
        for (lot in lots) {
            if (remaining == Quantity.ZERO) break
            val part = minOf(remaining, lot.quantity)
            add(lot to part)
            remaining -= part
        }
    }
}

/**
 * Com um código, compra-se em embalagens inteiras (docs/stock.md, Comprar): não há meias embalagens, por isso o que
 * não der um número certo sobe para a embalagem seguinte. Sem código, fica como veio.
 */
private fun wholePacks(qty: Quantity, barcode: ProductBarcodeRecord?): Quantity {
    val pack = barcode?.packQty?.toQuantity()?.takeIf { it > Quantity.ZERO } ?: return qty
    return Quantity((qty.milli + pack.milli - 1) / pack.milli * pack.milli)
}

/** Sem `qty`, só com um lote indicado: o lote inteiro. */
private fun wholeLot(lotId: UUID?, lots: List<StockLotRecord>): Quantity {
    if (lotId == null) throw missingQuantity()
    return lots.singleOrNull()?.quantity ?: throw notEnoughStock(Quantity.ZERO)
}

/** A quantidade do pedido, na unidade base do produto. Sem [unitId], já vem na base. */
private fun DSLContext.toBase(product: ProductRecord, qty: String, unitId: String?, allowZero: Boolean = false): Quantity {
    val parsed = if (allowZero) parseNonNegativeQuantity("qty", qty) else parsePositiveQuantity("qty", qty)
    val unit = unitId?.let { parseUuid("unitId", it) } ?: return parsed
    val base = toProductBase(product.id!!, product.dimension, parsed, unit)
    if (base == Quantity.ZERO && parsed != Quantity.ZERO) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "'qty' fica a zero na unidade base")
    }
    return base
}

/** Um produto por presença não tem quantidade. `Nothing?` só admite null, por isso serve onde se espera uma quantidade. */
private fun noQuantity(qty: String?): Nothing? {
    if (qty != null) throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "Um produto por presença não tem quantidade")
    return null
}

/**
 * "Sem quantidade, uma embalagem": a do código lido; senão a do código preferido; sem nenhuma, 1
 * unidade de visualização.
 */
internal fun DSLContext.onePack(product: ProductRecord, barcode: ProductBarcodeRecord?): Quantity =
    barcode?.packQty?.toQuantity()
        ?: preferredBarcode(product)?.packQty?.toQuantity()
        ?: toProductBase(product.id!!, product.dimension, Quantity.ONE, product.displayUnitId)

/**
 * O código preferido (docs/modelo-de-dados.md, Produtos e códigos de barras): o último comprado; sem
 * compras, o mais antigo. Um pai sem códigos seus usa os da família.
 */
internal fun DSLContext.preferredBarcode(product: ProductRecord): ProductBarcodeRecord? =
    lastBought(listOf(product.id!!)) ?: product.takeIf { it.parentId == null }?.let { lastBought(servedBy(it)) }

/**
 * O código do lote comprado mais recente, como no último preço: os que entraram, e não os que vieram de
 * dividir outro. Os lotes sem data de compra vêm depois dos outros, e os códigos nunca comprados no fim,
 * o mais antigo primeiro. Os ids dos lotes são UUIDv7, que crescem com o tempo.
 */
private fun DSLContext.lastBought(products: Collection<UUID>): ProductBarcodeRecord? =
    select(PRODUCT_BARCODE.asterisk())
        .from(PRODUCT_BARCODE)
        .leftJoin(STOCK_LOT).on(STOCK_LOT.BARCODE_ID.eq(PRODUCT_BARCODE.ID), STOCK_LOT.SOURCE_LOT_ID.isNull)
        .where(PRODUCT_BARCODE.PRODUCT_ID.`in`(products))
        .orderBy(
            STOCK_LOT.PURCHASED_ON.desc().nullsLast(),
            STOCK_LOT.ID.desc().nullsLast(),
            PRODUCT_BARCODE.CREATED_AT,
            PRODUCT_BARCODE.ID,
        )
        .limit(1)
        .fetchOneInto(PRODUCT_BARCODE)

/**
 * O que se abre de cada vez num lote (docs/stock.md, Lotes abertos): num produto contado à unidade, 1 un, mesmo com o
 * código de um pack, porque abrir o pack não abre os iogurtes; com código, o conteúdo dele. Um lote sem código, em
 * massa ou volume, não tem: pode ser um frasco ou muitas courgettes, por isso nunca abre sozinho.
 */
private fun openingUnit(dimension: UnitDimension, captured: BigDecimal?): Quantity? =
    if (dimension == UnitDimension.count) Quantity.ONE else captured?.toQuantity()

/**
 * Um lote fechado tem sempre um número certo de unidades de abertura (docs/stock.md, Lotes abertos): se uma operação
 * deixou um resto, abre-o, com as regras de abrir. Sem regra de abertura, só fica marcado como aberto.
 */
private fun Ledger.openRest(lot: StockLotRecord, dimension: UnitDimension, known: Boolean = true, hours: Int? = null) {
    if (lot.isOpen || lot.qty == null) return
    val unit = openingUnit(dimension, lot.openingQty) ?: return
    val rest = lot.quantity % unit
    if (rest > Quantity.ZERO) open(lot, rest, known = known, hours = hours)
}

private fun DSLContext.barcodeOf(productId: UUID, barcodeId: UUID): ProductBarcodeRecord =
    fetchOne(PRODUCT_BARCODE, PRODUCT_BARCODE.ID.eq(barcodeId), PRODUCT_BARCODE.PRODUCT_ID.eq(productId))
        ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_reference", "O código de barras não é deste produto")

/** Os batches com os seus movimentos, pela ordem em que aconteceram, e o estado atual dos lotes. */
private fun DSLContext.batchDtos(condition: Condition, limit: Int): List<BatchDto> {
    val batches = selectFrom(STOCK_BATCH)
        .where(condition)
        .orderBy(STOCK_BATCH.CREATED_AT.desc(), STOCK_BATCH.ID.desc())
        .limit(limit)
        .fetch()
    val movements = selectFrom(STOCK_MOVEMENT)
        .where(STOCK_MOVEMENT.BATCH_ID.`in`(batches.map { it.id }))
        .orderBy(STOCK_MOVEMENT.ID)
        .fetch()
    val lots = selectFrom(STOCK_LOT).where(STOCK_LOT.ID.`in`(movements.map { it.lotId })).fetch().associateBy { it.id!! }
    val byBatch = movements.groupBy { it.batchId }
    return batches.map { batch ->
        val own = byBatch[batch.id].orEmpty()
        BatchDto(
            id = batch.id!!.toString(),
            userId = batch.userId?.toString(),
            recipeId = batch.recipeId?.toString(),
            createdAt = batch.createdAt!!.toString(),
            undoneAt = batch.undoneAt?.toString(),
            movements = own.map { it.toDto(lots.getValue(it.lotId).productId) },
            lots = own.map { it.lotId }.distinct().map { lots.getValue(it).toDto() },
        )
    }
}

private fun StockMovementRecord.toDto(productId: UUID) = MovementDto(
    id = id!!.toString(),
    lotId = lotId.toString(),
    productId = productId.toString(),
    kind = kind.literal,
    qtyBefore = qtyBefore?.toQuantity()?.toString(),
    qtyAfter = qtyAfter?.toQuantity()?.toString(),
)

private fun notEnoughStock(available: Quantity?) = ApiException(
    HttpStatusCode.Conflict,
    "not_enough_stock",
    if (available == null) "Não há stock deste produto" else "Não há stock suficiente: há $available na unidade base",
)

private fun missingQuantity() = ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "Falta 'qty' (ou 'lotId', para o lote inteiro)")

private fun noChange() = ApiException(HttpStatusCode.BadRequest, "no_change", "O stock já é esse")

private fun lotNotFound() = notFound("lot_not_found", "Lote não encontrado")

/** O topo da família de um produto: o pai, ou ele próprio. */
private fun DSLContext.topOf(productId: UUID): UUID =
    select(DSL.coalesce(PRODUCT.PARENT_ID, PRODUCT.ID)).from(PRODUCT).where(PRODUCT.ID.eq(productId)).fetchOne()?.value1()
        ?: throw notFound("product_not_found", "Produto não encontrado")
