package io.github.leand12.grocy.client.data

/** A forma de um código que a câmara viu: as barras das embalagens, um QR code ou um Data Matrix. */
enum class CodeShape { Linear, Qr, DataMatrix }

/** Um código que a câmara viu, com o texto que leva. */
data class SeenCode(val shape: CodeShape, val raw: String)

/**
 * O código a usar entre os que a câmara viu na mesma imagem, ou null para continuar a ler (docs/clientes.md, Ler
 * códigos).
 * - **As barras ganham:** numa embalagem com as duas coisas, o QR code costuma ser publicidade.
 * - **Um código da GS1** (o GS1 Digital Link de um QR code, ou o texto de um Data Matrix da GS1) dá o número das barras,
 *   sem o lote nem a validade. Assim a mesma embalagem dá o mesmo código das duas maneiras.
 * - **Outro texto num QR code** usa-se como vem, se couber num código (até 64 caracteres, sem espaços) e não for um
 *   endereço. Num Data Matrix, outro texto é quase sempre o lote impresso na lata, e não se usa.
 */
fun pickCode(seen: List<SeenCode>): String? {
    seen.firstOrNull { it.shape == CodeShape.Linear }?.let { return it.raw }
    return seen.firstNotNullOfOrNull { code ->
        val text = code.raw.trim()
        gs1Barcode(text) ?: text.takeIf { code.shape == CodeShape.Qr && isPlainCode(it) }
    }
}

/** Um GS1 Digital Link: `https://…/01/05601234567890/10/L42?17=270131`, ou com `/gtin/` em vez de `/01/`. */
private val digitalLink = Regex("""^https?://[^/?#]+[^?#]*?/(?:01|gtin)/(\d+)(?:[/?#]|$)""", RegexOption.IGNORE_CASE)

/** O texto de um Data Matrix da GS1: começa no GTIN (`01` e 14 algarismos), às vezes com `]d2` à frente ou entre parênteses. */
private val elementString = Regex("""^(?:\][A-Za-z]\d)?\u001D?(?:01|\(01\))(\d{14})""")

private fun gs1Barcode(text: String): String? =
    (digitalLink.find(text) ?: elementString.find(text))?.let { barcodeOf(it.groupValues[1]) }

/**
 * O GTIN como as barras o dão: 8 algarismos num EAN-8, 12 num UPC-A e 13 num EAN-13. Na GS1 vem muitas vezes com 14,
 * com zeros à esquerda. Um número com o algarismo de controlo errado não é um GTIN.
 */
private fun barcodeOf(gtin: String): String? {
    if (gtin.length !in setOf(8, 12, 13, 14) || !hasValidCheckDigit(gtin)) return null
    val full = gtin.padStart(14, '0')
    return when {
        full.startsWith("000000") -> full.takeLast(8)
        full.startsWith("00") -> full.takeLast(12)
        full.startsWith("0") -> full.takeLast(13)
        else -> full
    }
}

/** O último algarismo confere com os outros, pesados 3 e 1 a partir da direita. */
private fun hasValidCheckDigit(digits: String): Boolean {
    val sum = digits.dropLast(1).reversed().withIndex().sumOf { (i, c) -> c.digitToInt() * if (i % 2 == 0) 3 else 1 }
    return (10 - sum % 10) % 10 == digits.last().digitToInt()
}

private fun isPlainCode(text: String): Boolean =
    text.length in 1..64 && text.none(Char::isWhitespace) && "://" !in text && !text.startsWith("www.", ignoreCase = true)
