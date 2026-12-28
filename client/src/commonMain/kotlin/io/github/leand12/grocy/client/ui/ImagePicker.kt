package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/** Limite do lado maior da imagem preparada para o recorte. */
const val IMAGE_MAX_SIDE = 1600

/** A qualidade do JPEG enviado, de 0 a 100. */
const val IMAGE_QUALITY = 85

/**
 * Escolher uma imagem para recortar. O seletor limita o lado maior a [IMAGE_MAX_SIDE] px.
 */
interface ImagePicker {
    /** No Android, tira-se uma fotografia; na web escolhe-se um ficheiro, e no telemóvel o browser já oferece a câmara. */
    val canTakePhoto: Boolean

    fun pick()

    fun takePhoto()
}

/** [onPicked] recebe a imagem pronta a recortar; [onFailed], se a imagem não se conseguir ler. Desistir não chama nenhum. */
@Composable
expect fun rememberImagePicker(onPicked: (ImageBitmap) -> Unit, onFailed: () -> Unit): ImagePicker

internal expect fun ImageBitmap.encodeJpeg(): ByteArray
