package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.sync.Hlc
import io.github.leand12.grocy.sync.SyncChangesDto
import io.github.leand12.grocy.sync.SyncOp
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalChangesTest {

    private fun hlc(millis: Long, node: String = "phone") = Hlc(millis, 0, node).toString()

    private fun op(id: String, hlc: String, delete: Boolean = false, fields: JsonObject = JsonObject(emptyMap())) =
        PendingOp(SyncOp("op-$id-$hlc", ITEM_ENTITY, id, hlc, delete, fields), userId = "me")

    private fun item(id: String, clock: Map<String, String> = emptyMap(), applied: String? = null) = ShoppingListItemDto(
        id = id, listId = "sup", productId = "leite", freeText = null, qty = "1000", unitId = null, note = null, source = "auto",
        inCart = false, cartedAt = null, cartedBy = null, barcodeId = null, price = null, pricePerQty = null, appliedBatchId = applied,
        createdBy = "ana", createdAt = "2026-11-30T10:00:00Z", version = 7, fieldClock = clock,
    )

    private fun house(vararg items: ShoppingListItemDto) = House(cursor = 9, shoppingListItems = items.associateBy { it.id })

    @Test
    fun `um item criado no telemóvel aparece com quem o riscou`() {
        val fields = buildJsonObject {
            put("listId", "sup")
            put("freeText", "Guardanapos")
            put("productId", null as String?)
            put("inCart", true)
        }
        val shown = House().withPending(listOf(op("novo", hlc(1_000), fields = fields))).shoppingListItems.getValue("novo")

        assertEquals("Guardanapos", shown.freeText)
        assertTrue(shown.inCart)
        assertEquals("me", shown.cartedBy)
        assertEquals("1970-01-01T00:00:01Z", shown.cartedAt)
        assertEquals(setOf("list", "content", "cart"), shown.fieldClock.keys)
    }

    @Test
    fun `uma op sem lista e conteúdo não cria nada`() {
        val shown = House().withPending(listOf(op("x", hlc(1_000), fields = buildJsonObject { put("inCart", true) })))
        assertTrue(shown.shoppingListItems.isEmpty())
    }

    @Test
    fun `ganha o carimbo maior, grupo a grupo`() {
        val stored = item("i", clock = mapOf("cart" to hlc(5_000, "ana"), "qty" to hlc(1_000, "ana")))
        val fields = buildJsonObject {
            put("inCart", true)
            put("qty", "2000")
            put("unitId", null as String?)
        }
        val shown = house(stored).withPending(listOf(op("i", hlc(3_000), fields = fields))).shoppingListItems.getValue("i")

        assertFalse(shown.inCart)
        assertEquals("2000", shown.qty)
        // Mudar a quantidade de um item automático passa-o a manual, como no servidor.
        assertEquals("manual", shown.source)
        assertEquals(hlc(3_000), shown.fieldClock["qty"])
        assertEquals(hlc(5_000, "ana"), shown.fieldClock["cart"])
    }

    @Test
    fun `apagar ganha, e um item aplicado ao stock não muda`() {
        val deleted = house(item("i")).withPending(listOf(op("i", hlc(1), delete = true)))
        assertTrue(deleted.shoppingListItems.isEmpty())

        val frozen = house(item("i", applied = "batch")).withPending(listOf(op("i", hlc(9_000), fields = buildJsonObject { put("note", "não") })))
        assertNull(frozen.shoppingListItems.getValue("i").note)
    }

    @Test
    fun `texto livre não tem quantidade nem código`() {
        val fields = buildJsonObject {
            put("productId", null as String?)
            put("freeText", "Pão da avó")
        }
        val shown = house(item("i")).withPending(listOf(op("i", hlc(1_000), fields = fields))).shoppingListItems.getValue("i")
        assertNull(shown.qty)
        assertEquals("Pão da avó", shown.freeText)
    }

    @Test
    fun `a outbox fica por cima de cada pull até ser enviada`() = runTest {
        val rows = MemoryRowStore()
        val store = HouseStore(rows)
        store.applyPull(changes(1, item("i")))
        store.record(op("i", hlc(1_000), fields = buildJsonObject { put("inCart", true) }))
        assertEquals(1, store.pendingCount.value)

        // Um pull com o item mudado por outra pessoa noutro grupo: a alteração por enviar continua lá.
        val pulled = store.applyPull(changes(2, item("i").copy(note = "da marca branca")))
        assertTrue(pulled.shoppingListItems.getValue("i").inCart)
        assertEquals("da marca branca", pulled.shoppingListItems.getValue("i").note)

        // Noutro arranque, a outbox também volta.
        assertTrue(HouseStore(rows).load().shoppingListItems.getValue("i").inCart)

        val sent = store.sent(store.pending().map { it.op.opId })
        assertFalse(sent.shoppingListItems.getValue("i").inCart)
        assertEquals(0, store.pendingCount.value)
    }

    private fun changes(head: Long, vararg items: ShoppingListItemDto) = SyncChangesDto(
        head, false, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
        emptyList(), items.toList(), SettingsDto(5), emptyList(),
    )
}
