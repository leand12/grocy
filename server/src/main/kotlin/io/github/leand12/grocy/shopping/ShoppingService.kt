package io.github.leand12.grocy.shopping

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.auth.UserPrincipal
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.io
import io.github.leand12.grocy.joinWriteQueue
import io.github.leand12.grocy.notFound
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonObject
import org.jooq.DSLContext
import org.jooq.impl.DSL
import java.time.Clock
import java.util.UUID

/**
 * Listas e itens para quem está sempre com rede (a web). Cada pedido passa a uma alteração com um
 * HLC do servidor e segue as mesmas regras de conflito do push dos telemóveis (ChangeApplier).
 */
class ShoppingService(private val db: DSLContext, private val clock: Clock) {

    suspend fun lists(): List<ShoppingListDto> = db.io {
        it.selectFrom(SHOPPING_LIST).orderBy(SHOPPING_LIST.SORT_ORDER, SHOPPING_LIST.NAME).fetch { r -> r.toDto() }
    }

    /** Sem os itens já aplicados ao stock, que ficam escondidos, a não ser com [includeApplied]. */
    suspend fun items(listId: UUID?, includeApplied: Boolean): List<ShoppingListItemDto> = db.io {
        it.selectFrom(SHOPPING_LIST_ITEM)
            .where(
                listId?.let { id -> SHOPPING_LIST_ITEM.LIST_ID.eq(id) } ?: DSL.noCondition(),
                if (includeApplied) DSL.noCondition() else SHOPPING_LIST_ITEM.APPLIED_BATCH_ID.isNull,
            )
            .orderBy(SHOPPING_LIST_ITEM.LIST_ID, SHOPPING_LIST_ITEM.CREATED_AT, SHOPPING_LIST_ITEM.ID)
            .fetch { r -> r.toDto() }
    }

    suspend fun createList(user: UserPrincipal, fields: JsonObject): ShoppingListDto {
        val id = UUID.randomUUID()
        write(user, Change(Entity.LIST, id, hlc = null, fields))
        return list(id)
    }

    suspend fun updateList(user: UserPrincipal, id: UUID, fields: JsonObject): ShoppingListDto {
        if (write(user, Change(Entity.LIST, id, hlc = null, fields, create = false)) == Outcome.GONE) throw listNotFound()
        return list(id)
    }

    /** Apaga também os itens da lista. */
    suspend fun deleteList(user: UserPrincipal, id: UUID) {
        if (write(user, Change(Entity.LIST, id, hlc = null, delete = true)) == Outcome.GONE) throw listNotFound()
    }

    suspend fun createItem(user: UserPrincipal, fields: JsonObject): ShoppingListItemDto {
        val id = UUID.randomUUID()
        write(user, Change(Entity.ITEM, id, hlc = null, fields))
        return item(id)
    }

    suspend fun updateItem(user: UserPrincipal, id: UUID, fields: JsonObject): ShoppingListItemDto {
        when (write(user, Change(Entity.ITEM, id, hlc = null, fields, create = false))) {
            Outcome.GONE -> throw itemNotFound()
            Outcome.FROZEN -> throw ApiException(HttpStatusCode.Conflict, "item_applied", "O item já foi aplicado ao stock; só se pode apagar")
            Outcome.APPLIED -> {}
        }
        return item(id)
    }

    suspend fun deleteItem(user: UserPrincipal, id: UUID) {
        if (write(user, Change(Entity.ITEM, id, hlc = null, delete = true)) == Outcome.GONE) throw itemNotFound()
    }

    private suspend fun write(user: UserPrincipal, change: Change): Outcome = db.io { ctx ->
        ctx.transactionResult { cfg ->
            val tx = DSL.using(cfg)
            tx.joinWriteQueue()
            ChangeApplier(tx, user.userId, node = user.tokenId.toString(), nowMillis = clock.millis()).apply(change)
        }
    }

    private suspend fun list(id: UUID) = db.io { it.fetchOne(SHOPPING_LIST, SHOPPING_LIST.ID.eq(id)) }?.toDto() ?: throw listNotFound()

    private suspend fun item(id: UUID) = db.io { it.fetchOne(SHOPPING_LIST_ITEM, SHOPPING_LIST_ITEM.ID.eq(id)) }?.toDto() ?: throw itemNotFound()

    private fun listNotFound() = notFound("list_not_found", "Lista não encontrada")

    private fun itemNotFound() = notFound("item_not_found", "Item não encontrado")
}
