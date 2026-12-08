package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.shopping.ShoppingListDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.sync.Hlc
import io.github.leand12.grocy.sync.SyncOp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

internal const val LIST_ENTITY = "shopping_list"
internal const val ITEM_ENTITY = "shopping_list_item"

/** Uma alteração feita no telemóvel e ainda por enviar, com quem a fez (para o "riscado por"). */
@Serializable
data class PendingOp(val op: SyncOp, val userId: String)

/**
 * Os grupos de campos (docs/lista-de-compras.md, Grupos de campos): os campos que os CHECKs ligam mudam
 * juntos, e cada grupo tem o seu HLC.
 */
internal val ITEM_GROUPS: Map<String, Set<String>> = mapOf(
    "list" to setOf("listId"),
    "content" to setOf("productId", "freeText"),
    "qty" to setOf("qty", "unitId"),
    "note" to setOf("note"),
    "cart" to setOf("inCart"),
    "price" to setOf("barcodeId", "price", "pricePerQty"),
)

internal val LIST_GROUPS: Map<String, Set<String>> = mapOf(
    "name" to setOf("name"),
    "store" to setOf("storeId"),
    "sortOrder" to setOf("sortOrder"),
)

/**
 * A casa como o telemóvel a mostra: a que veio do servidor, com as alterações por enviar por cima.
 * As regras são as do servidor (Changes.kt): ganha o HLC maior grupo a grupo, remover ganha a
 * editar, e um item aplicado ao stock fica congelado. O pull seguinte traz o resultado verdadeiro.
 */
internal fun House.withPending(pending: List<PendingOp>): House = pending.fold(this) { house, p ->
    when (p.op.entity) {
        LIST_ENTITY -> house.copy(shoppingLists = house.shoppingLists.withListOp(p.op))
        ITEM_ENTITY -> house.copy(shoppingListItems = house.shoppingListItems.withItemOp(p.op, p.userId))
        else -> house
    }
}

private fun Map<String, ShoppingListDto>.withListOp(op: SyncOp): Map<String, ShoppingListDto> {
    if (op.delete) return this - op.id
    val f = op.fields
    val base = this[op.id] ?: if (f.has("name")) ShoppingListDto(op.id, "", null, 0, 0, emptyMap()) else return this
    val clock = base.fieldClock.toMutableMap()
    var list = base
    for ((group, names) in LIST_GROUPS) {
        if (!clock.wins(group, names, f, op.hlc)) continue
        list = when (group) {
            "name" -> list.copy(name = f.text("name") ?: list.name)
            "store" -> list.copy(storeId = f.text("storeId"))
            else -> list.copy(sortOrder = (f["sortOrder"] as? JsonPrimitive)?.intOrNull ?: 0)
        }
    }
    return this + (op.id to list.copy(fieldClock = clock))
}

private fun Map<String, ShoppingListItemDto>.withItemOp(op: SyncOp, userId: String): Map<String, ShoppingListItemDto> {
    if (op.delete) return this - op.id
    val f = op.fields
    val existing = this[op.id]
    if (existing?.appliedBatchId != null) return this
    val base = existing
        ?: if (f.has("listId") && (f.has("productId") || f.has("freeText"))) newItem(op, userId) else return this
    val clock = base.fieldClock.toMutableMap()
    var item = base
    for ((group, names) in ITEM_GROUPS) {
        if (!clock.wins(group, names, f, op.hlc)) continue
        item = when (group) {
            "list" -> item.copy(listId = f.text("listId") ?: item.listId)
            "content" -> item.copy(productId = f.text("productId"), freeText = f.text("freeText"), source = "manual")
            "qty" -> item.copy(qty = f.text("qty"), unitId = f.text("unitId"), source = "manual")
            "note" -> item.copy(note = f.text("note"))
            "cart" -> {
                val inCart = (f["inCart"] as? JsonPrimitive)?.booleanOrNull ?: false
                item.copy(inCart = inCart, cartedAt = if (inCart) isoTime(op.hlc) else null, cartedBy = if (inCart) userId else null)
            }
            else -> item.copy(barcodeId = f.text("barcodeId"), price = f.text("price"), pricePerQty = f.text("pricePerQty"))
        }
    }
    // Como o servidor: um item sem produto não tem quantidade nem código.
    if (item.productId == null) item = item.copy(qty = null, unitId = null, barcodeId = null)
    return this + (op.id to item.copy(fieldClock = clock))
}

private fun newItem(op: SyncOp, userId: String) = ShoppingListItemDto(
    id = op.id, listId = "", productId = null, freeText = null, qty = null, unitId = null, note = null, source = "manual",
    inCart = false, cartedAt = null, cartedBy = null, barcodeId = null, price = null, pricePerQty = null, appliedBatchId = null,
    createdBy = userId, createdAt = isoTime(op.hlc), version = 0, fieldClock = emptyMap(),
)

/** Se a op traz o grupo e o carimbo dela é mais recente do que o guardado, regista-o e devolve true. */
private fun MutableMap<String, String>.wins(group: String, names: Set<String>, fields: JsonObject, hlc: String): Boolean {
    if (names.none { fields.has(it) }) return false
    // Os carimbos têm largura fixa: comparar o texto é comparar o carimbo.
    val current = this[group]
    if (current != null && hlc <= current) return false
    this[group] = hlc
    return true
}

private fun JsonObject.has(name: String) = containsKey(name)

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

@OptIn(ExperimentalTime::class)
private fun isoTime(hlc: String): String = Instant.fromEpochMilliseconds(Hlc.parse(hlc).millis).toString()
