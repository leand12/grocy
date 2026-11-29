package io.github.leand12.grocy.shopping

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.catalog.conversionsOf
import io.github.leand12.grocy.catalog.toBigDecimal
import io.github.leand12.grocy.catalog.unitConverter
import io.github.leand12.grocy.catalog.validName
import io.github.leand12.grocy.db.enums.ListItemSource
import io.github.leand12.grocy.db.tables.records.ShoppingListItemRecord
import io.github.leand12.grocy.db.tables.records.ShoppingListRecord
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_BARCODE
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.db.tables.references.STORE
import io.github.leand12.grocy.db.tables.references.SYNC_TOMBSTONE
import io.github.leand12.grocy.parseMoney
import io.github.leand12.grocy.parsePositiveQuantity
import io.github.leand12.grocy.parseUuid
import io.github.leand12.grocy.sync.Hlc
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import org.jooq.DSLContext
import org.jooq.JSONB
import org.jooq.UpdatableRecord
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

/** As tabelas que se escrevem offline; o nome é o da tabela, como nos tombstones. */
enum class Entity(val table: String) {
    LIST("shopping_list"),
    ITEM("shopping_list_item"),
}

/**
 * Uma alteração a uma lista ou a um item. Vem numa op do telemóvel, com o HLC dele, ou de um pedido
 * da web, sem HLC: nesse caso o servidor gera um maior do que todos os do registo.
 * [fields] traz só os campos que mudam; um campo a null é diferente de um campo em falta.
 */
internal class Change(
    val entity: Entity,
    val id: UUID,
    val hlc: Hlc?,
    val fields: JsonObject = JsonObject(emptyMap()),
    val delete: Boolean = false,
    /** Se o registo não existir, cria-o. Um PATCH da web não cria. */
    val create: Boolean = true,
    /** Um item automático, escrito pelo cálculo do que falta: é criado como `auto` e continua `auto`. */
    val auto: Boolean = false,
)

internal enum class Outcome {
    APPLIED,

    /** Não existe, ou foi apagado: remover ganha a editar. */
    GONE,

    /** O item já foi aplicado ao stock e só se pode apagar. */
    FROZEN,
}

/** Quem fez a alteração e quando: o HLC dela e o utilizador do token que a enviou. */
internal class Stamp(val hlc: Hlc, val userId: UUID)

/** Um grupo de campos que muda junto; escreve os valores no registo. */
private typealias Group<R> = R.(Stamp) -> Unit

/**
 * Aplica alterações com as regras de conflito de docs/lista-de-compras.md:
 * - cada grupo de campos tem um HLC no field_clock, e ganha a alteração com o HLC maior;
 * - remover ganha a editar: uma alteração a algo apagado é ignorada;
 * - um item aplicado ao stock fica congelado e só se pode apagar.
 * Corre na transação de quem chama, que já tem de estar na fila de escrita (joinWriteQueue).
 */
internal class ChangeApplier(private val tx: DSLContext, private val userId: UUID, private val node: String, private val nowMillis: Long) {

    fun apply(change: Change): Outcome = when (change.entity) {
        Entity.LIST -> applyList(change)
        Entity.ITEM -> applyItem(change)
    }

    private fun applyList(change: Change): Outcome {
        val existing = tx.selectFrom(SHOPPING_LIST).where(SHOPPING_LIST.ID.eq(change.id)).forUpdate().fetchOne()
        if (change.delete) return deleted(existing)
        val groups = listGroups(change.fields)
        val record = existing ?: newRecord(change, groups, required = setOf("name")) { tx.newRecord(SHOPPING_LIST).apply { id = change.id } }
            ?: return Outcome.GONE
        val clock = record.fieldClock.toHlcs()
        if (merge(record, clock, groups, change).isEmpty()) return Outcome.APPLIED

        record.storeId?.let { if (!tx.fetchExists(STORE, STORE.ID.eq(it))) throw invalidReference("A loja $it não existe") }
        record.fieldClock = clock.toJsonb()
        record.store()
        return Outcome.APPLIED
    }

    private fun applyItem(change: Change): Outcome {
        val existing = tx.selectFrom(SHOPPING_LIST_ITEM).where(SHOPPING_LIST_ITEM.ID.eq(change.id)).forUpdate().fetchOne()
        if (change.delete) return deleted(existing)
        val groups = itemGroups(change.fields)
        if (existing?.appliedBatchId != null) return Outcome.FROZEN
        val record = existing
            ?: newRecord(change, groups, required = setOf("list", "content")) {
                tx.newRecord(SHOPPING_LIST_ITEM).apply {
                    id = change.id
                    createdBy = userId
                }
            }
            ?: return Outcome.GONE
        val clock = record.fieldClock.toHlcs()
        val applied = merge(record, clock, groups, change)
        if (applied.isEmpty()) return Outcome.APPLIED

        // Editar um item automático torna-o do utilizador; riscar ou mover não.
        if (change.auto) record.source = ListItemSource.auto
        else if ("content" in applied || "qty" in applied) record.source = ListItemSource.manual
        if (!tx.fetchExists(SHOPPING_LIST, SHOPPING_LIST.ID.eq(record.listId))) throw invalidReference("A lista ${record.listId} não existe")
        tidy(record)
        record.fieldClock = clock.toJsonb()
        record.store()
        return Outcome.APPLIED
    }

    /**
     * Arruma o que deixou de fazer sentido depois de juntar grupos de alterações diferentes: um item
     * sem produto não tem quantidade nem código, e um código de outro produto ou uma unidade que já
     * não converte ficam a NULL.
     */
    private fun tidy(item: ShoppingListItemRecord) {
        val productId = item.productId
        if (productId == null) {
            item.qty = null
            item.unitId = null
            item.barcodeId = null
            return
        }
        val product = tx.fetchOne(PRODUCT, PRODUCT.ID.eq(productId)) ?: throw invalidReference("O produto $productId não existe")
        if (item.qty == null) item.unitId = null
        item.barcodeId?.let { barcode ->
            if (!tx.fetchExists(PRODUCT_BARCODE, PRODUCT_BARCODE.ID.eq(barcode), PRODUCT_BARCODE.PRODUCT_ID.eq(productId))) item.barcodeId = null
        }
        item.unitId?.let { unit ->
            if (!tx.unitConverter(product.dimension, tx.conversionsOf(productId)).isConvertible(unit.toString())) item.unitId = null
        }
    }

    private fun deleted(existing: UpdatableRecord<*>?): Outcome {
        existing?.delete() ?: return Outcome.GONE
        return Outcome.APPLIED
    }

    /** Um registo novo, ou null se já foi apagado (remover ganha) ou se a alteração não pode criar. */
    private fun <R> newRecord(change: Change, groups: Map<String, Group<R>>, required: Set<String>, create: () -> R): R? {
        if (!change.create || tx.fetchExists(SYNC_TOMBSTONE, SYNC_TOMBSTONE.ENTITY_ID.eq(change.id))) return null
        val missing = required - groups.keys
        if (missing.isNotEmpty()) {
            throw ApiException(HttpStatusCode.BadRequest, "incomplete", "Para criar faltam os grupos ${missing.joinToString()}")
        }
        return create()
    }

    /** Escreve os grupos cujo HLC é mais recente do que o guardado, e devolve os que escreveu. */
    private fun <R> merge(record: R, clock: MutableMap<String, Hlc>, groups: Map<String, Group<R>>, change: Change): Set<String> {
        // Da web vem sem HLC: o do servidor ganha a tudo o que o registo já tem.
        val stamp = Stamp(change.hlc ?: Hlc.next(clock.values.maxOrNull(), nowMillis, node), userId)
        val applied = mutableSetOf<String>()
        for ((name, write) in groups) {
            val current = clock[name]
            if (current != null && stamp.hlc <= current) continue
            record.write(stamp)
            clock[name] = stamp.hlc
            applied += name
        }
        return applied
    }
}

private fun JSONB?.toHlcs(): MutableMap<String, Hlc> = toClock().mapValuesTo(mutableMapOf()) { Hlc.parse(it.value) }

private fun Map<String, Hlc>.toJsonb(): JSONB = mapValues { it.value.toString() }.toJsonb()

// ─── Grupos de campos ───
// Os campos que os CHECKs ligam mudam juntos. Uma alteração traz sempre grupos inteiros: um campo
// do grupo que falte fica a NULL.

private val LIST_FIELDS = setOf("name", "storeId", "sortOrder")

private fun listGroups(fields: JsonObject): Map<String, Group<ShoppingListRecord>> {
    fields.requireOnly(LIST_FIELDS)
    return buildMap {
        if (fields.has("name")) {
            val name = validName(fields.text("name") ?: "")
            put("name") { this.name = name }
        }
        if (fields.has("storeId")) {
            val storeId = fields.uuid("storeId")
            put("store") { this.storeId = storeId }
        }
        if (fields.has("sortOrder")) {
            val sortOrder = fields.int("sortOrder") ?: 0
            put("sortOrder") { this.sortOrder = sortOrder }
        }
    }
}

private val ITEM_FIELDS = setOf("listId", "productId", "freeText", "qty", "unitId", "note", "inCart", "barcodeId", "price", "pricePerQty")

private fun itemGroups(fields: JsonObject): Map<String, Group<ShoppingListItemRecord>> {
    fields.requireOnly(ITEM_FIELDS)
    return buildMap {
        if (fields.has("listId")) {
            val listId = fields.uuid("listId") ?: throw invalidField("listId", "a lista é obrigatória")
            put("list") { this.listId = listId }
        }
        if (fields.has("productId", "freeText")) {
            val productId = fields.uuid("productId")
            val freeText = fields.text("freeText")?.trim()?.ifEmpty { null }
            if ((productId == null) == (freeText == null)) {
                throw ApiException(HttpStatusCode.BadRequest, "invalid_content", "Um item tem um produto ou texto livre, e só um dos dois")
            }
            if (freeText != null && freeText.length > 200) throw invalidField("freeText", "até 200 caracteres")
            put("content") {
                this.productId = productId
                this.freeText = freeText
            }
        }
        if (fields.has("qty", "unitId")) {
            val qty = fields.text("qty")?.let { parsePositiveQuantity("qty", it) }
            val unitId = fields.uuid("unitId")
            put("qty") {
                this.qty = qty?.toBigDecimal()
                this.unitId = unitId
            }
        }
        if (fields.has("note")) {
            val note = fields.text("note")?.trim()?.ifEmpty { null }
            put("note") { this.note = note }
        }
        if (fields.has("inCart")) {
            val inCart = fields.boolean("inCart") ?: throw invalidField("inCart", "true ou false")
            // A hora de riscar é a do carimbo: no telemóvel, quando se riscou, mesmo sem rede.
            put("cart") { stamp ->
                this.inCart = inCart
                cartedAt = if (inCart) OffsetDateTime.ofInstant(Instant.ofEpochMilli(stamp.hlc.millis), ZoneOffset.UTC) else null
                cartedBy = if (inCart) stamp.userId else null
            }
        }
        if (fields.has("barcodeId", "price", "pricePerQty")) {
            val barcodeId = fields.uuid("barcodeId")
            val price = fields.text("price")?.let { parseMoney("price", it) }
            val pricePerQty = fields.text("pricePerQty")?.let { parsePositiveQuantity("pricePerQty", it) }
            if (pricePerQty != null && price == null) {
                throw ApiException(HttpStatusCode.BadRequest, "invalid_price", "'pricePerQty' só vem com 'price'")
            }
            put("price") {
                this.barcodeId = barcodeId
                this.price = price?.toBigDecimal()
                this.pricePerQty = pricePerQty?.toBigDecimal()
            }
        }
    }
}

// ─── Campos do JSON ───

private fun JsonObject.requireOnly(known: Set<String>) {
    val unknown = keys - known
    if (unknown.isNotEmpty()) throw invalidField(unknown.first(), "campo desconhecido (aceita ${known.joinToString()})")
}

private fun JsonObject.has(vararg names: String) = names.any { it in this }

private fun JsonObject.primitive(name: String): JsonPrimitive? = when (val value = this[name]) {
    null, JsonNull -> null
    is JsonPrimitive -> value
    else -> throw invalidField(name, "tem de ser um valor simples")
}

private fun JsonObject.text(name: String): String? =
    primitive(name)?.let { if (it.isString) it.content else throw invalidField(name, "tem de ser texto") }

private fun JsonObject.uuid(name: String): UUID? = text(name)?.let { parseUuid(name, it) }

private fun JsonObject.boolean(name: String): Boolean? {
    val value = primitive(name) ?: return null
    return value.takeIf { !it.isString }?.booleanOrNull ?: throw invalidField(name, "true ou false")
}

private fun JsonObject.int(name: String): Int? {
    val value = primitive(name) ?: return null
    return value.takeIf { !it.isString }?.intOrNull ?: throw invalidField(name, "tem de ser um número inteiro")
}

private fun invalidField(name: String, detail: String) = ApiException(HttpStatusCode.BadRequest, "invalid_field", "Campo '$name': $detail")

private fun invalidReference(message: String) = ApiException(HttpStatusCode.BadRequest, "invalid_reference", message)
