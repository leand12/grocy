package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.auth.UserDto
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.CatalogTree
import io.github.leand12.grocy.catalog.CategoryDto
import io.github.leand12.grocy.catalog.CategoryNode
import io.github.leand12.grocy.catalog.DueRuleDto
import io.github.leand12.grocy.catalog.LocationRuleDto
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.ProductNode
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.settings.DEFAULT_DUE_SOON_DAYS
import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.shopping.ShoppingListDto
import io.github.leand12.grocy.shopping.ShoppingListItemDto
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.sync.SyncChangesDto
import io.github.leand12.grocy.sync.SyncProductUnitDto
import kotlinx.serialization.KSerializer

/**
 * As tabelas sincronizadas de uma casa, tal como vieram dos pulls, indexadas pelo id. [cursor] é o
 * `head` do último pull; 0 quer dizer que a casa ainda não foi descarregada. [settings] vêm inteiras
 * em cada pull.
 */
data class House(
    val cursor: Long = 0,
    val users: Map<String, UserDto> = emptyMap(),
    val units: Map<String, UnitDto> = emptyMap(),
    val categories: Map<String, CategoryDto> = emptyMap(),
    val locations: Map<String, NamedItemDto> = emptyMap(),
    val stores: Map<String, NamedItemDto> = emptyMap(),
    val products: Map<String, ProductDto> = emptyMap(),
    val productUnits: Map<String, SyncProductUnitDto> = emptyMap(),
    val barcodes: Map<String, BarcodeDto> = emptyMap(),
    val dueRules: Map<String, DueRuleDto> = emptyMap(),
    val locationRules: Map<String, LocationRuleDto> = emptyMap(),
    val lots: Map<String, LotDto> = emptyMap(),
    val shoppingLists: Map<String, ShoppingListDto> = emptyMap(),
    val shoppingListItems: Map<String, ShoppingListItemDto> = emptyMap(),
    val settings: SettingsDto = SettingsDto(DEFAULT_DUE_SOON_DAYS),
) {
    /** Uma casa acabada de criar: sem produtos, sem localizações e sem listas (docs/fluxos.md, Primeira utilização). */
    val isEmpty: Boolean get() = products.isEmpty() && locations.isEmpty() && shoppingLists.isEmpty()

    /**
     * O catálogo visto pelas famílias e pela herança, com as mesmas regras do servidor: a validade e o
     * sítio por omissão, o tipo de validade e a família de um produto. Monta-se uma vez por casa.
     */
    val tree: CatalogTree by lazy {
        CatalogTree(
            products.values.map { ProductNode(it.id, it.parentId, it.categoryId, it.dueKind, it.profileKey, it.basicKey) },
            categories.values.map { CategoryNode(it.id, it.parentId, it.dueKind, it.profileKey) },
            dueRules.values,
            locationRules.values,
        )
    }
}

/**
 * Uma tabela sincronizada: o nome que o servidor usa nos apagamentos (`DeletedDto.entity`), o
 * formato da linha, e onde ela está na [House] e no pull.
 */
internal class SyncedTable<T>(
    val entity: String,
    val serializer: KSerializer<T>,
    val id: (T) -> String,
    val rows: (House) -> Map<String, T>,
    val withRows: (House, Map<String, T>) -> House,
    val pulled: (SyncChangesDto) -> List<T>,
) {
    fun decode(house: House, stored: List<StoredRow>): House =
        withRows(house, rows(house) + stored.associate { it.id to ApiJson.decodeFromString(serializer, it.json) })

    /** Junta à casa as linhas deste pull e acrescenta-as a [out], para serem guardadas. */
    fun merge(house: House, changes: SyncChangesDto, out: MutableList<StoredRow>): House {
        val pulledRows = pulled(changes)
        if (pulledRows.isEmpty()) return house
        pulledRows.mapTo(out) { StoredRow(entity, id(it), ApiJson.encodeToString(serializer, it)) }
        return withRows(house, rows(house) + pulledRows.associateBy(id))
    }

    fun remove(house: House, id: String): House = withRows(house, rows(house) - id)
}

internal val syncedTables: List<SyncedTable<*>> = listOf(
    SyncedTable("app_user", UserDto.serializer(), { it.id }, { it.users }, { h, r -> h.copy(users = r) }, { it.users }),
    SyncedTable("unit", UnitDto.serializer(), { it.id }, { it.units }, { h, r -> h.copy(units = r) }, { it.units }),
    SyncedTable("category", CategoryDto.serializer(), { it.id }, { it.categories }, { h, r -> h.copy(categories = r) }, { it.categories }),
    SyncedTable("location", NamedItemDto.serializer(), { it.id }, { it.locations }, { h, r -> h.copy(locations = r) }, { it.locations }),
    SyncedTable("store", NamedItemDto.serializer(), { it.id }, { it.stores }, { h, r -> h.copy(stores = r) }, { it.stores }),
    SyncedTable("product", ProductDto.serializer(), { it.id }, { it.products }, { h, r -> h.copy(products = r) }, { it.products }),
    SyncedTable(
        "product_unit", SyncProductUnitDto.serializer(), { it.id }, { it.productUnits }, { h, r -> h.copy(productUnits = r) }, { it.productUnits },
    ),
    SyncedTable("product_barcode", BarcodeDto.serializer(), { it.id }, { it.barcodes }, { h, r -> h.copy(barcodes = r) }, { it.barcodes }),
    SyncedTable("due_rule", DueRuleDto.serializer(), { it.id }, { it.dueRules }, { h, r -> h.copy(dueRules = r) }, { it.dueRules }),
    SyncedTable(
        "location_rule", LocationRuleDto.serializer(), { it.id }, { it.locationRules }, { h, r -> h.copy(locationRules = r) }, { it.locationRules },
    ),
    SyncedTable("stock_lot", LotDto.serializer(), { it.id }, { it.lots }, { h, r -> h.copy(lots = r) }, { it.lots }),
    SyncedTable(
        "shopping_list", ShoppingListDto.serializer(), { it.id }, { it.shoppingLists }, { h, r -> h.copy(shoppingLists = r) }, { it.shoppingLists },
    ),
    SyncedTable(
        "shopping_list_item", ShoppingListItemDto.serializer(), { it.id }, { it.shoppingListItems },
        { h, r -> h.copy(shoppingListItems = r) }, { it.shoppingListItems },
    ),
)
