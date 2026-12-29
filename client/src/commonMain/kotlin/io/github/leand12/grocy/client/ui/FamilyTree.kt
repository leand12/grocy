package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.data.TreeLines
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.ic_label
import io.github.leand12.grocy.client.resources.pantry_hide_varieties
import io.github.leand12.grocy.client.resources.pantry_show_varieties
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource

/**
 * O lugar da seta de um pai, à direita, guardado também nos produtos sem variedades, e a indentação das
 * variedades, à esquerda: as variedades têm a largura dos outros, só que deslocadas (docs/fluxos.md, percurso 4).
 */
val NEST = 48.dp

/** O centro da imagem do pai, onde desce a árvore das variedades: a margem da linha (16) e metade da imagem (40). */
private val TRUNK = 36.dp

/** O que a árvore deixa livre à volta das imagens, para não lhes tocar. */
private val TREE_GAP = 6.dp

/**
 * Onde fica uma linha na árvore de uma família aberta (docs/fluxos.md, percurso 4): o pai, de onde a linha desce,
 * uma variedade a meio, por onde passa, ou a última, onde acaba.
 */
enum class TreeNode { Parent, Middle, Last }

/** O lugar de [index] numa família aberta de [count] variedades. */
fun varietyNode(index: Int, count: Int): TreeNode = if (index == count - 1) TreeNode.Last else TreeNode.Middle

/** As posições de uma linha e da imagem dela, medidas para a árvore passar ao lado da imagem. */
@Stable
class TreeAnchor {
    internal var row by mutableStateOf(Offset.Zero)
    internal var thumb by mutableStateOf(Rect.Zero)
}

@Composable
fun rememberTreeAnchor(): TreeAnchor = remember { TreeAnchor() }

/** Marca a imagem de uma linha da árvore. */
fun Modifier.treeThumb(anchor: TreeAnchor): Modifier = onGloballyPositioned { anchor.thumb = it.boundsInRoot() }

/** Desenha, por baixo do conteúdo da linha, a parte de [node] da árvore; sem [node], a linha não faz parte de uma. */
@Composable
fun Modifier.familyTree(node: TreeNode?, anchor: TreeAnchor): Modifier {
    if (node == null) return this
    // Discreta: a árvore liga as linhas, mas não compete com elas.
    val color = MaterialTheme.colorScheme.outlineVariant
    return onGloballyPositioned { anchor.row = it.positionInRoot() }
        .drawWithContent {
            drawContent()
            if (anchor.thumb != Rect.Zero) drawTree(node, anchor.thumb.translate(-anchor.row), color)
        }
}

/**
 * A seta de um pai, que abre e fecha as variedades, no lugar guardado à direita; sem [onExpand], o lugar fica
 * vazio, para a coluna da direita ser a mesma em todos. O lugar guarda também a altura da seta: nas categorias, que só
 * têm o nome, uma raiz sem subcategorias ficava mais baixa e parecia uma subcategoria da de cima. As categorias usam-na
 * para as subcategorias, com [show] e [hide] delas.
 */
@Composable
fun ExpandSlot(
    expanded: Boolean,
    onExpand: (() -> Unit)?,
    show: StringResource = Res.string.pantry_show_varieties,
    hide: StringResource = Res.string.pantry_hide_varieties,
) {
    Box(Modifier.size(NEST), contentAlignment = Alignment.Center) {
        if (onExpand != null) {
            IconAction(
                if (expanded) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more,
                if (expanded) hide else show,
                onExpand,
            )
        }
    }
}

/**
 * Desenha a parte de [node] da árvore de uma família. [thumb] é a imagem da linha, nas coordenadas dela. A linha
 * desce pelo centro da imagem do pai ([TRUNK]) e vira, com o canto redondo, para a imagem de cada variedade, como a
 * seta da variedade (↳); na última, acaba aí. Fica sempre a [TREE_GAP] das imagens.
 */
private fun DrawScope.drawTree(node: TreeNode, thumb: Rect, color: Color) {
    val x = TRUNK.toPx()
    val gap = TREE_GAP.toPx()
    if (node == TreeNode.Parent) {
        drawLine(color, Offset(x, thumb.bottom + gap), Offset(x, size.height), TREE_WIDTH.toPx())
        return
    }
    drawBranch(x, thumb.center.y, thumb.left - gap, last = node == TreeNode.Last, color)
}

/** A grossura das linhas da árvore. */
private val TREE_WIDTH = 1.5.dp

/**
 * O ramo de uma linha da árvore: desce por [x] e vira, com o canto redondo, até [end] à altura [y], como a seta (↳).
 * Fora da última, a linha continua para a seguinte, e o ramo sai dela com o mesmo canto.
 */
private fun DrawScope.drawBranch(x: Float, y: Float, end: Float, last: Boolean, color: Color) {
    val width = TREE_WIDTH.toPx()
    if (!last) drawLine(color, Offset(x, 0f), Offset(x, size.height), width)
    val radius = 8.dp.toPx()
    val branch = Path().apply {
        moveTo(x, 0f)
        lineTo(x, y - radius)
        quadraticTo(x, y, x + radius, y)
        lineTo(end, y)
    }
    drawPath(branch, color, style = Stroke(width))
}

/** A margem de uma linha, antes do nome. */
private val ROW_MARGIN = 16.dp

/** Metade do ícone de uma raiz, para o ramo dela começar por baixo dele. */
private val THUMB_HALF = 20.dp

/** A etiqueta antes do nome de uma subcategoria: o tamanho e o espaço até ao nome. */
private val TAG_SIZE = 18.dp
private val TAG_GAP = 8.dp

/** O que o ícone de uma raiz ocupa antes do nome: o ícone (40), a margem dele (4) e o espaço até ao texto (12). */
private val ROOT_ICON = 56.dp

/**
 * A indentação de uma subcategoria: o nome começa meio passo ([NEST]) à direita do da raiz, que vem depois do ícone,
 * e cada nível abaixo mais um passo. Uma raiz não se indenta: o ícone já a empurra.
 */
fun categoryIndent(depth: Int): Dp = if (depth == 0) 0.dp else ROOT_ICON + NEST / 2 + NEST * (depth - 1)

/**
 * A árvore das categorias (docs/clientes.md, Catálogo), com a forma da das famílias. Uma subcategoria tem uma etiqueta
 * antes do nome, para a indentação não ficar vazia, e uma raiz tem o ícone. O ramo de uma categoria aberta desce pelo
 * centro do ícone ou da etiqueta, como o de um pai pela imagem, e vira para a etiqueta de cada uma de dentro
 * ([categoryIndent]); como nas imagens das famílias, a linha para antes deles, sem lhes tocar. A linha tem o nome ao
 * centro e começa na margem da lista, antes da indentação.
 */
@Composable
fun Modifier.categoryBranch(depth: Int, lines: TreeLines): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    // A verde, como o ícone das raízes, para não se confundir com o nome.
    val tagColor = ColorFilter.tint(MaterialTheme.colorScheme.primary)
    val tag = painterResource(Res.drawable.ic_label)
    return drawWithContent {
        drawContent()
        val y = size.height / 2
        val half = (TAG_SIZE / 2).toPx()
        fun tagCenter(level: Int) = (ROW_MARGIN + categoryIndent(level) - TAG_GAP - TAG_SIZE / 2).toPx()
        fun trunk(level: Int) = if (level == 0) TRUNK.toPx() else tagCenter(level)
        lines.through.forEachIndexed { level, through ->
            if (through) drawLine(color, Offset(trunk(level), 0f), Offset(trunk(level), size.height), TREE_WIDTH.toPx())
        }
        if (depth > 0) {
            drawBranch(trunk(depth - 1), y, tagCenter(depth) - half - TREE_GAP.toPx(), lines.last, color)
            translate(tagCenter(depth) - half, y - half) { with(tag) { draw(Size(2 * half, 2 * half), colorFilter = tagColor) } }
        }
        if (lines.open) {
            val top = y + (if (depth == 0) THUMB_HALF.toPx() else half) + TREE_GAP.toPx()
            drawLine(color, Offset(trunk(depth), top), Offset(trunk(depth), size.height), TREE_WIDTH.toPx())
        }
    }
}
