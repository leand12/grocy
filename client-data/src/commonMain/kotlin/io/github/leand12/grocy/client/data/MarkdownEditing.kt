package io.github.leand12.grocy.client.data

/**
 * Um texto e o que está escolhido nele, de [start] a [end]; iguais, é só o cursor. É o que os botões de formatação
 * mudam (docs/clientes.md, Formulários), para quem escreve uma receita não ter de saber o markdown.
 */
data class TextEdit(val text: String, val start: Int, val end: Int = start)

/** O negrito e o itálico, com a marca que os escreve. */
enum class MarkdownInline(val mark: String) { Bold("**"), Italic("*") }

/** O que se põe no início de uma linha: um título, um item com pontos ou um item numerado. */
enum class MarkdownBlock { Heading, Bullet, Numbered }

/** O início de uma linha que já é um título ou um item de lista, como o lê o MarkdownText. */
private val linePrefix = Regex("""^\s*(#{1,6}\s+|[-*+]\s+|(\d+)[.)]\s+)""")

private fun blockOf(line: String): MarkdownBlock? {
    val match = linePrefix.find(line) ?: return null
    val marker = match.groupValues[1]
    return when {
        marker.startsWith("#") -> MarkdownBlock.Heading
        match.groupValues[2].isNotEmpty() -> MarkdownBlock.Numbered
        else -> MarkdownBlock.Bullet
    }
}

private fun prefixLength(line: String): Int = linePrefix.find(line)?.value?.length ?: 0

/**
 * Põe ou tira o negrito ou o itálico do que está escolhido. Sem nada escolhido, usa a palavra onde está o cursor; fora
 * de uma palavra, deixa as marcas vazias com o cursor no meio, para se escrever lá dentro. Numa escolha com várias
 * linhas, cada linha leva as suas marcas, sem o início de lista ou de título, porque o markdown não as junta. Os
 * espaços nas pontas ficam de fora, porque "*texto *" não é itálico.
 */
fun TextEdit.toggle(style: MarkdownInline): TextEdit {
    val mark = style.mark
    if (start == end) {
        val word = wordAround(start)
        if (word == null) {
            // Entre duas marcas vazias ("**|**"), o mesmo botão tira-as.
            if (has(style, starsBefore(start), starsAfter(start))) {
                return TextEdit(text.removeRange(start, start + mark.length).removeRange(start - mark.length, start), start - mark.length)
            }
            return TextEdit(text.substring(0, start) + mark + mark + text.substring(start), start + mark.length)
        }
        val done = TextEdit(text, word.first, word.last + 1).toggle(style)
        return TextEdit(done.text, done.start + (start - word.first))
    }
    val segments = segments()
    if (segments.isEmpty()) return this
    val off = segments.all { (s, e) -> wrapped(style, s, e) != null }
    var result = text
    var newStart = start
    var newEnd = -1
    // De trás para a frente, para as posições das linhas de cima continuarem certas.
    for ((s, e) in segments.reversed()) {
        val before = result.length
        val current = TextEdit(result, s, e)
        val (next, contentStart, contentEnd) = when {
            off -> current.unwrap(style, s, e)
            current.wrapped(style, s, e) != null -> Triple(result, s, e)
            else -> Triple(result.substring(0, s) + mark + result.substring(s, e) + mark + result.substring(e), s + mark.length, e + mark.length)
        }
        result = next
        newEnd = if (newEnd < 0) contentEnd else newEnd + (result.length - before)
        newStart = contentStart
    }
    return TextEdit(result, newStart, newEnd)
}

/**
 * Põe ou tira um título ou uma lista nas linhas onde está o cursor ou a escolha. Se já forem todas desse tipo, tira-o;
 * senão, passa-as todas a ele, trocando o que tinham. Uma lista numerada conta a partir do item numerado logo acima,
 * porque o MarkdownText mostra o número escrito. As linhas em branco do meio ficam como estão.
 */
fun TextEdit.toggle(block: MarkdownBlock): TextEdit {
    val first = text.lastIndexOf('\n', start - 1) + 1
    // Uma escolha que acaba no início de uma linha não a apanha.
    val stop = if (end > start && text[end - 1] == '\n') end - 1 else end
    val last = text.indexOf('\n', stop).let { if (it < 0) text.length else it }
    val lines = text.substring(first, last).split('\n')
    val filled = lines.filter { it.isNotBlank() }
    val off = filled.isNotEmpty() && filled.all { blockOf(it) == block }
    var number = text.substring(0, first).removeSuffix("\n").substringAfterLast('\n')
        .let { linePrefix.find(it)?.groupValues?.get(2)?.toIntOrNull() }?.plus(1) ?: 1
    val changed = lines.map { line ->
        val content = line.substring(prefixLength(line))
        when {
            off -> content
            line.isBlank() && lines.size > 1 -> line
            else -> when (block) {
                MarkdownBlock.Heading -> "# "
                MarkdownBlock.Bullet -> "- "
                MarkdownBlock.Numbered -> "${number++}. "
            } + content
        }
    }
    val joined = changed.joinToString("\n")
    val result = text.substring(0, first) + joined + text.substring(last)
    if (start != end) return TextEdit(result, first, first + joined.length)
    // Só o cursor: fica no mesmo sítio do texto da linha, depois do novo início.
    val old = lines.first()
    val offset = (start - first - prefixLength(old)).coerceAtLeast(0)
    return TextEdit(result, first + prefixLength(changed.first()) + offset)
}

/**
 * O que faz o Enter no cursor. Num item de lista, o seguinte começa já com o marcador: o mesmo ("- "), ou o número
 * seguinte, e os itens numerados de baixo passam um número à frente. Num item vazio, a lista acaba: o marcador sai e
 * não se muda de linha, como nos editores de texto. Fora de uma lista, ou antes do marcador, é só a mudança de linha.
 */
fun TextEdit.newLine(): TextEdit {
    val plain = TextEdit(text.substring(0, start) + "\n" + text.substring(end), start + 1)
    if (start != end) return plain
    val lineStart = text.lastIndexOf('\n', start - 1) + 1
    val lineEnd = text.indexOf('\n', start).let { if (it < 0) text.length else it }
    val line = text.substring(lineStart, lineEnd)
    val match = linePrefix.find(line) ?: return plain
    val block = blockOf(line)
    if (block == MarkdownBlock.Heading || start < lineStart + match.value.length) return plain
    if (line.substring(match.value.length).isBlank()) return TextEdit(text.substring(0, lineStart) + text.substring(lineEnd), lineStart)
    val indent = line.takeWhile { it.isWhitespace() }
    val digits = match.groupValues[2]
    val marker = if (block == MarkdownBlock.Numbered) {
        val number = digits.toIntOrNull() ?: return plain
        "${number + 1}${match.groupValues[1][digits.length]} "
    } else {
        "${match.groupValues[1].first()} "
    }
    val inserted = "\n" + indent + marker
    val cursor = start + inserted.length
    val result = text.substring(0, start) + inserted + text.substring(start)
    if (block != MarkdownBlock.Numbered) return TextEdit(result, cursor)
    val next = result.indexOf('\n', cursor)
    if (next < 0) return TextEdit(result, cursor)
    return TextEdit(renumber(result, next + 1, digits.toInt() + 2), cursor)
}

/** Os itens numerados seguidos a partir da linha em [from] passam a contar de [first]. */
private fun renumber(text: String, from: Int, first: Int): String {
    val result = StringBuilder(text.substring(0, from))
    var number = first
    var at = from
    while (true) {
        val lineEnd = text.indexOf('\n', at).let { if (it < 0) text.length else it }
        val line = text.substring(at, lineEnd)
        val digits = linePrefix.find(line)?.groupValues?.get(2).orEmpty()
        if (digits.isEmpty()) return result.append(text.substring(at)).toString()
        val indent = line.takeWhile { it.isWhitespace() }
        result.append(indent).append(number++).append(line.substring(indent.length + digits.length))
        if (lineEnd == text.length) return result.toString()
        result.append('\n')
        at = lineEnd + 1
    }
}

/** As partes da escolha em cada linha, sem os espaços nas pontas nem o início de lista ou de título. */
private fun TextEdit.segments(): List<Pair<Int, Int>> {
    val segments = mutableListOf<Pair<Int, Int>>()
    var lineStart = text.lastIndexOf('\n', start - 1) + 1
    while (lineStart <= end) {
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        var s = maxOf(start, lineStart + prefixLength(text.substring(lineStart, lineEnd)))
        var e = minOf(end, lineEnd)
        while (s < e && text[s].isWhitespace()) s++
        while (e > s && text[e - 1].isWhitespace()) e--
        if (s < e) segments += s to e
        if (lineEnd >= end) break
        lineStart = lineEnd + 1
    }
    return segments
}

/** Os asteriscos seguidos antes e depois de uma posição. */
private fun TextEdit.starsBefore(at: Int, from: Int = 0): Int = text.substring(from, at).takeLastWhile { it == '*' }.length
private fun TextEdit.starsAfter(at: Int, to: Int = text.length): Int = text.substring(at, to).takeWhile { it == '*' }.length

/** Com [stars] de cada lado, o texto tem o estilo: o negrito são dois, o itálico um, e os dois juntos três. */
private fun has(style: MarkdownInline, before: Int, after: Int): Boolean {
    val stars = minOf(before, after)
    return when (style) {
        MarkdownInline.Bold -> stars >= 2
        MarkdownInline.Italic -> stars % 2 == 1
    }
}

/** Onde está a marca de [style] à volta de s..e: por fora ("**|texto|**") ou por dentro ("|**texto**|"). */
private enum class Wrap { Outside, Inside }

private fun TextEdit.wrapped(style: MarkdownInline, s: Int, e: Int): Wrap? {
    if (has(style, starsBefore(s), starsAfter(e))) return Wrap.Outside
    val leading = starsAfter(s, e)
    val trailing = starsBefore(e, s)
    if (leading + trailing < e - s && has(style, leading, trailing)) return Wrap.Inside
    return null
}

private fun TextEdit.unwrap(style: MarkdownInline, s: Int, e: Int): Triple<String, Int, Int> {
    val m = style.mark.length
    return when (wrapped(style, s, e)) {
        Wrap.Outside -> Triple(text.substring(0, s - m) + text.substring(s, e) + text.substring(e + m), s - m, e - m)
        else -> Triple(text.substring(0, s) + text.substring(s + m, e - m) + text.substring(e), s, e - 2 * m)
    }
}

/** A palavra onde está o cursor, se estiver numa; as letras e os algarismos fazem a palavra. */
private fun TextEdit.wordAround(at: Int): IntRange? {
    var s = at
    var e = at
    while (s > 0 && text[s - 1].isLetterOrDigit()) s--
    while (e < text.length && text[e].isLetterOrDigit()) e++
    return if (s < e) s until e else null
}
