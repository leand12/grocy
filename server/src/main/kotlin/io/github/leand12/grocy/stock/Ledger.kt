package io.github.leand12.grocy.stock

import io.github.leand12.grocy.catalog.toBigDecimal
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.enums.MovementKind
import io.github.leand12.grocy.db.enums.StorageKind
import io.github.leand12.grocy.db.tables.records.StockLotRecord
import io.github.leand12.grocy.db.tables.references.STOCK_BATCH
import io.github.leand12.grocy.db.tables.references.STOCK_LOT
import io.github.leand12.grocy.db.tables.references.STOCK_MOVEMENT
import io.github.leand12.grocy.units.Quantity
import org.jooq.DSLContext
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

/**
 * Um batch dentro de uma transação. Cada variação num lote fica registada como um movimento, com a
 * quantidade antes e depois, pela ordem em que acontece: o uuidv7 dos movimentos cresce dentro da
 * transação, e desfazer percorre-os ao contrário.
 */
internal class Ledger private constructor(val tx: DSLContext, val batchId: UUID, val clock: Clock) {
    val today: LocalDate = LocalDate.now(clock)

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
            // Copiar também o rótulo, a origem e os relógios, sem os metadados da linha.
            from(lot, *lotAttributes)
            this.qty = qty?.toBigDecimal()
            sourceLotId = lot.id
            adjust()
        }
        change(lot, qty?.let { lot.qty!!.toQuantity() - it } ?: Quantity.ZERO, kind)
        return create(part, kind)
    }

    val plan = StoragePlan(tx)

    fun open(
        lot: StockLotRecord,
        qty: Quantity?,
        cut: Boolean = lot.barcodeId == null,
        known: Boolean = true,
        hours: Int? = null,
    ) = split(lot, qty, MovementKind.open) {
        if (hours != null) afterOpenHours = hours
        markOpened(this, known, cut)
    }

    /** O acerto diz que já estava aberto, sem indicar quando. */
    fun createOpened(lot: StockLotRecord, kind: MovementKind): StockLotRecord =
        create(lot.apply { markOpened(this, known = false, cut = false) }, kind)

    fun transfer(lot: StockLotRecord, qty: Quantity?, to: StorageKind, confirmed: Boolean): StockLotRecord =
        split(lot, qty, MovementKind.transfer) { moved(this, lot, to, confirmed) }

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
        private val lotAttributes = STOCK_LOT.fields().filterNot {
            it in setOf(STOCK_LOT.ID, STOCK_LOT.CREATED_AT, STOCK_LOT.UPDATED_AT, STOCK_LOT.VERSION)
        }.toTypedArray()

        /** Abre um batch; [recipeId] é a receita que se cozinhou, quando é isso. */
        /** [meal] é a refeição do plano para que se cozinhou: a data e a refeição do dia. */
        fun start(tx: DSLContext, userId: UUID, clock: Clock, recipeId: UUID? = null, meal: Pair<LocalDate, UUID>? = null): Ledger {
            val id = tx.insertInto(STOCK_BATCH)
                .set(STOCK_BATCH.USER_ID, userId)
                .set(STOCK_BATCH.RECIPE_ID, recipeId)
                .set(STOCK_BATCH.MEAL_DATE, meal?.first)
                .set(STOCK_BATCH.MEAL_SLOT_ID, meal?.second)
                .returningResult(STOCK_BATCH.ID)
                .fetchSingle()
                .value1()!!
            return Ledger(tx, id, Clock.fixed(clock.instant(), clock.zone))
        }
    }
}
