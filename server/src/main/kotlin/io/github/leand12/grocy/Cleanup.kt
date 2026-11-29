package io.github.leand12.grocy

import io.github.leand12.grocy.db.tables.references.APPLIED_OP
import io.github.leand12.grocy.db.tables.references.AUTH_TOKEN
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.db.tables.references.STOCK_BATCH
import io.github.leand12.grocy.db.tables.references.SYNC_STATE
import io.github.leand12.grocy.db.tables.references.SYNC_TOMBSTONE
import io.ktor.server.application.Application
import io.ktor.server.application.log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jooq.DSLContext
import org.jooq.impl.DSL
import java.time.Clock
import java.time.Duration
import java.time.OffsetDateTime
import kotlin.time.Duration.Companion.hours

/** Quantas linhas a limpeza apagou de cada tabela. */
data class CleanupReport(val appliedItems: Int, val tombstones: Int, val appliedOps: Int, val tokens: Int)

/**
 * Apaga o que já não serve (docs/lista-de-compras.md, Limpezas):
 * - os itens aplicados ao stock há mais de 7 dias;
 * - os tombstones com mais de 90 dias, guardando em sync_state.purged_version até onde foram apagados;
 * - as ops aplicadas há mais de 30 dias, que só servem para reconhecer um reenvio;
 * - os tokens revogados ou expirados.
 */
class CleanupService(private val db: DSLContext, private val clock: Clock) {

    suspend fun run(): CleanupReport = db.io { ctx ->
        ctx.transactionResult { cfg ->
            val tx = DSL.using(cfg)
            // Apagar itens bloqueia-os: entra primeiro na fila de escrita, como as outras escritas na lista.
            tx.joinWriteQueue()
            val now = OffsetDateTime.now(clock)

            val oldBatches = DSL.select(STOCK_BATCH.ID).from(STOCK_BATCH).where(STOCK_BATCH.CREATED_AT.lt(now.minus(APPLIED_ITEMS)))
            val appliedItems = tx.deleteFrom(SHOPPING_LIST_ITEM).where(SHOPPING_LIST_ITEM.APPLIED_BATCH_ID.`in`(oldBatches)).execute()

            // Na mesma transação que o apagamento: um pull vê os tombstones ou a versão nova, nunca meio estado.
            val purged = tx.deleteFrom(SYNC_TOMBSTONE)
                .where(SYNC_TOMBSTONE.DELETED_AT.lt(now.minus(TOMBSTONES)))
                .returningResult(SYNC_TOMBSTONE.VERSION)
                .fetch { it.value1()!! }
            purged.maxOrNull()?.let { version ->
                tx.update(SYNC_STATE).set(SYNC_STATE.PURGED_VERSION, DSL.greatest(SYNC_STATE.PURGED_VERSION, DSL.inline(version))).execute()
            }

            val appliedOps = tx.deleteFrom(APPLIED_OP).where(APPLIED_OP.APPLIED_AT.lt(now.minus(APPLIED_OPS))).execute()
            val tokens = tx.deleteFrom(AUTH_TOKEN)
                .where(AUTH_TOKEN.REVOKED_AT.isNotNull.or(AUTH_TOKEN.EXPIRES_AT.lt(now)))
                .execute()

            CleanupReport(appliedItems, purged.size, appliedOps, tokens)
        }
    }

    private companion object {
        val APPLIED_ITEMS: Duration = Duration.ofDays(7)
        val TOMBSTONES: Duration = Duration.ofDays(90)
        val APPLIED_OPS: Duration = Duration.ofDays(30)
    }
}

/**
 * Corre a limpeza ao arrancar e depois de 6 em 6 horas. Há um pod por casa; se durante um deploy
 * correr em dois, apagar duas vezes não faz mal. Uma limpeza que falhe fica no log e não pára as seguintes.
 */
fun Application.scheduleCleanup(cleanup: CleanupService) {
    launch {
        while (isActive) {
            try {
                log.info("Limpeza: {}", cleanup.run())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("A limpeza falhou", e)
            }
            delay(6.hours)
        }
    }
}
