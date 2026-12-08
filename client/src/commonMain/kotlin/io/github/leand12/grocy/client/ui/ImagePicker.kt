package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable

/** O lado maior de uma imagem enviada: chega para qualquer ecrã, e uma fotografia fica com umas centenas de KB. */
const val IMAGE_MAX_SIDE = 1600

/** A qualidade do JPEG enviado, de 0 a 100. */
const val IMAGE_QUALITY = 85

/**
 * Escolher uma imagem para enviar. As apps reduzem-na antes (docs/imagens.md): o lado maior fica em
 * [IMAGE_MAX_SIDE] px, direita como a fotografia foi tirada, em JPEG.
 */
interface ImagePicker {
    /** No Android, tira-se uma fotografia; na web escolhe-se um ficheiro, e no telemóvel o browser já oferece a câmara. */
    val canTakePhoto: Boolean

    fun pick()

    fun takePhoto()
}

/** [onPicked] recebe o JPEG já reduzido; [onFailed], se a imagem não se conseguir ler. Desistir não chama nenhum. */
@Composable
expect fun rememberImagePicker(onPicked: (ByteArray) -> Unit, onFailed: () -> Unit): ImagePicker
