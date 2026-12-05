package io.github.leand12.grocy.images

/** O formato e as dimensões de uma imagem, lidos do cabeçalho do ficheiro. */
internal data class ImageInfo(val contentType: String, val width: Int, val height: Int)

/**
 * Reconhece JPEG, PNG e WebP pelos primeiros bytes, sem confiar no Content-Type do pedido, e lê a
 * largura e a altura do cabeçalho, sem descodificar a imagem. Devolve null se não for nenhum dos três.
 */
internal fun detectImage(bytes: ByteArray): ImageInfo? =
    (png(bytes) ?: jpeg(bytes) ?: webp(bytes))?.takeIf { it.width > 0 && it.height > 0 }

private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

/** PNG: a assinatura e, logo a seguir, o bloco IHDR com a largura e a altura (big-endian). */
private fun png(b: ByteArray): ImageInfo? {
    if (b.size < 24 || !b.startsWith(PNG_SIGNATURE) || b.ascii(12, 4) != "IHDR") return null
    return ImageInfo("image/png", b.u32be(16), b.u32be(20))
}

/** JPEG: percorre os segmentos até ao SOF (início do frame), que tem a altura e a largura. */
private fun jpeg(b: ByteArray): ImageInfo? {
    if (b.size < 4 || b.u8(0) != 0xFF || b.u8(1) != 0xD8) return null
    var pos = 2
    while (pos + 4 <= b.size) {
        if (b.u8(pos) != 0xFF) return null
        val marker = b.u8(pos + 1)
        when {
            marker == 0xFF -> pos++                                       // bytes de enchimento
            marker == 0x01 || marker in 0xD0..0xD9 -> pos += 2            // marcadores sem comprimento
            marker in 0xC0..0xCF && marker !in setOf(0xC4, 0xC8, 0xCC) -> {
                if (pos + 9 > b.size) return null
                return ImageInfo("image/jpeg", width = b.u16be(pos + 7), height = b.u16be(pos + 5))
            }
            else -> pos += 2 + b.u16be(pos + 2)
        }
    }
    return null
}

/** WebP: um ficheiro RIFF; as dimensões dependem do primeiro bloco (VP8 com perdas, VP8L sem perdas, ou VP8X). */
private fun webp(b: ByteArray): ImageInfo? {
    if (b.size < 30 || b.ascii(0, 4) != "RIFF" || b.ascii(8, 4) != "WEBP") return null
    return when (b.ascii(12, 4)) {
        "VP8 " -> ImageInfo("image/webp", b.u16le(26) and 0x3FFF, b.u16le(28) and 0x3FFF)
        "VP8L" -> {
            if (b.u8(20) != 0x2F) return null
            val bits = b.u32le(21)
            ImageInfo("image/webp", (bits and 0x3FFF) + 1, ((bits shr 14) and 0x3FFF) + 1)
        }
        "VP8X" -> ImageInfo("image/webp", b.u24le(24) + 1, b.u24le(27) + 1)
        else -> null
    }
}

private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

private fun ByteArray.ascii(from: Int, length: Int) = String(this, from, length, Charsets.US_ASCII)

private fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF

private fun ByteArray.u16be(i: Int) = (u8(i) shl 8) or u8(i + 1)

/** Um inteiro de 32 bits sem sinal; acima de Int.MAX_VALUE fica negativo, e é recusado como dimensão. */
private fun ByteArray.u32be(i: Int) = (u16be(i) shl 16) or u16be(i + 2)

private fun ByteArray.u16le(i: Int) = u8(i) or (u8(i + 1) shl 8)

private fun ByteArray.u24le(i: Int) = u16le(i) or (u8(i + 2) shl 16)

private fun ByteArray.u32le(i: Int) = u24le(i) or (u8(i + 3) shl 24)
