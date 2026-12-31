package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** Um bloco das instruções de uma receita. */
private sealed interface Block {
    data class Heading(val text: String) : Block
    data class Paragraph(val text: String) : Block

    /** Um item de lista; [marker] é "1." numa lista numerada e "•" nas outras. */
    data class Item(val marker: String, val text: String) : Block
}

private val numbered = Regex("""^(\d+)[.)]\s+(.*)""")
private val bulleted = Regex("""^[-*+]\s+(.*)""")
private val heading = Regex("""^#{1,6}\s+(.*)""")

/**
 * As instruções das receitas e a descrição de um produto estão em markdown (docs/receitas.md). Só se mostra o que
 * elas usam: títulos, parágrafos, listas numeradas e com pontos, negrito, itálico e ligações (fica o texto).
 *
 * O título tem o tamanho do texto, mais carregado e com espaço por cima (docs/clientes.md, Receitas): fica sempre por
 * baixo de outro título, e maior passava-lhe à frente.
 */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((i, block) in blocks(markdown).withIndex()) {
            when (block) {
                is Block.Heading -> Text(
                    inline(block.text),
                    Modifier.padding(top = if (i > 0) 8.dp else 0.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                is Block.Paragraph -> Text(inline(block.text), style = MaterialTheme.typography.bodyLarge)
                is Block.Item -> Row {
                    Text(block.marker, Modifier.width(28.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(inline(block.text), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun blocks(markdown: String): List<Block> {
    val blocks = mutableListOf<Block>()
    val paragraph = mutableListOf<String>()
    fun flush() {
        if (paragraph.isNotEmpty()) blocks += Block.Paragraph(paragraph.joinToString(" "))
        paragraph.clear()
    }
    for (raw in markdown.lines()) {
        val line = raw.trim()
        val number = numbered.find(line)
        val bullet = bulleted.find(line)
        val title = heading.find(line)
        when {
            line.isEmpty() -> flush()
            title != null -> {
                flush()
                blocks += Block.Heading(title.groupValues[1])
            }
            number != null -> {
                flush()
                blocks += Block.Item("${number.groupValues[1]}.", number.groupValues[2])
            }
            bullet != null -> {
                flush()
                blocks += Block.Item("•", bullet.groupValues[1])
            }
            // Uma linha seguida continua o item de lista anterior, como no markdown.
            paragraph.isEmpty() && blocks.lastOrNull() is Block.Item && raw.startsWith(" ") -> {
                // removeAt, e não removeLast: no Android, este compila para o método do Java 21, que os telemóveis antigos não têm.
                val item = blocks.removeAt(blocks.lastIndex) as Block.Item
                blocks += item.copy(text = item.text + " " + line)
            }
            else -> paragraph += line
        }
    }
    flush()
    return blocks
}

/**
 * O negrito (`**` ou `__`) e o itálico (`*`). O negrito vem primeiro, para `**` não se ler como dois itálicos; o itálico
 * não começa nem acaba num espaço, como no markdown, para "3 * 4 * 5" ficar como está.
 */
private val emphasis = Regex("""\*\*(.+?)\*\*|__(.+?)__|\*(\S(?:.*?\S)?)\*""")
private val link = Regex("""\[([^\]]+)]\([^)]*\)""")

private fun inline(text: String): AnnotatedString = buildAnnotatedString {
    val plain = link.replace(text) { it.groupValues[1] }
    var at = 0
    for (match in emphasis.findAll(plain)) {
        append(plain.substring(at, match.range.first))
        val (strong, underscored, italic) = match.destructured
        val style = if (italic.isNotEmpty()) SpanStyle(fontStyle = FontStyle.Italic) else SpanStyle(fontWeight = FontWeight.SemiBold)
        withStyle(style) { append(strong.ifEmpty { underscored }.ifEmpty { italic }) }
        at = match.range.last + 1
    }
    append(plain.substring(at))
}
