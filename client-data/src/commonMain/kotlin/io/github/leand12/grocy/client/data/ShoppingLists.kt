package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.shopping.RefreshInput
import io.github.leand12.grocy.shopping.RefreshResultDto
import io.github.leand12.grocy.sync.SyncOp
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Último dia das compras para [weeks] semanas, contando o próprio dia de início. */
fun LocalDate.shoppingThrough(weeks: Int): LocalDate = plus(DatePeriod(days = weeks * 7 - 1))

/** O código lido e o preço de um item riscado (o grupo `price`); [pricePerQty] só vem com [price]. */
data class PriceFields(val barcodeId: String?, val price: String?, val pricePerQty: String?)

/**
 * As escritas nas listas e nos itens (docs/fluxos.md, percurso 1). No telemóvel vão para a outbox e
 * funcionam sem rede; na web vão direto à API, e um pull traz o resultado. Cada escrita leva grupos
 * de campos inteiros (docs/lista-de-compras.md, Grupos de campos).
 */
@OptIn(ExperimentalUuidApi::class)
class ShoppingLists(
    private val account: Account,
    private val store: HouseStore,
    private val sync: Sync,
    private val requestSync: () -> Unit = {},
) {
    /** Um item novo: um produto (sem quantidade, conta como uma embalagem) ou texto livre. */
    suspend fun addItem(
        listId: String,
        productId: String? = null,
        freeText: String? = null,
        qty: String? = null,
        unitId: String? = null,
        inCart: Boolean = false,
        price: PriceFields? = null,
    ) {
        require((productId == null) != (freeText == null)) { "Um item tem um produto ou texto livre" }
        write(ITEM_ENTITY, Uuid.random().toString(), create = true) {
            put("listId", listId)
            put("productId", productId)
            put("freeText", freeText)
            if (qty != null) {
                put("qty", qty)
                put("unitId", unitId)
            }
            if (inCart) put("inCart", true)
            if (price != null) price(price)
        }
    }

    suspend fun setInCart(itemId: String, inCart: Boolean) = write(ITEM_ENTITY, itemId) { put("inCart", inCart) }

    /**
     * Riscar lendo o código: risca, guarda a marca e o preço, e traz o item para [listId], porque o lote fica
     * com a loja da lista. Com [productId], o item de um pai passa para a variedade lida, na mesma alteração
     * (docs/lista-de-compras.md, Grupos de campos).
     */
    suspend fun tickScanned(itemId: String, listId: String, price: PriceFields, productId: String? = null) = write(ITEM_ENTITY, itemId) {
        put("listId", listId)
        put("inCart", true)
        price(price)
        if (productId != null) {
            put("productId", productId)
            put("freeText", null as String?)
        }
    }

    /** [qty] na unidade base do produto; [unitId] é a unidade em que foi escrita. Sem [qty], conta como uma embalagem. */
    suspend fun setQty(itemId: String, qty: String?, unitId: String?) = write(ITEM_ENTITY, itemId) {
        put("qty", qty)
        put("unitId", if (qty == null) null else unitId)
    }

    suspend fun setNote(itemId: String, note: String?) = write(ITEM_ENTITY, itemId) { put("note", note?.trim()?.ifEmpty { null }) }

    /** "Não há aqui": passa o item para outra lista. */
    suspend fun move(itemId: String, listId: String) = write(ITEM_ENTITY, itemId) { put("listId", listId) }

    /** Associa um item em texto livre a um produto. */
    suspend fun setProduct(itemId: String, productId: String) = write(ITEM_ENTITY, itemId) {
        put("productId", productId)
        put("freeText", null as String?)
    }

    suspend fun delete(itemId: String) = write(ITEM_ENTITY, itemId, delete = true) {}

    suspend fun createList(name: String) = write(LIST_ENTITY, Uuid.random().toString(), create = true) { put("name", name.trim()) }

    /**
     * "Atualizar com o que falta" até [until] (docs/lista-de-compras.md, O que falta). Precisa de rede. Antes,
     * envia a outbox: o servidor tem de ver o que a lista já cobre. Os itens novos vão para [listId].
     */
    suspend fun refresh(listId: String, until: LocalDate): RefreshResultDto {
        sync.sync()
        val result = account.api().refresh(RefreshInput(listId, until.toString()))
        sync.pull()
        return result
    }

    private fun JsonObjectBuilder.price(price: PriceFields) {
        put("barcodeId", price.barcodeId)
        put("price", price.price)
        put("pricePerQty", if (price.price == null) null else price.pricePerQty)
    }

    private suspend fun write(entity: String, id: String, delete: Boolean = false, create: Boolean = false, fields: JsonObjectBuilder.() -> Unit) {
        val body = buildJsonObject(fields)
        if (account.isWeb) {
            writeOnline(entity, id, body, delete, create)
            sync.pull()
        } else {
            val op = SyncOp(Uuid.random().toString(), entity, id, sync.stamp(), delete, body)
            store.record(PendingOp(op, account.userId ?: error("Ainda não se entrou")))
            requestSync()
        }
    }

    private suspend fun writeOnline(entity: String, id: String, body: JsonObject, delete: Boolean, create: Boolean) {
        val api = account.api()
        when {
            entity == LIST_ENTITY && delete -> api.deleteList(id)
            entity == LIST_ENTITY && create -> api.createList(body)
            entity == LIST_ENTITY -> api.patchList(id, body)
            delete -> api.deleteItem(id)
            create -> api.createItem(body)
            else -> api.patchItem(id, body)
        }
    }
}
