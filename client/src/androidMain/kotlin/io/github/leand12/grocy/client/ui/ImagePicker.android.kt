package io.github.leand12.grocy.client.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

/**
 * A galeria é o seletor de fotografias do sistema, que não pede permissões. A câmara é a app da câmara,
 * que escreve a fotografia num ficheiro da cache; como a app declara a permissão da câmara (para ler
 * códigos), o Android só a deixa abrir com a permissão dada.
 */
@Composable
actual fun rememberImagePicker(onPicked: (ImageBitmap) -> Unit, onFailed: () -> Unit): ImagePicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val failed by rememberUpdatedState(onFailed)
    // Sobrevive à atividade ser recriada enquanto a câmara está aberta.
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }

    val handle = { uri: Uri ->
        scope.launch {
            val image = try {
                withContext(Dispatchers.IO) { shrink(context, uri) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (image == null) failed() else picked(image)
        }
        Unit
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(handle) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) photo?.let(handle) }
    val openCamera = {
        val uri = newPhoto(context)
        photo = uri
        camera.launch(uri)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) openCamera() }

    return remember(gallery, camera, permission) {
        object : ImagePicker {
            override val canTakePhoto = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

            override fun pick() = gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

            override fun takePhoto() {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    openCamera()
                } else {
                    permission.launch(Manifest.permission.CAMERA)
                }
            }
        }
    }
}

/** Um ficheiro novo para a câmara escrever, na pasta que o FileProvider partilha (res/xml/image_paths.xml). */
private fun newPhoto(context: Context): Uri {
    val folder = File(context.cacheDir, "photos").apply { mkdirs() }
    // Só fica a última: as anteriores já foram enviadas ou abandonadas.
    folder.listFiles()?.forEach { it.delete() }
    val file = File(folder, "foto-${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.images", file)
}

/**
 * Lê a imagem, direita como foi tirada, e reduz o lado maior a [IMAGE_MAX_SIDE]. Primeiro descodifica
 * por potências de 2, para não ter a fotografia inteira em memória, e depois acerta o tamanho.
 */
private fun shrink(context: Context, uri: Uri): ImageBitmap {
    val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // O ImageDecoder aplica a orientação do EXIF.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        // No Android 8, sem ImageDecoder: a orientação do EXIF perde-se.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight) }
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) } ?: error("Imagem ilegível")
    }
    val scale = minOf(1.0, IMAGE_MAX_SIDE.toDouble() / maxOf(decoded.width, decoded.height))
    val bitmap = if (scale < 1.0) {
        Bitmap.createScaledBitmap(decoded, (decoded.width * scale).roundToInt().coerceAtLeast(1), (decoded.height * scale).roundToInt().coerceAtLeast(1), true)
    } else {
        decoded
    }
    return bitmap.asImageBitmap()
}

internal actual fun ImageBitmap.encodeJpeg(): ByteArray = ByteArrayOutputStream().use { out ->
    check(asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, IMAGE_QUALITY, out))
    out.toByteArray()
}

/** A maior potência de 2 que ainda deixa o lado maior com pelo menos [IMAGE_MAX_SIDE] px. */
private fun sampleSize(width: Int, height: Int): Int {
    var sample = 1
    while (maxOf(width, height) / (sample * 2) >= IMAGE_MAX_SIDE) sample *= 2
    return sample
}
