package io.github.leand12.grocy.client.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScannedCodesTest {

    private fun linear(raw: String) = SeenCode(CodeShape.Linear, raw)
    private fun qr(raw: String) = SeenCode(CodeShape.Qr, raw)
    private fun dataMatrix(raw: String) = SeenCode(CodeShape.DataMatrix, raw)

    private fun pick(vararg seen: SeenCode) = pickCode(seen.toList())

    @Test
    fun `as barras ganham a um QR code na mesma imagem`() {
        assertEquals("5601234567892", pick(qr("https://marca.pt/promo"), linear("5601234567892")))
        assertEquals("5601234567892", pick(qr("AB-1234"), linear("5601234567892")))
        // As barras usam-se como vêm, mesmo com o formato da GS1
        assertEquals("0105601234567892", pick(linear("0105601234567892")))
    }

    @Test
    fun `um GS1 Digital Link dá o EAN, sem o lote nem a validade`() {
        assertEquals("5601234567892", pick(qr("https://id.gs1.org/01/05601234567892/10/L42?17=270131")))
        assertEquals("5601234567892", pick(qr("https://marca.pt/produtos/gtin/05601234567892")))
        // Os QR codes levam muitas vezes o endereço em maiúsculas, que ocupa menos
        assertEquals("5601234567892", pick(qr("HTTPS://ID.GS1.ORG/01/05601234567892")))
        // O GTIN também pode vir sem os zeros à esquerda
        assertEquals("5601234567892", pick(qr("https://id.gs1.org/01/5601234567892#x")))
    }

    @Test
    fun `o GTIN fica com o comprimento das barras`() {
        assertEquals("96385074", pick(qr("https://id.gs1.org/01/00000096385074")))
        assertEquals("036000291452", pick(qr("https://id.gs1.org/01/00036000291452")))
        assertEquals("4006381333931", pick(qr("https://id.gs1.org/01/04006381333931")))
        // Um GTIN-14 de verdade, de uma caixa de várias embalagens, fica com 14
        assertEquals("15601234567899", pick(qr("https://id.gs1.org/01/15601234567899")))
    }

    @Test
    fun `um GTIN com o algarismo de controlo errado não serve, e o endereço ignora-se`() {
        assertNull(pick(qr("https://id.gs1.org/01/05601234567891")))
        assertNull(pick(qr("https://id.gs1.org/01/123")))
    }

    @Test
    fun `o texto de um Data Matrix da GS1 dá o EAN`() {
        assertEquals("5601234567892", pick(dataMatrix("]d201056012345678921727013110L42")))
        assertEquals("5601234567892", pick(dataMatrix("\u001D0105601234567892172701311\u001D0L42")))
        assertEquals("5601234567892", pick(dataMatrix("(01)05601234567892(17)270131")))
        assertEquals("5601234567892", pick(qr("0105601234567892")))
    }

    @Test
    fun `outro texto num QR code usa-se como vem, se couber num código`() {
        assertEquals("AB-1234", pick(qr("AB-1234")))
        assertEquals("AB-1234", pick(qr(" AB-1234\n")))
        assertEquals("5601234567892", pick(qr("5601234567892")))
        assertEquals("A".repeat(64), pick(qr("A".repeat(64))))
        assertNull(pick(qr("A".repeat(65))))
        assertNull(pick(qr("Recicla no ecoponto amarelo")))
    }

    @Test
    fun `um endereço que não é da GS1 é publicidade e ignora-se`() {
        assertNull(pick(qr("https://continente.pt/promo")))
        assertNull(pick(qr("www.marca.pt")))
        // Continua à procura entre os outros da mesma imagem
        assertEquals("AB-1234", pick(qr("https://continente.pt/promo"), qr("AB-1234")))
    }

    @Test
    fun `outro texto num Data Matrix é o lote, e não se usa`() {
        assertNull(pick(dataMatrix("L23450931")))
        assertNull(pick())
    }
}
