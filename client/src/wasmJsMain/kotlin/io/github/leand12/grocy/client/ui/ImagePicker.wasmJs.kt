package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import kotlin.js.Promise

/**
 * Escolhe um ficheiro e reduz-no num canvas: `createImageBitmap` endireita-o pelo EXIF, e o canvas dá o
 * JPEG. Desistir resolve com null, nos browsers que avisam (o evento `cancel`).
 */
private fun pickAndShrink(maxSide: Int, quality: Double): Promise<ArrayBuffer?> = js(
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
                }, 'image/jpeg', quality);
            }, reject);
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
actual fun rememberImagePicker(onPicked: (ByteArray) -> Unit, onFailed: () -> Unit): ImagePicker {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val failed by rememberUpdatedState(onFailed)
    return remember {
        object : ImagePicker {
            override val canTakePhoto = false

            override fun pick() {
                scope.launch {
                    val buffer = try {
                        pickAndShrink(IMAGE_MAX_SIDE, IMAGE_QUALITY / 100.0).await<ArrayBuffer?>()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        failed()
                        return@launch
                    }
                    buffer?.let { picked(it.toByteArray()) }
                }
            }

            override fun takePhoto() = pick()
        }
    }
}
