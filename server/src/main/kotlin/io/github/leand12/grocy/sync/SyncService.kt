package io.github.leand12.grocy.sync

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.auth.UserPrincipal
import io.github.leand12.grocy.auth.toDto
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.toDto
import io.github.leand12.grocy.catalog.toQuantity
import io.github.leand12.grocy.db.tables.references.APPLIED_OP
import io.github.leand12.grocy.db.tables.references.APP_USER
import io.github.leand12.grocy.db.tables.references.CATEGORY
import io.github.leand12.grocy.db.tables.references.DUE_RULE
import io.github.leand12.grocy.db.tables.references.LOCATION
import io.github.leand12.grocy.db.tables.references.LOCATION_RULE
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_BARCODE
import io.github.leand12.grocy.db.tables.references.PRODUCT_UNIT
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.db.tables.references.STOCK_LOT
import io.github.leand12.grocy.db.tables.references.STORE
import io.github.leand12.grocy.db.tables.references.SYNC_STATE
import io.github.leand12.grocy.db.tables.references.SYNC_TOMBSTONE
import io.github.leand12.grocy.db.tables.references.UNIT
import io.github.leand12.grocy.io
import io.github.leand12.grocy.joinWriteQueue
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.settings.houseSettings
import io.github.leand12.grocy.shopping.Change
import io.github.leand12.grocy.shopping.ChangeApplier
import io.github.leand12.grocy.shopping.Entity
import io.github.leand12.grocy.shopping.toDto
import io.github.leand12.grocy.stock.toDto
import io.ktor.http.HttpStatusCode
import org.jooq.DSLContext
import org.jooq.exception.DataAccessException
import org.jooq.impl.DSL
import java.time.Clock
import java.util.UUID

/**
 * O protocolo dos telemóveis (docs/lista-de-compras.md): o push envia a outbox, e o pull traz o que
 * mudou desde o cursor, lido de um só snapshot para nunca mostrar meio estado.
 */
class SyncService(private val db: DSLContext, private val clock: Clock) {

    suspend fun changes(since: Long): SyncChangesDto = db.io { ctx ->
        ctx.transactionResult { cfg ->
            val tx = DSL.using(cfg)
            // Tem de ser a primeira instrução da transação. As versões ficam visíveis pela ordem em que
            // foram dadas, por isso tudo o que tem versão até head já está neste snapshot.
            tx.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ, READ ONLY")
            val state = tx.selectFrom(SYNC_STATE).fetchSingle()
            val head = state.version!!
            // Recomeça do zero com um cursor à frente do servidor (a base foi reposta de uma cópia) ou
            // anterior a tombstones que a limpeza já apagou (podia faltar um apagamento).
            val full = since <= 0 || since > head || since < state.purgedVersion!!
            val after = if (full) 0L else since
            SyncChangesDto(
                head = head,
                full = full,
                users = tx.selectFrom(APP_USER).where(APP_USER.VERSION.gt(after)).fetch { it.toDto() },
                units = tx.selectFrom(UNIT).where(UNIT.VERSION.gt(after)).fetch { it.toDto() },
                categories = tx.selectFrom(CATEGORY).where(CATEGORY.VERSION.gt(after)).fetch { it.toDto() },
                locations = tx.selectFrom(LOCATION).where(LOCATION.VERSION.gt(after)).fetch { NamedItemDto(it.id!!.toString(), it.name, it.sortOrder!!, it.storage!!.literal) },
                stores = tx.selectFrom(STORE).where(STORE.VERSION.gt(after)).fetch { NamedItemDto(it.id!!.toString(), it.name, it.sortOrder!!) },
                products = tx.selectFrom(PRODUCT).where(PRODUCT.VERSION.gt(after)).fetch { it.toDto() },
                productUnits = tx.selectFrom(PRODUCT_UNIT).where(PRODUCT_UNIT.VERSION.gt(after)).fetch {
                    SyncProductUnitDto(it.id!!.toString(), it.productId.toString(), it.unitId.toString(), it.unitQty.toQuantity().toString(), it.baseQty.toQuantity().toString())
                },
                barcodes = tx.selectFrom(PRODUCT_BARCODE).where(PRODUCT_BARCODE.VERSION.gt(after)).fetch { it.toDto() },
                dueRules = tx.selectFrom(DUE_RULE).where(DUE_RULE.VERSION.gt(after)).fetch { it.toDto() },
                locationRules = tx.selectFrom(LOCATION_RULE).where(LOCATION_RULE.VERSION.gt(after)).fetch { it.toDto() },
                lots = tx.selectFrom(STOCK_LOT).where(STOCK_LOT.VERSION.gt(after)).fetch { it.toDto() },
                shoppingLists = tx.selectFrom(SHOPPING_LIST).where(SHOPPING_LIST.VERSION.gt(after)).fetch { it.toDto() },
                shoppingListItems = tx.selectFrom(SHOPPING_LIST_ITEM).where(SHOPPING_LIST_ITEM.VERSION.gt(after)).fetch { it.toDto() },
                settings = tx.houseSettings(),
                deleted = if (full) {
                    emptyList()
                } else {
                    tx.selectFrom(SYNC_TOMBSTONE).where(SYNC_TOMBSTONE.VERSION.gt(after)).fetch { DeletedDto(it.entity, it.entityId.toString()) }
                },
            )
        }
    }

    /** Aplica as ops pela ordem da outbox, numa só transação, e devolve as recusadas. */
    suspend fun push(user: UserPrincipal, input: PushInput): PushResultDto {
        if (input.ops.size > MAX_OPS) {
            throw ApiException(HttpStatusCode.BadRequest, "too_many_ops", "No máximo $MAX_OPS operações por pedido")
        }
        return db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                tx.joinWriteQueue()
                val nowMillis = clock.millis()
                PushResultDto(input.ops.mapNotNull { op -> tx.push(op, user, nowMillis) })
            }
        }
    }

    /**
     * Uma op, num savepoint: se for recusada, desfaz-se só ela. Fica sempre em applied_op, para um
     * reenvio (a rede caiu antes da resposta) não a repetir nem a recusar outra vez.
     */
    private fun DSLContext.push(op: SyncOp, user: UserPrincipal, nowMillis: Long): RejectedOpDto? {
        val opId = runCatching { UUID.fromString(op.opId) }.getOrNull()
            ?: return RejectedOpDto(op.opId, "invalid_id", "opId não é um UUID")
        val fresh = insertInto(APPLIED_OP)
            .set(APPLIED_OP.OP_ID, opId)
            .set(APPLIED_OP.TOKEN_ID, user.tokenId)
            .onConflictDoNothing()
            .execute() == 1
        if (!fresh) return null
        return try {
            transaction { nested ->
                ChangeApplier(DSL.using(nested), user.userId, node = user.tokenId.toString(), nowMillis).apply(op.toChange())
            }
            null
        } catch (e: ApiException) {
            RejectedOpDto(op.opId, e.code, e.message)
        } catch (e: DataAccessException) {
            RejectedOpDto(op.opId, "invalid_value", "Recusada pela base de dados (${e.sqlState()})")
        }
    }

    private companion object {
        const val MAX_OPS = 500
    }
}

private fun SyncOp.toChange(): Change {
    val entity = Entity.entries.firstOrNull { it.table == entity }
        ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_entity", "'$entity' não se escreve offline")
    val hlc = runCatching { Hlc.parse(hlc) }.getOrNull()
        ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_hlc", "Carimbo inválido: '$hlc'")
    return Change(entity, parseUuid("id", id), hlc, fields, delete)
}
