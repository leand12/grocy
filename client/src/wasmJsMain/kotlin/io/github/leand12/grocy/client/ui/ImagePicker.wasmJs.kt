package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.use
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import kotlin.js.Promise

/**
 * Escolhe um ficheiro e reduz-no num canvas: `createImageBitmap` aplica a orientação do EXIF.
 * O PNG intermédio preserva a qualidade até ao recorte. Desistir resolve com null, nos browsers que avisam (o evento `cancel`).
 */
private fun pickAndShrink(maxSide: Int): Promise<ArrayBuffer?> = js(
    """
    new Promise(function (resolve, reject) {
        var input = document.createElement('input');
        input.type = 'file';
        input.accept = 'image/*';
        input.addEventListener('cancel', function () { resolve(null); });
        input.addEventListener('change', function () {
            var file = input.files && input.files[0];
            if (!file) { resolve(null); return; }
            createImageBitmap(file, { imageOrientation: 'from-image' }).then(function (bitmap) {
                var scale = Math.min(1, maxSide / Math.max(bitmap.width, bitmap.height));
                var canvas = document.createElement('canvas');
                canvas.width = Math.max(1, Math.round(bitmap.width * scale));
                canvas.height = Math.max(1, Math.round(bitmap.height * scale));
                canvas.getContext('2d').drawImage(bitmap, 0, 0, canvas.width, canvas.height);
                bitmap.close();
                canvas.toBlob(function (blob) {
                    if (!blob) { reject(new Error('Imagem ilegível')); return; }
                    blob.arrayBuffer().then(resolve, reject);
                }, 'image/png');
            }).catch(reject);
        });
        input.click();
    })
    """,
)

private fun ArrayBuffer.toByteArray(): ByteArray {
    val bytes = Int8Array(this)
    return ByteArray(bytes.length) { bytes[it] }
}

@Composable
actual fun rememberImagePicker(onPicked: (ImageBitmap) -> Unit, onFailed: () -> Unit): ImagePicker {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val failed by rememberUpdatedState(onFailed)
    return remember {
        object : ImagePicker {
            override val canTakePhoto = false

            override fun pick() {
                scope.launch {
                    val image = try {
                        pickAndShrink(IMAGE_MAX_SIDE).await<ArrayBuffer?>()?.let {
                            Image.makeFromEncoded(it.toByteArray()).use { source -> source.toComposeImageBitmap() }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        failed()
                        return@launch
                    }
                    image?.let(picked)
                }
            }

            override fun takePhoto() = pick()
        }
    }
}

internal actual fun ImageBitmap.encodeJpeg(): ByteArray = Image.makeFromBitmap(asSkiaBitmap()).use { image ->
    checkNotNull(image.encodeToData(EncodedImageFormat.JPEG, IMAGE_QUALITY)).use { it.bytes }
}
