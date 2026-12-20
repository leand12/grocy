package io.github.leand12.grocy.client.stock

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.ic_kitchen
import io.github.leand12.grocy.client.resources.ic_lock_open
import io.github.leand12.grocy.client.resources.ic_search
import io.github.leand12.grocy.client.resources.list_no_category
import io.github.leand12.grocy.client.resources.pantry_all
import io.github.leand12.grocy.client.resources.pantry_all_categories
import io.github.leand12.grocy.client.resources.pantry_also_empty
import io.github.leand12.grocy.client.resources.pantry_empty_text
import io.github.leand12.grocy.client.resources.pantry_empty_title
import io.github.leand12.grocy.client.resources.pantry_hide_varieties
import io.github.leand12.grocy.client.resources.pantry_nothing
import io.github.leand12.grocy.client.resources.pantry_pick_text
import io.github.leand12.grocy.client.resources.pantry_pick_title
import io.github.leand12.grocy.client.resources.pantry_search
import io.github.leand12.grocy.client.resources.pantry_show_varieties
import io.github.leand12.grocy.client.resources.stock_finished
import io.github.leand12.grocy.client.resources.stock_opened
import io.github.leand12.grocy.client.resources.stock_present
import io.github.leand12.grocy.client.resources.tab_pantry
import io.github.leand12.grocy.client.resources.variety_unknown
import io.github.leand12.grocy.client.ui.CategoryMenu
import io.github.leand12.grocy.client.ui.Detail
import io.github.leand12.grocy.client.ui.Details
import io.github.leand12.grocy.client.ui.DueTag
import io.github.leand12.grocy.client.ui.EmptyState
import io.github.leand12.grocy.client.ui.FAB_CLEARANCE
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.LocalHasSidebar
import io.github.leand12.grocy.client.ui.LocalMessages
import io.github.leand12.grocy.client.ui.MenuActions
import io.github.leand12.grocy.client.ui.MoreMenu
import io.github.leand12.grocy.client.ui.PackLines
import io.github.leand12.grocy.client.ui.ProductThumb
import io.github.leand12.grocy.client.ui.ReadableList
import io.github.leand12.grocy.client.ui.SectionHeader
import io.github.leand12.grocy.client.ui.text
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** A partir desta largura (sem a barra lateral), a ficha do produto abre ao lado da lista. */
private val TWO_PANES = 900.dp

/** A largura da lista quando a ficha está ao lado. */
private val LIST_PANE = 440.dp

/**
 * O lugar da seta de um pai, à direita, guardado também nos produtos sem variedades, e a indentação das
 * variedades, à esquerda: as variedades têm a largura dos outros, só que deslocadas (docs/fluxos.md, percurso 4).
 */
private val NEST = 48.dp

/** O centro da imagem do pai, onde desce a árvore das variedades: a margem da linha (16) e metade da imagem (40). */
private val TRUNK = 36.dp

/** A largura mínima do total, para as embalagens ao lado começarem no mesmo sítio em quase todas as linhas. */
private val TOTAL = 56.dp

/**
 * A Despensa (docs/fluxos.md, percurso 4): tocar num produto abre a ficha. Num ecrã largo, a ficha abre
 * ao lado da lista, e a lista fica onde estava.
 */
@Composable
fun PantryScreen(
    menu: MenuActions,
    onProduct: (String) -> Unit,
    onEdit: (String) -> Unit,
    fab: @Composable () -> Unit,
    vm: PantryViewModel = koinViewModel(),
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth < TWO_PANES) {
            PantryList(vm, menu, selected = null, onProduct = onProduct, fab = fab, modifier = Modifier.fillMaxSize())
            return@BoxWithConstraints
        }
        var selected by rememberSaveable { mutableStateOf<String?>(null) }
        Row(Modifier.fillMaxSize()) {
            PantryList(vm, menu, selected, onProduct = { selected = it }, fab = fab, modifier = Modifier.width(LIST_PANE).fillMaxHeight())
            VerticalDivider()
            // Um Surface, e não uma Box: o painel vazio não tem Scaffold que lhe dê o fundo e a cor do texto.
            Surface(Modifier.weight(1f).fillMaxHeight()) {
                val id = selected
                if (id == null) {
                    EmptyState(Res.drawable.ic_kitchen, stringResource(Res.string.pantry_pick_title), stringResource(Res.string.pantry_pick_text))
                } else {
                    // Na ficha ao lado, o pai de uma variedade abre também ao lado.
                    ProductScreen(ProductRoute(id), onBack = { selected = null }, onEdit = onEdit, fab = {}, inPane = true)
                }
            }
        }
    }
}

/** A lista da Despensa, com a pesquisa e os filtros; [selected] é o produto aberto ao lado. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun PantryList(
    vm: PantryViewModel,
    menu: MenuActions,
    selected: String?,
    onProduct: (String) -> Unit,
    fab: @Composable () -> Unit,
    modifier: Modifier,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.tab_pantry)) }, actions = { MoreMenu(menu) }) },
        floatingActionButton = fab,
        // Com um produto aberto ao lado, o aviso aparece na ficha dele.
        snackbarHost = { if (selected == null) SnackbarHost(LocalMessages.current.host) },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        if (!state.loaded) return@Scaffold
        ReadableList(Modifier.fillMaxSize().padding(padding), bottom = FAB_CLEARANCE) {
            if (state.empty) {
                item { EmptyState(Res.drawable.ic_kitchen, stringResource(Res.string.pantry_empty_title), stringResource(Res.string.pantry_empty_text)) }
                return@ReadableList
            }
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(Res.string.pantry_search)) },
                    leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null) },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
            }
            item {
                val filters = @Composable {
                    if (state.categories.isNotEmpty()) CategoryFilter(state, vm)
                    FilterChip(state.location == null, onClick = { vm.setLocation(null) }, label = { Text(stringResource(Res.string.pantry_all)) })
                    state.locations.forEach { location ->
                        FilterChip(state.location == location.id, onClick = { vm.setLocation(location.id) }, label = { Text(location.name) })
                    }
                    FilterChip(state.alsoEmpty, onClick = vm::toggleAlsoEmpty, label = { Text(stringResource(Res.string.pantry_also_empty)) })
                }
                if (LocalHasSidebar.current) {
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { filters() }
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { filters() }
                }
            }
            if (state.sections.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.pantry_nothing),
                        Modifier.padding(32.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            for (section in state.sections) {
                stickyHeader(key = "s-" + section.title) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        SectionHeader(section.title ?: stringResource(Res.string.list_no_category))
                    }
                }
                for (row in section.rows) {
                    item(key = row.productId) {
                        PantryLine(
                            row,
                            row.productId == selected,
                            onExpand = { vm.toggleExpanded(row.productId) }.takeIf { row.varieties.isNotEmpty() },
                            tree = TreeNode.Parent.takeIf { row.expanded && row.varieties.isNotEmpty() },
                        ) { onProduct(row.productId) }
                    }
                    if (row.expanded) {
                        itemsIndexed(row.varieties, key = { _, it -> it.key }) { i, variety ->
                            val node = if (i == row.varieties.lastIndex) TreeNode.Last else TreeNode.Middle
                            PantryLine(variety, variety.productId == selected && !variety.unknownVariety, onExpand = null, indent = true, tree = node) {
                                onProduct(variety.productId)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Onde fica uma linha na árvore de uma família aberta (docs/fluxos.md, percurso 4): o pai, de onde a linha desce,
 * uma variedade a meio, por onde passa, ou a última, onde acaba.
 */
private enum class TreeNode { Parent, Middle, Last }

/**
 * Uma linha da Despensa. Um pai tem [onExpand], que abre as variedades; uma variedade fica [indent]ada. [selected] é a
 * que está aberta ao lado. Numa família aberta, [tree] diz que parte da árvore a linha desenha.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PantryLine(row: PantryRow, selected: Boolean, onExpand: (() -> Unit)?, indent: Boolean = false, tree: TreeNode? = null, onClick: () -> Unit) {
    // As embalagens, uma linha por tamanho (docs/fluxos.md, Em embalagens).
    val packs = row.packs
    val strong = MaterialTheme.colorScheme.onSurface
    // Fora das embalagens, a quantidade e o aberto, com o cadeado (docs/fluxos.md, Os detalhes de uma linha). O frio não
    // se mostra: o congelado já está no total.
    val details = buildList {
        when {
            !row.inStock -> add(Detail(stringResource(Res.string.stock_finished)))
            row.amount == null -> add(Detail(stringResource(Res.string.stock_present)))
            else -> add(Detail(row.amount.text(), color = strong))
        }
        if (row.opened) add(Detail(stringResource(Res.string.stock_opened), Res.drawable.ic_lock_open))
    }
    // A árvore liga a imagem do pai às das variedades: as posições medem-se, para a linha bater na imagem.
    val treeColor = MaterialTheme.colorScheme.outline
    var rowOrigin by remember { mutableStateOf(Offset.Zero) }
    var thumb by remember { mutableStateOf(Rect.Zero) }
    ListRow(
        leadingContent = { ProductThumb(row.productId, row.name, Modifier.onGloballyPositioned { thumb = it.boundsInRoot() }) },
        supportingContent = {
            when {
                packs == null -> Details(details)
                // Uma quantidade só, que é o total ("2,4 kg", "🔓 210 ml").
                packs.isTotal -> CompositionLocalProvider(LocalContentColor provides strong) { PackLines(packs) }
                // O total primeiro e, à direita, as embalagens, a cinzento; se não couberem ao lado, passam para baixo.
                else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(row.amount?.text().orEmpty(), Modifier.widthIn(min = TOTAL).alignByBaseline(), color = strong)
                    Box(Modifier.alignByBaseline()) { PackLines(packs, MaterialTheme.typography.bodySmall) }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                row.nextDue?.let { DueTag(it, row.tone) }
                // Fora das variedades, o lugar da seta fica guardado, mesmo sem ela: a coluna da direita é a mesma em todos.
                if (!indent) {
                    Box(Modifier.width(NEST), contentAlignment = Alignment.Center) {
                        if (onExpand != null) {
                            IconAction(
                                if (row.expanded) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more,
                                if (row.expanded) Res.string.pantry_hide_varieties else Res.string.pantry_show_varieties,
                                onExpand,
                            )
                        }
                    }
                }
            }
        },
        colors = if (selected) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else ListItemDefaults.colors(),
        modifier = Modifier.clickable(onClick = onClick)
            .onGloballyPositioned { rowOrigin = it.positionInRoot() }
            .drawWithContent {
                drawContent()
                if (tree != null && thumb != Rect.Zero) drawTree(tree, thumb.translate(-rowOrigin), treeColor)
            }
            .then(if (indent) Modifier.padding(start = NEST) else Modifier),
    ) {
        if (row.unknownVariety) Text(stringResource(Res.string.variety_unknown), fontStyle = FontStyle.Italic) else Text(row.name)
    }
}

/**
 * Desenha a parte de [node] da árvore de uma família (docs/fluxos.md, percurso 4). [thumb] é a imagem da linha, nas
 * coordenadas dela. A linha desce pelo centro da imagem do pai ([TRUNK]) e vira, com o canto redondo, para a imagem de
 * cada variedade, como a seta da variedade (↳); na última, acaba aí.
 */
private fun DrawScope.drawTree(node: TreeNode, thumb: Rect, color: Color) {
    val x = TRUNK.toPx()
    val width = 1.5.dp.toPx()
    if (node == TreeNode.Parent) {
        drawLine(color, Offset(x, thumb.bottom), Offset(x, size.height), width)
        return
    }
    // Numa variedade a meio, a linha continua para a seguinte, e o ramo sai dela com o mesmo canto.
    if (node == TreeNode.Middle) drawLine(color, Offset(x, 0f), Offset(x, size.height), width)
    val y = thumb.center.y
    val radius = 8.dp.toPx()
    val branch = Path().apply {
        moveTo(x, 0f)
        lineTo(x, y - radius)
        quadraticTo(x, y, x + radius, y)
        lineTo(thumb.left, y)
    }
    drawPath(branch, color, style = Stroke(width))
}

/**
 * O filtro da categoria: um chip com a escolhida, que abre a árvore. Uma categoria de qualquer nível
 * ("Tubérculos") mostra tudo o que está por baixo dela. Uma fila de chips crescia com cada categoria.
 */
@Composable
private fun CategoryFilter(state: PantryUi, vm: PantryViewModel) {
    var open by remember { mutableStateOf(false) }
    val all = stringResource(Res.string.pantry_all_categories)
    Box {
        FilterChip(
            state.category != null,
            onClick = { open = true },
            label = { Text(state.categories.firstOrNull { it.id == state.category }?.name ?: all) },
            trailingIcon = { Icon(painterResource(if (open) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more), null, Modifier.size(18.dp)) },
        )
        CategoryMenu(open, onDismiss = { open = false }, state.categories, state.category, all, vm::setCategory)
    }
}
