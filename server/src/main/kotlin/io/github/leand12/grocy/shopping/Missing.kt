package io.github.leand12.grocy.shopping

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.auth.UserPrincipal
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.enums.IngredientStockRule
import io.github.leand12.grocy.db.enums.ListItemSource
import io.github.leand12.grocy.db.enums.MealEntryKind
import io.github.leand12.grocy.db.enums.StockMode
import io.github.leand12.grocy.db.tables.records.ProductRecord
import io.github.leand12.grocy.db.tables.records.ShoppingListItemRecord
import io.github.leand12.grocy.db.tables.records.StockLotRecord
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_BARCODE
import io.github.leand12.grocy.db.tables.references.RECIPE
import io.github.leand12.grocy.db.tables.references.RECIPE_INGREDIENT
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.db.tables.references.STOCK_LOT
import io.github.leand12.grocy.io
import io.github.leand12.grocy.joinWriteQueue
import io.github.leand12.grocy.parseDate
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.plan.resolvePlan
import io.github.leand12.grocy.stock.inStock
import io.github.leand12.grocy.stock.onePack
import io.github.leand12.grocy.stock.preferredBarcode
import io.github.leand12.grocy.units.Quantity
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jooq.DSLContext
import org.jooq.impl.DSL
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * O que falta para as refeições do plano até à próxima ida às compras, para o stock mínimo e para os
 * produtos a manter em casa (docs/lista-de-compras.md, O que falta). O resultado fica nos itens
 * automáticos: um por produto, em todas as listas.
 */
class MissingService(private val db: DSLContext, private val clock: Clock) {

    suspend fun refresh(user: UserPrincipal, input: RefreshInput): RefreshResultDto {
        val listId = parseUuid("listId", input.listId)
        val today = LocalDate.now(clock)
        val until = input.until?.let { parseDate("until", it) } ?: today.plusDays(DEFAULT_DAYS - 1)
        if (ChronoUnit.DAYS.between(today, until) !in 0 until MAX_DAYS) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_range", "'until' vai de hoje até daqui a ${MAX_DAYS - 1} dias")
        }
        return db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                tx.joinWriteQueue()
                if (!tx.fetchExists(SHOPPING_LIST, SHOPPING_LIST.ID.eq(listId))) {
                    throw ApiException(HttpStatusCode.BadRequest, "invalid_reference", "A lista $listId não existe")
                }
                Refresh(tx, user, today, until, clock.millis()).run(listId)
            }
        }
    }

    private companion object {
        const val DEFAULT_DAYS = 7L
        const val MAX_DAYS = 62L
    }
}

/** O que o plano pede de um produto no horizonte. */
private class Needs {
    /** Quantidades a gastar, com a data da refeição. */
    val consume = mutableListOf<Pair<LocalDate, Quantity>>()

    /** Datas em que tem de haver ("check", q.b. e produtos por presença). */
    val present = mutableListOf<LocalDate>()
}

/** Um produto que falta: se é preciso um item automático, com que quantidade (NULL por presença), e a linha da resposta. */
private class Purchase(val product: ProductRecord, val buy: Boolean, val qty: Quantity?, val missing: Quantity?, val covered: Quantity?)

private class Refresh(
    private val tx: DSLContext,
    private val user: UserPrincipal,
    private val today: LocalDate,
    private val until: LocalDate,
    private val nowMillis: Long,
) {
    /** O que ainda sobra de cada lote por quantidade, depois das refeições já servidas. */
    private val left = mutableMapOf<UUID, Quantity>()

    fun run(listId: UUID): RefreshResultDto {
        val needs = planNeeds()
        val products = tx.selectFrom(PRODUCT)
            .where(
                PRODUCT.ID.`in`(needs.keys)
                    .or(PRODUCT.ARCHIVED_AT.isNull.and(PRODUCT.MIN_STOCK.isNotNull.or(PRODUCT.KEEP_IN_STOCK.isTrue))),
            )
            .orderBy(PRODUCT.NAME)
            .fetch()
        // As variedades de cada pai: quem pede o pai aceita a família (docs/lista-de-compras.md, O que falta).
        val varieties = tx.select(PRODUCT.PARENT_ID, PRODUCT.ID).from(PRODUCT).where(PRODUCT.PARENT_ID.`in`(products.map { it.id }))
            .fetch()
            .groupBy({ it.value1()!! }, { it.value2()!! })
        val lots = tx.selectFrom(STOCK_LOT)
            .where(STOCK_LOT.PRODUCT_ID.`in`(products.map { it.id } + varieties.values.flatten()), inStock)
            .orderBy(STOCK_LOT.DUE_DATE.asc().nullsLast(), STOCK_LOT.ID)
            .fetch()
        lots.forEach { lot -> lot.qty?.let { left[lot.id!!] = it.toQuantity() } }
        val items = tx.selectFrom(SHOPPING_LIST_ITEM)
            .where(SHOPPING_LIST_ITEM.PRODUCT_ID.isNotNull, SHOPPING_LIST_ITEM.APPLIED_BATCH_ID.isNull)
            .forUpdate()
            .fetch()
        // Cobrem a necessidade os itens do utilizador e os automáticos que já estão no carrinho.
        val covering = items.filter { it.source == ListItemSource.manual || it.inCart == true }.groupBy { it.productId!! }

        // Primeiro as variedades e os produtos simples, com os lotes deles; depois os pais, com o que
        // sobra da família. Assim, o arroz arbóreo do risotto não é gasto pelo "Arroz" de outra refeição.
        val purchases = mutableMapOf<UUID, Purchase?>()
        for (product in products.sortedBy { varieties.containsKey(it.id) }) {
            val id = product.id!!
            val family = varieties[id].orEmpty()
            val served = listOf(id) + family
            val need = needs[id] ?: Needs()
            val productLots = lots.filter { it.productId in served }
            purchases[id] = if (product.stockMode == StockMode.presence) {
                // Um item de qualquer produto da família cobre o pai.
                presence(product, need, productLots, served.flatMap { covering[it].orEmpty() })
            } else {
                // Um item de uma variedade cobre também o pai, com o que sobrar depois de a cobrir a ela.
                val spare = family.fold(Quantity.ZERO) { sum, variety ->
                    val covered = coverage(covering[variety].orEmpty())
                    sum + maxOf(Quantity.ZERO, covered - (purchases[variety]?.missing ?: Quantity.ZERO))
                }
                quantity(product, need, productLots, coverage(covering[id].orEmpty()) + spare)
            }
        }
        return write(listId, products.mapNotNull { purchases[it.id] }, items.filter { it.source == ListItemSource.auto })
    }

    /** As necessidades das refeições do plano, por produto. */
    private fun planNeeds(): Map<UUID, Needs> {
        // As refeições feitas já se cozinharam, e o stock já as descontou.
        val meals = tx.resolvePlan(today, until).filter { it.done == null }
        val recipeIds = meals.flatMap { it.entries }.mapNotNull { it.recipeId }.toSet()
        val baseServings = tx.select(RECIPE.ID, RECIPE.SERVINGS).from(RECIPE).where(RECIPE.ID.`in`(recipeIds))
            .fetchMap({ it.value1()!! }, { it.value2()!!.toQuantity() })
        val ingredients = tx.selectFrom(RECIPE_INGREDIENT).where(RECIPE_INGREDIENT.RECIPE_ID.`in`(recipeIds)).fetch().groupBy { it.recipeId }

        val needs = mutableMapOf<UUID, Needs>()
        fun of(productId: UUID) = needs.getOrPut(productId) { Needs() }
        for (meal in meals) {
            for (entry in meal.entries) {
                when (entry.kind) {
                    MealEntryKind.recipe -> for (ingredient in ingredients[entry.recipeId].orEmpty()) {
                        val qty = ingredient.qty?.toQuantity()
                        when {
                            ingredient.stockRule == IngredientStockRule.ignore -> {}
                            ingredient.stockRule == IngredientStockRule.consume && qty != null ->
                                of(ingredient.productId).consume += meal.date to qty.scale(entry.servings!!, baseServings.getValue(entry.recipeId!!))
                            // check e q.b.: só tem de haver
                            else -> of(ingredient.productId).present += meal.date
                        }
                    }
                    MealEntryKind.product -> of(entry.productId!!).consume += meal.date to entry.qty!!
                    MealEntryKind.note -> {}
                }
            }
        }
        return needs
    }

    /**
     * Um produto por quantidade. As refeições, por ordem de data, ficam com os lotes ainda válidos
     * nesse dia, primeiro os que expiram mais cedo; o que sobra, em lotes válidos no fim do horizonte,
     * conta para o stock mínimo. [covered] é o que a lista já cobre.
     */
    private fun quantity(product: ProductRecord, need: Needs, lots: List<StockLotRecord>, covered: Quantity): Purchase? {
        var unmet = Quantity.ZERO
        for ((date, qty) in need.consume.sortedBy { it.first.toEpochDay() }) {
            var wanted = qty
            for (lot in lots) {
                if (wanted == Quantity.ZERO) break
                if (!lot.isValidOn(date)) continue
                val take = minOf(wanted, left.getValue(lot.id!!))
                left[lot.id!!] = left.getValue(lot.id!!) - take
                wanted -= take
            }
            unmet += wanted
        }
        val minStock = product.minStock?.takeIf { product.archivedAt == null }?.toQuantity()
        val atTheEnd = lots.filter { it.isValidOn(until) }.fold(Quantity.ZERO) { sum, lot -> sum + left.getValue(lot.id!!) }
        var missing = unmet + (minStock?.let { maxOf(Quantity.ZERO, it - atTheEnd) } ?: Quantity.ZERO)
        // "Tem de haver" sem nenhum lote válido nessa data, e sem mais nada a comprar: uma embalagem.
        if (missing == Quantity.ZERO && need.present.any { date -> lots.none { it.isValidOn(date) } }) missing = tx.onePack(product, null)
        if (missing == Quantity.ZERO) return null

        val toBuy = if (missing > covered) roundUp(missing - covered, tx.preferredBarcode(product)?.packQty?.toQuantity()) else Quantity.ZERO
        return Purchase(product, buy = toBuy > Quantity.ZERO, qty = toBuy, missing = missing, covered = covered)
    }

    /** O que os [items] cobrem: a quantidade de cada um, ou uma embalagem se não a tiver. */
    private fun coverage(items: List<ShoppingListItemRecord>): Quantity = items.fold(Quantity.ZERO) { sum, item ->
        sum + (item.qty?.toQuantity() ?: tx.onePack(productOf(item.productId!!), barcode(item)))
    }

    private val records = mutableMapOf<UUID, ProductRecord>()

    private fun productOf(id: UUID): ProductRecord = records.getOrPut(id) { tx.fetchSingle(PRODUCT, PRODUCT.ID.eq(id)) }

    /** Um produto por presença: falta se não houver nenhum lote válido quando é preciso, e a lista ainda não o tiver. */
    private fun presence(product: ProductRecord, need: Needs, lots: List<StockLotRecord>, covering: List<ShoppingListItemRecord>): Purchase? {
        val dates = need.consume.map { it.first } + need.present
        val keep = product.keepInStock == true && product.archivedAt == null
        val missing = dates.any { date -> lots.none { it.isValidOn(date) } } || (keep && lots.none { it.isValidOn(until) })
        if (!missing) return null
        return Purchase(product, buy = covering.isEmpty(), qty = null, missing = null, covered = null)
    }

    /**
     * Cria, atualiza e apaga os itens automáticos, com as regras da sincronização e um HLC do servidor.
     * Um item automático no carrinho não se mexe.
     */
    private fun write(listId: UUID, purchases: List<Purchase>, autoItems: List<ShoppingListItemRecord>): RefreshResultDto {
        val applier = ChangeApplier(tx, user.userId, node = user.tokenId.toString(), nowMillis)
        val byProduct = autoItems.associateBy { it.productId!! }
        var created = 0
        var updated = 0
        val lines = purchases.map { purchase ->
            val product = purchase.product
            val existing = byProduct[product.id!!]
            val buy = purchase.buy
            val itemId = when {
                !buy -> existing?.takeIf { it.inCart == true }?.id
                existing == null -> UUID.randomUUID().also { id ->
                    val fields = buildJsonObject {
                        put("listId", listId.toString())
                        put("productId", product.id.toString())
                        put("qty", purchase.qty?.toString())
                        put("unitId", purchase.qty?.let { product.displayUnitId.toString() })
                    }
                    applier.apply(Change(Entity.ITEM, id, hlc = null, fields, auto = true))
                    created++
                }
                existing.inCart == true -> existing.id
                existing.qty?.toQuantity() != purchase.qty -> existing.id!!.also { id ->
                    val fields = buildJsonObject {
                        put("qty", purchase.qty?.toString())
                        put("unitId", purchase.qty?.let { product.displayUnitId.toString() })
                    }
                    applier.apply(Change(Entity.ITEM, id, hlc = null, fields, create = false, auto = true))
                    updated++
                }
                else -> existing.id
            }
            MissingLineDto(
                productId = product.id.toString(),
                missing = purchase.missing?.toString(),
                covered = purchase.covered?.toString(),
                toBuy = purchase.qty?.takeIf { product.stockMode == StockMode.quantity }?.toString(),
                itemId = itemId?.toString(),
            )
        }
        // Os automáticos que deixaram de ser precisos, e que não estão no carrinho, apagam-se.
        val stillNeeded = purchases.filter { it.buy }.map { it.product.id!! }.toSet()
        val stale = autoItems.filter { it.inCart != true && it.productId !in stillNeeded }
        stale.forEach { applier.apply(Change(Entity.ITEM, it.id!!, hlc = null, delete = true)) }
        return RefreshResultDto(until.toString(), created, updated, stale.size, lines)
    }

    private fun barcode(item: ShoppingListItemRecord) = item.barcodeId?.let { tx.fetchOne(PRODUCT_BARCODE, PRODUCT_BARCODE.ID.eq(it)) }
}

/** Um lote serve numa data se a validade for nesse dia ou depois, ou se não tiver validade. */
private fun StockLotRecord.isValidOn(date: LocalDate) = dueDate.let { it == null || !it.isBefore(date) }

/** Sobe para embalagens inteiras de [pack]; sem embalagem conhecida, fica igual. */
private fun roundUp(qty: Quantity, pack: Quantity?): Quantity {
    if (pack == null) return qty
    val packs = (qty.milli + pack.milli - 1) / pack.milli
    return Quantity(packs * pack.milli)
}
