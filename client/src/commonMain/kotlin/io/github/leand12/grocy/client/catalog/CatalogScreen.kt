package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.UnitInput
import io.github.leand12.grocy.client.data.NamedKind
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.back
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.catalog
import io.github.leand12.grocy.client.resources.catalog_archived
import io.github.leand12.grocy.client.resources.catalog_archived_tag
import io.github.leand12.grocy.client.resources.catalog_categories
import io.github.leand12.grocy.client.resources.catalog_meal_slots
import io.github.leand12.grocy.client.resources.catalog_meal_slots_failed
import io.github.leand12.grocy.client.resources.catalog_meal_slots_need_network
import io.github.leand12.grocy.client.resources.catalog_meal_slots_order
import io.github.leand12.grocy.client.resources.catalog_no_meal_slots
import io.github.leand12.grocy.client.resources.catalog_no_recipe_categories
import io.github.leand12.grocy.client.resources.catalog_no_stores
import io.github.leand12.grocy.client.resources.catalog_nothing
import io.github.leand12.grocy.client.resources.catalog_offline
import io.github.leand12.grocy.client.resources.catalog_presence
import io.github.leand12.grocy.client.resources.catalog_products
import io.github.leand12.grocy.client.resources.catalog_recipe_categories
import io.github.leand12.grocy.client.resources.catalog_recipe_categories_failed
import io.github.leand12.grocy.client.resources.catalog_recipe_categories_need_network
import io.github.leand12.grocy.client.resources.catalog_recipe_categories_order
import io.github.leand12.grocy.client.resources.catalog_reorder
import io.github.leand12.grocy.client.resources.catalog_search
import io.github.leand12.grocy.client.resources.catalog_stores
import io.github.leand12.grocy.client.resources.catalog_stores_order
import io.github.leand12.grocy.client.resources.catalog_system_unit
import io.github.leand12.grocy.client.resources.catalog_unit_factor
import io.github.leand12.grocy.client.resources.catalog_unit_title
import io.github.leand12.grocy.client.resources.catalog_units
import io.github.leand12.grocy.client.resources.catalog_units_count
import io.github.leand12.grocy.client.resources.catalog_units_packs
import io.github.leand12.grocy.client.resources.delete
import io.github.leand12.grocy.client.resources.dimension_count
import io.github.leand12.grocy.client.resources.dimension_mass
import io.github.leand12.grocy.client.resources.dimension_volume
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_arrow_back
import io.github.leand12.grocy.client.resources.ic_arrow_downward
import io.github.leand12.grocy.client.resources.ic_arrow_upward
import io.github.leand12.grocy.client.resources.ic_close
import io.github.leand12.grocy.client.resources.ic_cloud_off
import io.github.leand12.grocy.client.resources.ic_event
import io.github.leand12.grocy.client.resources.ic_info
import io.github.leand12.grocy.client.resources.ic_inventory_2
import io.github.leand12.grocy.client.resources.ic_menu_book
import io.github.leand12.grocy.client.resources.ic_search
import io.github.leand12.grocy.client.resources.ic_storefront
import io.github.leand12.grocy.client.resources.ic_swap_vert
import io.github.leand12.grocy.client.resources.list_no_category
import io.github.leand12.grocy.client.resources.named_delete_note
import io.github.leand12.grocy.client.resources.named_down
import io.github.leand12.grocy.client.resources.named_edit
import io.github.leand12.grocy.client.resources.named_name
import io.github.leand12.grocy.client.resources.named_new_category
import io.github.leand12.grocy.client.resources.named_new_meal_slot
import io.github.leand12.grocy.client.resources.named_new_recipe_category
import io.github.leand12.grocy.client.resources.named_new_store
import io.github.leand12.grocy.client.resources.named_up
import io.github.leand12.grocy.client.resources.product_keep
import io.github.leand12.grocy.client.resources.product_minimum
import io.github.leand12.grocy.client.resources.product_new
import io.github.leand12.grocy.client.resources.retry
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.resources.unit_abbreviation
import io.github.leand12.grocy.client.resources.unit_delete
import io.github.leand12.grocy.client.resources.unit_edit
import io.github.leand12.grocy.client.resources.unit_factor
import io.github.leand12.grocy.client.resources.unit_kind
import io.github.leand12.grocy.client.resources.unit_kind_pack
import io.github.leand12.grocy.client.resources.unit_kind_pack_text
import io.github.leand12.grocy.client.resources.unit_name
import io.github.leand12.grocy.client.resources.unit_new
import io.github.leand12.grocy.client.resources.unit_plural
import io.github.leand12.grocy.client.stock.SheetColumn
import io.github.leand12.grocy.client.ui.BusyButton
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.ChipChoices
import io.github.leand12.grocy.client.ui.DiscardDialog
import io.github.leand12.grocy.client.ui.ExpandSlot
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.IconThumb
import io.github.leand12.grocy.client.ui.InfoNote
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.NEST
import io.github.leand12.grocy.client.ui.ProductThumb
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.SaveButton
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.ToggleChip
import io.github.leand12.grocy.client.ui.TreeNode
import io.github.leand12.grocy.client.ui.displayUnitLabel
import io.github.leand12.grocy.client.ui.familyTree
import io.github.leand12.grocy.client.ui.rememberCloseWhenDone
import io.github.leand12.grocy.client.ui.rememberTreeAnchor
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.treeThumb
import io.github.leand12.grocy.client.ui.unitLabel
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private val SECTIONS = listOf(
    CatalogSection.Products to Res.string.catalog_products,
    CatalogSection.Units to Res.string.catalog_units,
    CatalogSection.Categories to Res.string.catalog_categories,
    CatalogSection.Stores to Res.string.catalog_stores,
    CatalogSection.MealSlots to Res.string.catalog_meal_slots,
    CatalogSection.RecipeCategories to Res.string.catalog_recipe_categories,
)

private val CatalogSection.kind: NamedKind?
    get() = when (this) {
        CatalogSection.Categories -> NamedKind.Category
        CatalogSection.Stores -> NamedKind.Store
        CatalogSection.MealSlots -> NamedKind.MealSlot
        CatalogSection.RecipeCategories -> NamedKind.RecipeCategory
        else -> null
    }

private val NamedKind.newLabel: StringResource
    get() = when (this) {
        NamedKind.Category -> Res.string.named_new_category
        NamedKind.Store -> Res.string.named_new_store
        NamedKind.MealSlot -> Res.string.named_new_meal_slot
        NamedKind.RecipeCategory -> Res.string.named_new_recipe_category
    }

/**
 * O catálogo (docs/fluxos.md, Navegação): os produtos, as unidades, as categorias (que agrupam a
 * lista), as lojas, as refeições do dia e as categorias das receitas. Desenha-se para a web, mas é o
 * mesmo no Android. Tocar num produto abre o formulário.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(onBack: () -> Unit, onProduct: (String?) -> Unit, vm: CatalogViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalMessages.current.host
    var section by rememberSaveable { mutableStateOf(CatalogSection.Products) }
    var editingNamed by remember { mutableStateOf<Pair<NamedKind, NamedItemDto?>?>(null) }
    var editingCategory by remember { mutableStateOf<CategoryForm?>(null) }
    // Os painéis ficam abertos, com a roda no botão, até o pedido acabar (docs/fluxos.md, Esperar pela rede).
    val closeWhenDone = rememberCloseWhenDone(vm.busy)
    var editingUnit by remember { mutableStateOf<UnitDto?>(null) }
    var creatingUnit by remember { mutableStateOf(false) }
    // O modo Reordenar é de um separador. A ordem muda só no ecrã até ao "Guardar", como num formulário, e sair dele
    // com a ordem por guardar (o X, o voltar ou outro separador) pergunta antes (docs/clientes.md, Catálogo).
    var reordering by rememberSaveable(section) { mutableStateOf(false) }
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun leaveReordering(then: () -> Unit = {}) {
        val exit = {
            vm.discardOrder()
            reordering = false
            then()
        }
        if (state.orderDirty) leaving = exit else exit()
    }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = reordering, onBackCompleted = { leaveReordering() })
    leaving?.let { exit -> DiscardDialog(onDiscard = { leaving = null; exit() }, onKeep = { leaving = null }) }
    val reorderable = when (section) {
        CatalogSection.Categories -> state.categoryTree.size > 1 || state.categoryBranches.isNotEmpty()
        CatalogSection.Stores, CatalogSection.MealSlots, CatalogSection.RecipeCategories -> section.kind?.let { state.named[it] }.orEmpty().size > 1
        else -> false
    }
    LaunchedEffect(vm) { vm.events.collect { snackbar.showSnackbar(it.name?.let { name -> getString(it.text, name) } ?: getString(it.text)) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (reordering) Res.string.catalog_reorder else Res.string.catalog)) },
                navigationIcon = {
                    if (reordering) {
                        IconAction(Res.drawable.ic_close, Res.string.cancel, { leaveReordering() }, enabled = !state.busy)
                    } else {
                        IconAction(Res.drawable.ic_arrow_back, Res.string.back, onBack)
                    }
                },
                // Os botões do topo são só ícones, como nas Receitas (docs/fluxos.md, Navegação); a reordenar, o
                // "Guardar" é o dos formulários.
                actions = {
                    if (reordering) {
                        // Sem rede não se guarda, mas quem está a reordenar pode sempre sair, pelo X.
                        SaveButton(
                            { vm.saveOrder { reordering = false } },
                            dirty = state.orderDirty,
                            busy = state.busy,
                            modifier = Modifier.padding(end = 8.dp),
                            enabled = state.online,
                        )
                    } else {
                        if (reorderable) IconAction(Res.drawable.ic_swap_vert, Res.string.catalog_reorder, { reordering = true }, enabled = state.online)
                        val (label, onClick) = when (section) {
                            CatalogSection.Products -> Res.string.product_new to { onProduct(null) }
                            CatalogSection.Units -> Res.string.unit_new to { creatingUnit = true }
                            CatalogSection.Categories -> Res.string.named_new_category to { editingCategory = CategoryForm() }
                            else -> section.kind!!.let { kind -> kind.newLabel to { editingNamed = kind to null } }
                        }
                        // As listas que vêm da API só se juntam depois de lidas: a nova vai para o fim delas.
                        val kind = section.kind
                        IconAction(Res.drawable.ic_add, label, onClick, enabled = state.online && (kind?.fromApi != true || kind in state.fetched))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryScrollableTabRow(selectedTabIndex = SECTIONS.indexOfFirst { it.first == section }, edgePadding = 8.dp) {
                SECTIONS.forEach { (value, label) ->
                    Tab(
                        selected = value == section,
                        onClick = { if (reordering && value != section) leaveReordering { section = value } else section = value },
                        text = { Text(stringResource(label)) },
                    )
                }
            }
            if (!state.online) InfoNote(stringResource(Res.string.catalog_offline), Res.drawable.ic_cloud_off)
            if (!state.loaded) return@Column
            val editable = state.online && !state.busy
            when (section) {
                CatalogSection.Products -> Products(state, vm, onProduct)
                CatalogSection.Units -> Units(state.units, editable = state.online, onUnit = { editingUnit = it })
                CatalogSection.Categories -> CategoryTreeList(
                    state,
                    editable,
                    reordering,
                    onEdit = { editingCategory = vm.categoryForm(it) },
                    onToggle = vm::toggleCategory,
                    onMove = vm::moveCategory,
                )
                CatalogSection.Stores -> NamedList(
                    state.named[NamedKind.Store].orEmpty(),
                    editable,
                    reordering,
                    empty = Res.string.catalog_no_stores,
                    emptyIcon = Res.drawable.ic_storefront,
                    intro = Res.string.catalog_stores_order,
                    onEdit = { editingNamed = NamedKind.Store to it },
                    onMove = { id, up -> vm.move(NamedKind.Store, id, up) },
                    // Como as raízes das categorias, e sem número: a ordem das lojas só arruma a escolha.
                    leading = {
                        IconThumb(
                            Res.drawable.ic_storefront,
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    },
                )
                CatalogSection.MealSlots -> FetchedList(
                    NamedKind.MealSlot,
                    state,
                    vm,
                    needNetwork = Res.string.catalog_meal_slots_need_network,
                    failed = Res.string.catalog_meal_slots_failed,
                ) {
                    NamedList(
                        state.named[NamedKind.MealSlot].orEmpty(),
                        editable,
                        reordering,
                        empty = Res.string.catalog_no_meal_slots,
                        emptyIcon = Res.drawable.ic_event,
                        intro = Res.string.catalog_meal_slots_order,
                        onEdit = { editingNamed = NamedKind.MealSlot to it },
                        onMove = { id, up -> vm.move(NamedKind.MealSlot, id, up) },
                        leading = { OrderNumber(it + 1) },
                    )
                }
                CatalogSection.RecipeCategories -> FetchedList(
                    NamedKind.RecipeCategory,
                    state,
                    vm,
                    needNetwork = Res.string.catalog_recipe_categories_need_network,
                    failed = Res.string.catalog_recipe_categories_failed,
                ) {
                    NamedList(
                        state.named[NamedKind.RecipeCategory].orEmpty(),
                        editable,
                        reordering,
                        empty = Res.string.catalog_no_recipe_categories,
                        emptyIcon = Res.drawable.ic_menu_book,
                        intro = Res.string.catalog_recipe_categories_order,
                        onEdit = { editingNamed = NamedKind.RecipeCategory to it },
                        onMove = { id, up -> vm.move(NamedKind.RecipeCategory, id, up) },
                        // Como as raízes das categorias, que também dão as secções: o ícone, e sem número.
                        leading = {
                            IconThumb(
                                Res.drawable.ic_menu_book,
                                container = MaterialTheme.colorScheme.tertiaryContainer,
                                content = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        },
                    )
                }
            }
        }
    }

    editingCategory?.let { form ->
        val options = remember(form) { vm.categoryOptions() } ?: return@let
        CategorySheet(
            form,
            options,
            enabled = state.online && !state.busy,
            onSave = vm::saveCategory,
            onDismiss = { closeWhenDone { editingCategory = null } },
            onDelete = form.id?.let { id ->
                {
                    vm.deleteNamed(NamedKind.Category, id)
                    closeWhenDone { editingCategory = null }
                }
            },
            busy = state.busy,
        )
    }
    editingNamed?.let { (kind, item) ->
        NamedSheet(
            title = stringResource(if (item == null) kind.newLabel else Res.string.named_edit),
            item = item,
            busy = state.busy,
            onDismiss = { closeWhenDone { editingNamed = null } },
            onSave = { name ->
                vm.saveNamed(kind, item?.id, name)
                closeWhenDone { editingNamed = null }
            },
            onDelete = item?.let {
                {
                    vm.deleteNamed(kind, it.id)
                    closeWhenDone { editingNamed = null }
                }
            },
        )
    }
    if (creatingUnit || editingUnit != null) {
        val unit = editingUnit
        UnitSheet(
            unit = unit,
            busy = state.busy,
            onDismiss = {
                closeWhenDone {
                    creatingUnit = false
                    editingUnit = null
                }
            },
            onSave = {
                vm.saveUnit(unit?.id, it)
                closeWhenDone {
                    creatingUnit = false
                    editingUnit = null
                }
            },
            onDelete = unit?.let {
                {
                    vm.deleteUnit(it.id)
                    closeWhenDone { editingUnit = null }
                }
            },
        )
    }
}

@Composable
private fun Products(state: CatalogUi, vm: CatalogViewModel, onProduct: (String?) -> Unit) {
    ReadableList(Modifier.fillMaxSize()) {
        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = vm::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(Res.string.catalog_search)) },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
            )
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp)) {
                ToggleChip(state.showArchived, vm::toggleArchived, stringResource(Res.string.catalog_archived))
            }
        }
        if (state.products.isEmpty()) item { InfoNote(stringResource(Res.string.catalog_nothing), Res.drawable.ic_inventory_2) }
        // Por categoria, como a Despensa: a categoria já não se repete em cada linha.
        for (section in state.products) {
            item(key = "c-" + section.title) { SectionHeader(section.title ?: stringResource(Res.string.list_no_category)) }
            itemsIndexed(section.products, key = { _, it -> it.id }) { i, product ->
                // As variedades vêm logo a seguir ao pai: a última é a que não tem outra a seguir.
                val node = when {
                    product.variety -> if (section.products.getOrNull(i + 1)?.variety == true) TreeNode.Middle else TreeNode.Last
                    product.expanded -> TreeNode.Parent
                    else -> null
                }
                ProductRow(product, node, vm, onProduct)
            }
        }
    }
}

/**
 * Uma linha de um produto: a unidade, o mínimo (ou "manter sempre em casa") e, por baixo, as exceções
 * que ele faz ao que herda. As variedades ficam por baixo do pai, recolhíveis, ligadas pela árvore, como na
 * Despensa; [tree] diz que parte dela a linha desenha.
 */
@Composable
private fun ProductRow(product: ProductLine, tree: TreeNode?, vm: CatalogViewModel, onProduct: (String?) -> Unit) {
    val details = listOfNotNull(
        if (product.presence) stringResource(Res.string.catalog_presence) else product.unit?.let { displayUnitLabel(it) },
        product.minimum?.let { stringResource(Res.string.product_minimum, it.text()) },
        stringResource(Res.string.product_keep).takeIf { product.presence && product.keepInStock },
    )
    val conservation = product.profileKey?.let { profileName(it) }
    val anchor = rememberTreeAnchor()
    ListRow(
        leadingContent = { ProductThumb(product.id, product.name, Modifier.treeThumb(anchor)) },
        supportingContent = {
            Column {
                Text(details.joinToString(" · "))
                conservation?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary) }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (product.archived) {
                    Tag(stringResource(Res.string.catalog_archived_tag), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Como na Despensa, o lugar da seta fica guardado fora das variedades, mesmo sem ela.
                if (!product.variety) ExpandSlot(product.expanded, { vm.toggleExpanded(product.id) }.takeIf { product.varieties > 0 })
            }
        },
        modifier = Modifier.clickable { onProduct(product.id) }
            .familyTree(tree, anchor)
            .then(if (product.variety) Modifier.padding(start = NEST) else Modifier),
    ) { Text(product.name) }
}

/** Os grupos das unidades, por esta ordem; as embalagens não têm dimensão. */
private val UNIT_GROUPS = listOf(
    "mass" to Res.string.dimension_mass,
    "volume" to Res.string.dimension_volume,
    "count" to Res.string.catalog_units_count,
    null to Res.string.catalog_units_packs,
)

/**
 * As unidades por grupos (docs/clientes.md, Catálogo): o nome com a abreviatura e, por baixo, quanto vale na unidade
 * base ("1 kg = 1 000 g"). Só as da casa se mudam, e só com rede; as outras linhas só se leem, por isso não respondem
 * ao toque.
 */
@Composable
private fun Units(units: List<UnitDto>, editable: Boolean, onUnit: (UnitDto) -> Unit) {
    val bases = units.filter { it.isBase }.associateBy { it.dimension }
    ReadableList(Modifier.fillMaxSize()) {
        for ((dimension, title) in UNIT_GROUPS) {
            val group = units.filter { it.dimension == dimension }
            if (group.isEmpty()) continue
            item(key = "g-$dimension") { SectionHeader(stringResource(title)) }
            items(group, key = { it.id }) { unit ->
                val base = bases[unit.dimension]?.takeUnless { unit.isBase }
                val factor = unit.toBase
                ListRow(
                    supportingContent = if (base != null && factor != null) {
                        { Text(stringResource(Res.string.catalog_unit_factor, "1 ${unitLabel(unit)}", "${factorText(factor)} ${unitLabel(base)}")) }
                    } else {
                        null
                    },
                    trailingContent = if (unit.isSystem) {
                        { Tag(stringResource(Res.string.catalog_system_unit), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        null
                    },
                    modifier = if (editable && !unit.isSystem) Modifier.clickable { onUnit(unit) } else Modifier,
                ) { Text(unitTitle(unit)) }
            }
        }
    }
}

/** "Quilograma (kg)": o nome e, se for outra coisa, a abreviatura. */
@Composable
private fun unitTitle(unit: UnitDto): String {
    val name = unit.name.replaceFirstChar { it.uppercaseChar() }
    val short = unitLabel(unit)
    return if (short.equals(unit.name, ignoreCase = true)) name else stringResource(Res.string.catalog_unit_title, name, short)
}

/** Um fator em pt-PT: a vírgula decimal e os milhares separados por um espaço que não parte a linha ("1 000", "0,5"). */
private fun factorText(factor: String): String {
    val whole = factor.substringBefore('.').reversed().chunked(3).joinToString("\u00A0").reversed()
    val fraction = factor.substringAfter('.', "")
    return if (fraction.isEmpty()) whole else "$whole,$fraction"
}

/** Uma lista com nome que não vem no pull ([NamedKind.fromApi]): [content] depois de lida; antes, diz porque ainda não se vê. */
@Composable
private fun FetchedList(
    kind: NamedKind,
    state: CatalogUi,
    vm: CatalogViewModel,
    needNetwork: StringResource,
    failed: StringResource,
    content: @Composable () -> Unit,
) {
    when {
        kind in state.fetched -> content()
        // Uma lista vazia, aqui, diria que não há nenhuma quando só não se leram.
        !state.online -> ReadableList(Modifier.fillMaxSize()) {
            item { InfoNote(stringResource(needNetwork), Res.drawable.ic_cloud_off) }
        }
        kind in state.fetchFailed -> ReadableList(Modifier.fillMaxSize()) {
            item {
                InfoNote(stringResource(failed), Res.drawable.ic_cloud_off) {
                    TextButton({ vm.load(kind) }) { Text(stringResource(Res.string.retry)) }
                }
            }
        }
    }
}

/**
 * Uma lista com nome, pela ordem dela (docs/clientes.md, Catálogo), com o [intro] por cima, a dizer para que serve a
 * ordem; vazia, diz [empty], com o [emptyIcon]. À esquerda de cada item fica o [leading], que recebe a posição. Tocar
 * num item muda-lhe o nome. A ordem muda no modo Reordenar, com as setas, e aí tocar não abre nada.
 */
@Composable
private fun NamedList(
    items: List<NamedItemDto>,
    editable: Boolean,
    reordering: Boolean,
    empty: StringResource,
    emptyIcon: DrawableResource,
    intro: StringResource,
    onEdit: (NamedItemDto) -> Unit,
    onMove: (String, Boolean) -> Unit,
    leading: @Composable (index: Int) -> Unit,
) {
    ReadableList(Modifier.fillMaxSize()) {
        if (items.isEmpty()) {
            item { InfoNote(stringResource(empty), emptyIcon) }
        } else {
            item { InfoNote(stringResource(intro), Res.drawable.ic_info) }
        }
        itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
            ListRow(
                leadingContent = { leading(i) },
                trailingContent = if (reordering) {
                    { MoveArrows(editable, first = i == 0, last = i == items.lastIndex) { up -> onMove(item.id, up) } }
                } else {
                    null
                },
                modifier = if (editable && !reordering) Modifier.clickable { onEdit(item) } else Modifier,
            ) {
                Text(item.name)
            }
        }
    }
}

/**
 * A posição de uma refeição do dia no plano, num círculo verde do tamanho das imagens, com as cores do ícone das
 * raízes das categorias e das lojas.
 */
@Composable
private fun OrderNumber(position: Int) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(position.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** As setas do modo Reordenar: sobem ou descem um item uma posição, entre os irmãos dele. */
@Composable
internal fun MoveArrows(enabled: Boolean, first: Boolean, last: Boolean, onMove: (up: Boolean) -> Unit) {
    Row {
        IconAction(Res.drawable.ic_arrow_upward, Res.string.named_up, { onMove(true) }, enabled = enabled && !first)
        IconAction(Res.drawable.ic_arrow_downward, Res.string.named_down, { onMove(false) }, enabled = enabled && !last)
    }
}

/** Uma loja ou uma refeição do dia. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NamedSheet(
    title: String,
    item: NamedItemDto?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by rememberSaveable { mutableStateOf(item?.name.orEmpty()) }
    // Apagar ou guardar: a roda fica no botão em que se tocou.
    var deleting by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.named_name)) }, singleLine = true)
            if (onDelete != null) Text(stringResource(Res.string.named_delete_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton({
                        deleting = true
                        onDelete()
                    }, enabled = !busy) { BusyContent(busy && deleting) { Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error) } }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                    BusyButton({
                        deleting = false
                        onSave(name)
                    }, busy && !deleting, stringResource(Res.string.save), enabled = name.isNotBlank() && !busy)
                }
            }
        }
    }
}

/**
 * Uma unidade da casa (docs/catalogo.md, Unidades da casa): uma embalagem, sem dimensão, ou uma
 * unidade de massa, volume ou contagem, com quanto vale na unidade base.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitSheet(unit: UnitDto?, busy: Boolean, onDismiss: () -> Unit, onSave: (UnitInput) -> Unit, onDelete: (() -> Unit)?) {
    var name by rememberSaveable { mutableStateOf(unit?.name.orEmpty()) }
    // Apagar ou guardar: a roda fica no botão em que se tocou.
    var deleting by remember { mutableStateOf(false) }
    var plural by rememberSaveable { mutableStateOf(unit?.namePlural.orEmpty()) }
    var abbreviation by rememberSaveable { mutableStateOf(unit?.abbreviation.orEmpty()) }
    var dimension by rememberSaveable { mutableStateOf(unit?.dimension) }
    var factor by rememberSaveable { mutableStateOf(unit?.toBase?.replace('.', ',').orEmpty()) }
    val kinds = listOf(null to Res.string.unit_kind_pack, "mass" to Res.string.dimension_mass, "volume" to Res.string.dimension_volume, "count" to Res.string.dimension_count)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text(stringResource(if (unit == null) Res.string.unit_new else Res.string.unit_edit), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.unit_name)) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(plural, { plural = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.unit_plural)) }, singleLine = true)
                OutlinedTextField(abbreviation, { abbreviation = it }, Modifier.weight(1f), label = { Text(stringResource(Res.string.unit_abbreviation)) }, singleLine = true)
            }
            Text(stringResource(Res.string.unit_kind), style = MaterialTheme.typography.labelLarge)
            ChipChoices(kinds.map { (value, label) -> value to stringResource(label) }, dimension) { dimension = it }
            if (dimension == null) {
                Text(stringResource(Res.string.unit_kind_pack_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val base = when (dimension) {
                    "mass" -> "g"
                    "volume" -> "ml"
                    else -> "un"
                }
                OutlinedTextField(
                    factor,
                    { factor = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.unit_factor) + " " + abbreviation.ifBlank { name }) },
                    suffix = { Text(base) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton({
                        deleting = true
                        onDelete()
                    }, enabled = !busy) { BusyContent(busy && deleting) { Text(stringResource(Res.string.unit_delete), color = MaterialTheme.colorScheme.error) } }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
                    BusyButton(
                        {
                            deleting = false
                            onSave(
                                UnitInput(
                                    name = name.trim(),
                                    namePlural = plural.trim().ifEmpty { null },
                                    abbreviation = abbreviation.trim().ifEmpty { null },
                                    dimension = dimension,
                                    toBase = if (dimension == null) null else factor.trim().replace(',', '.'),
                                    sortOrder = unit?.sortOrder ?: 0,
                                ),
                            )
                        },
                        busy && !deleting,
                        stringResource(Res.string.save),
                        enabled = name.isNotBlank() && (dimension == null || factor.isNotBlank()) && !busy,
                    )
                }
            }
        }
    }
}
