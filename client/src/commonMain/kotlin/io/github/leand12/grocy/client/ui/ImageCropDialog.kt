package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.image_crop_confirm
import io.github.leand12.grocy.client.resources.image_crop_hint
import io.github.leand12.grocy.client.resources.image_crop_title
import io.github.leand12.grocy.client.resources.image_crop_zoom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
internal fun ImageCropDialog(image: ImageBitmap, onConfirm: (ByteArray) -> Unit, onDismiss: () -> Unit, onFailed: () -> Unit) {
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    val zoom = rememberSliderState(value = 1f, trackRange = 1f..4f)
    var center by remember { mutableStateOf(Offset(image.width / 2f, image.height / 2f)) }
    val shortSide = minOf(image.width, image.height)
    fun cropSide(scale: Float) = (shortSide / scale).roundToInt().coerceAtLeast(1)
    fun bounded(point: Offset, side: Int): Offset {
        val half = side / 2f
        return Offset(point.x.coerceIn(half, image.width - half), point.y.coerceIn(half, image.height - half))
    }
    val side = cropSide(zoom.value)
    val origin = IntOffset((center.x - side / 2f).roundToInt(), (center.y - side / 2f).roundToInt())
    val cropSize = IntSize(side, side)
    val zoomLabel = stringResource(Res.string.image_crop_zoom)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.image_crop_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(Res.string.image_crop_hint))
                Canvas(
                    Modifier.align(Alignment.CenterHorizontally).widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f)
                        .pointerInput(side) {
                            detectDragGestures { change, delta ->
                                change.consume()
                                center = bounded(center - delta * (side.toFloat() / size.width), side)
                            }
                        },
                ) {
                    drawRect(Color.White)
                    drawImage(image, origin, cropSize, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                }
                Text(zoomLabel)
                Slider(
                    state = zoom,
                    onValueChange = {
                        center = bounded(center, cropSide(it))
                        zoom.value = it
                    },
                    modifier = Modifier.semantics { contentDescription = zoomLabel },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        val bytes = try {
                            withContext(Dispatchers.Default) { image.cropJpeg(origin, cropSize) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            onFailed()
                            return@launch
                        }
                        onConfirm(bytes)
                    }
                },
            ) { Text(stringResource(Res.string.image_crop_confirm)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

private fun ImageBitmap.cropJpeg(origin: IntOffset, size: IntSize): ByteArray {
    val cropped = ImageBitmap(size.width, size.height)
    val canvas = Canvas(cropped)
    val paint = Paint().apply { color = Color.White }
    canvas.drawRect(0f, 0f, size.width.toFloat(), size.height.toFloat(), paint)
    canvas.drawImageRect(this, origin, size, IntOffset.Zero, size, paint)
    return cropped.encodeJpeg()
}
