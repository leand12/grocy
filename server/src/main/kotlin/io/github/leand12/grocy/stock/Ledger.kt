package io.github.leand12.grocy.stock

import io.github.leand12.grocy.catalog.CatalogTree
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.catalogTree
import io.github.leand12.grocy.catalog.toBigDecimal
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.enums.MovementKind
import io.github.leand12.grocy.db.tables.records.StockLotRecord
import io.github.leand12.grocy.db.tables.references.STOCK_BATCH
import io.github.leand12.grocy.db.tables.references.STOCK_LOT
import io.github.leand12.grocy.db.tables.references.STOCK_MOVEMENT
import io.github.leand12.grocy.units.Quantity
import org.jooq.DSLContext
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * Um batch dentro de uma transação. Cada variação num lote fica registada como um movimento, com a
 * quantidade antes e depois, pela ordem em que acontece: o uuidv7 dos movimentos cresce dentro da
 * transação, e desfazer percorre-os ao contrário.
 */
internal class Ledger private constructor(val tx: DSLContext, val batchId: UUID, val today: LocalDate) {

    /** Cria um lote. O movimento vai de 0 até à quantidade dele (NULL = "há"). */
    fun create(lot: StockLotRecord, kind: MovementKind): StockLotRecord {
        val created = tx.insertInto(STOCK_LOT).set(lot).returning().fetchSingle()
        record(created.id!!, kind, BigDecimal.ZERO, created.qty)
        return created
    }

    /** Muda a quantidade de um lote; NULL = "há". Os outros atributos nunca mudam numa operação. */
    fun change(lot: StockLotRecord, qty: Quantity?, kind: MovementKind) {
        val before = lot.qty
        lot.qty = qty?.toBigDecimal()
        tx.update(STOCK_LOT).set(STOCK_LOT.QTY, lot.qty).where(STOCK_LOT.ID.eq(lot.id)).execute()
        record(lot.id!!, kind, before, lot.qty)
    }

    /**
     * Passa [qty] de [lot] para um lote novo, com os mesmos atributos menos os que [adjust] mudar.
     * Com [qty] NULL passa o lote inteiro, que é o que acontece aos lotes por presença.
     */
    fun split(lot: StockLotRecord, qty: Quantity?, kind: MovementKind, adjust: StockLotRecord.() -> Unit): StockLotRecord {
        // apply: configura o objeto e devolve-o; dentro do bloco, `this` é o lote novo.
        val part = tx.newRecord(STOCK_LOT).apply {
            productId = lot.productId
            stockMode = lot.stockMode
            locationId = lot.locationId
            this.qty = qty?.toBigDecimal()
            dueDate = lot.dueDate
            openedOn = lot.openedOn
            frozenOn = lot.frozenOn
            purchasedOn = lot.purchasedOn
            storeId = lot.storeId
            barcodeId = lot.barcodeId
            price = lot.price
            pricePerQty = lot.pricePerQty
            sourceLotId = lot.id
            note = lot.note
            adjust()
        }
        change(lot, qty?.let { lot.qty!!.toQuantity() - it } ?: Quantity.ZERO, kind)
        return create(part, kind)
    }

    /** O catálogo, para as regras dos lotes; só se lê se o batch precisar dele. */
    val tree: CatalogTree by lazy { tx.catalogTree() }

    /**
     * Abre [qty] de [lot] (NULL = o lote inteiro), com as regras `open` efetivas do produto do lote: a
     * validade passa a min(validade, hoje + dias), e o lote aberto vai para a localização da regra. Sem
     * regra, ou com ela a NULL, fica onde estava: a lata de atum aberta vai para o frigorífico. Num lote
     * congelado, só marca a abertura, porque o saco aberto continua no congelador.
     */
    fun open(lot: StockLotRecord, qty: Quantity?): StockLotRecord {
        if (lot.frozenOn != null) return split(lot, qty, MovementKind.open) { openedOn = today }
        val (days, location) = rules(lot, LotEvent.OPEN)
        return split(lot, qty, MovementKind.open) {
            openedOn = today
            if (days != null) dueDate = shortened(dueDate, days)
            if (location != null) locationId = location
        }
    }

    /**
     * Congela [qty] de [lot] (NULL = o lote inteiro), com as regras `freeze` efetivas: a validade passa a
     * hoje + dias, mesmo que seja depois da que tinha, porque congelar alarga a validade, e o lote vai para a
     * localização da regra. Sem regra, ou com ela a "sem validade" ou a NULL, a validade e o sítio ficam.
     */
    fun freeze(lot: StockLotRecord, qty: Quantity?): StockLotRecord {
        val (days, location) = rules(lot, LotEvent.FREEZE)
        return split(lot, qty, MovementKind.freeze) {
            frozenOn = today
            if (days != null) dueDate = today.plusDays(days.toLong())
            if (location != null) locationId = location
        }
    }

    /** Descongela [qty] de [lot] (NULL = o lote inteiro), com as regras `thaw` efetivas, como ao abrir. */
    fun thaw(lot: StockLotRecord, qty: Quantity?): StockLotRecord {
        val (days, location) = rules(lot, LotEvent.THAW)
        return split(lot, qty, MovementKind.thaw) {
            frozenOn = null
            if (days != null) dueDate = shortened(dueDate, days)
            if (location != null) locationId = location
        }
    }

    /** Os dias de validade e a localização das regras efetivas de [event] para o produto do lote. */
    private fun rules(lot: StockLotRecord, event: String): Pair<Int?, UUID?> {
        val product = lot.productId.toString()
        return tree.dueDays(product, event).value to tree.location(product, event).value?.let(UUID::fromString)
    }

    /** min(validade, hoje + [days]): abrir e descongelar nunca alargam a validade. */
    private fun shortened(dueDate: LocalDate?, days: Int): LocalDate {
        val limit = today.plusDays(days.toLong())
        return if (dueDate?.isBefore(limit) == true) dueDate else limit
    }

    private fun record(lotId: UUID, kind: MovementKind, before: BigDecimal?, after: BigDecimal?) {
        tx.insertInto(STOCK_MOVEMENT)
            .set(STOCK_MOVEMENT.BATCH_ID, batchId)
            .set(STOCK_MOVEMENT.LOT_ID, lotId)
            .set(STOCK_MOVEMENT.KIND, kind)
            .set(STOCK_MOVEMENT.QTY_BEFORE, before)
            .set(STOCK_MOVEMENT.QTY_AFTER, after)
            .execute()
    }

    companion object {
        /** Abre um batch; [recipeId] é a receita que se cozinhou, quando é isso. */
        /** [meal] é a refeição do plano para que se cozinhou: a data e a refeição do dia. */
        fun start(tx: DSLContext, userId: UUID, today: LocalDate, recipeId: UUID? = null, meal: Pair<LocalDate, UUID>? = null): Ledger {
            val id = tx.insertInto(STOCK_BATCH)
                .set(STOCK_BATCH.USER_ID, userId)
                .set(STOCK_BATCH.RECIPE_ID, recipeId)
                .set(STOCK_BATCH.MEAL_DATE, meal?.first)
                .set(STOCK_BATCH.MEAL_SLOT_ID, meal?.second)
                .returningResult(STOCK_BATCH.ID)
                .fetchSingle()
                .value1()!!
            return Ledger(tx, id, today)
        }
    }
}
