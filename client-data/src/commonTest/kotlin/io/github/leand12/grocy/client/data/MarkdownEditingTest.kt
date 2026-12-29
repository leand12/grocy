package io.github.leand12.grocy.client.data

import kotlin.test.Test
import kotlin.test.assertEquals

class MarkdownEditingTest {

    /** Um texto com a escolha marcada por [ e ], ou o cursor por |. */
    private fun edit(marked: String): TextEdit {
        val cursor = marked.indexOf('|')
        if (cursor >= 0) return TextEdit(marked.removeRange(cursor, cursor + 1), cursor)
        val start = marked.indexOf('[')
        val end = marked.indexOf(']') - 1
        return TextEdit(marked.replace("[", "").replace("]", ""), start, end)
    }

    private fun TextEdit.marked(): String =
        if (start == end) text.substring(0, start) + "|" + text.substring(start) else text.substring(0, start) + "[" + text.substring(start, end) + "]" + text.substring(end)

    private fun bold(marked: String) = edit(marked).toggle(MarkdownInline.Bold).marked()
    private fun italic(marked: String) = edit(marked).toggle(MarkdownInline.Italic).marked()
    private fun block(block: MarkdownBlock, marked: String) = edit(marked).toggle(block).marked()

    @Test
    fun `o negrito envolve a escolha e, outra vez, tira-se`() {
        assertEquals("Junta o **[sal]** no fim", bold("Junta o [sal] no fim"))
        assertEquals("Junta o [sal] no fim", bold("Junta o **[sal]** no fim"))
        // Escolhido com as marcas, também se tira
        assertEquals("Junta o [sal] no fim", bold("Junta o [**sal**] no fim"))
    }

    @Test
    fun `os espaços nas pontas da escolha ficam de fora das marcas`() {
        assertEquals("Junta o *[sal]* no fim", italic("Junta o[ sal ]no fim"))
    }

    @Test
    fun `sem escolha, usa a palavra do cursor, e fora de uma deixa as marcas vazias`() {
        assertEquals("Junta o **s|al** no fim", bold("Junta o s|al no fim"))
        assertEquals("Junta o s|al no fim", bold("Junta o **s|al** no fim"))
        assertEquals("Junta **|** o sal", bold("Junta | o sal"))
        assertEquals("Junta | o sal", bold("Junta **|** o sal"))
    }

    @Test
    fun `o itálico e o negrito juntam-se sem se confundir`() {
        assertEquals("***[sal]***", italic("**[sal]**"))
        assertEquals("*[sal]*", bold("***[sal]***"))
        // O itálico não tira um asterisco do negrito
        assertEquals("**[sal]**", italic("***[sal]***"))
    }

    @Test
    fun `numa escolha com várias linhas, cada linha leva as suas marcas, depois do início da lista`() {
        assertEquals("- **[ovos**\n- **farinha]**", bold("[- ovos\n- farinha]"))
        assertEquals("- [ovos\n- farinha]", bold("[- **ovos**\n- **farinha**]"))
    }

    @Test
    fun `uma lista põe-se e tira-se nas linhas escolhidas, e as em branco ficam`() {
        assertEquals("[- ovos\n\n- farinha]", block(MarkdownBlock.Bullet, "ov[os\n\nfar]inha"))
        assertEquals("[ovos\n\nfarinha]", block(MarkdownBlock.Bullet, "[- ovos\n\n- farinha]"))
    }

    @Test
    fun `uma lista numerada troca a de pontos e conta a partir do item de cima`() {
        assertEquals("[1. ovos\n2. farinha]", block(MarkdownBlock.Numbered, "[- ovos\n- farinha]"))
        assertEquals("1. ovos\n2. far|inha", block(MarkdownBlock.Numbered, "1. ovos\nfar|inha"))
    }

    private fun enter(marked: String) = edit(marked).newLine().marked()

    @Test
    fun `o Enter num item de lista começa o seguinte com o mesmo marcador`() {
        assertEquals("- ovos\n- |", enter("- ovos|"))
        assertEquals("  * ovos\n  * |", enter("  * ovos|"))
        // A meio do item, o resto passa para o seguinte
        assertEquals("- ov\n- |os", enter("- ov|os"))
    }

    @Test
    fun `o Enter num item numerado usa o número seguinte e passa os de baixo um à frente`() {
        assertEquals("1) ovos\n2) |", enter("1) ovos|"))
        assertEquals("1. ovos\n2. |\n3. farinha\n4. leite\n\n1. outra", enter("1. ovos|\n2. farinha\n3. leite\n\n1. outra"))
    }

    @Test
    fun `o Enter num item vazio acaba a lista, e fora de uma lista é só a mudança de linha`() {
        assertEquals("- ovos\n|", enter("- ovos\n- |"))
        assertEquals("# Massa\n|", enter("# Massa|"))
        assertEquals("Mexer\n|", enter("Mexer|"))
        // Antes do marcador, também
        assertEquals("\n|- ovos", enter("|- ovos"))
    }

    @Test
    fun `o título vai para o início da linha do cursor, e o cursor fica no mesmo sítio do texto`() {
        assertEquals("Massa\n# Re|cheio", block(MarkdownBlock.Heading, "Massa\nRe|cheio"))
        assertEquals("Massa\nRe|cheio", block(MarkdownBlock.Heading, "Massa\n# Re|cheio"))
        assertEquals("# |", block(MarkdownBlock.Heading, "|"))
    }
}
