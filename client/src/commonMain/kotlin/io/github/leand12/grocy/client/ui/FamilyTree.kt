package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.pantry_hide_varieties
import io.github.leand12.grocy.client.resources.pantry_show_varieties
import org.jetbrains.compose.resources.StringResource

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
 * vazio, para a coluna da direita ser a mesma em todos. As categorias usam-na para as subcategorias, com [show] e
 * [hide] delas.
 */
@Composable
fun ExpandSlot(
    expanded: Boolean,
    onExpand: (() -> Unit)?,
    show: StringResource = Res.string.pantry_show_varieties,
    hide: StringResource = Res.string.pantry_hide_varieties,
) {
    Box(Modifier.width(NEST), contentAlignment = Alignment.Center) {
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
    val width = 1.5.dp.toPx()
    val gap = TREE_GAP.toPx()
    if (node == TreeNode.Parent) {
        drawLine(color, Offset(x, thumb.bottom + gap), Offset(x, size.height), width)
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
        lineTo(thumb.left - gap, y)
    }
    drawPath(branch, color, style = Stroke(width))
}
