package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.AsyncImage
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.shownImages
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_image
import io.github.leand12.grocy.client.resources.ic_photo_camera
import io.github.leand12.grocy.client.resources.image_photo
import io.github.leand12.grocy.client.resources.image_pick
import io.github.leand12.grocy.client.resources.image_remove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * O Coil das imagens da casa (docs/imagens.md), com o cliente HTTP da conta, que leva o token. No
 * telemóvel, a cache em disco guarda as que já se viram, e servem sem rede; na web, é o browser que as
 * guarda, pelo `Cache-Control` do servidor.
 */
fun imageLoader(context: PlatformContext, account: Account): ImageLoader = ImageLoader.Builder(context)
    .components { add(KtorNetworkFetcherFactory(account.imageHttp)) }
    .crossfade(true)
    .build()

/** A imagem mostrada de cada produto, calculada de uma vez sempre que a casa muda, para as listas. */
class ProductImages(store: HouseStore, scope: CoroutineScope) {
    val byProduct: StateFlow<Map<String, String>> = store.house.map { it?.shownImages().orEmpty() }.stateIn(scope, SharingStarted.Eagerly, emptyMap())
}

/**
 * Uma miniatura quadrada: a imagem [imageId] ou, sem ela, a primeira letra de [name], para as linhas
 * das listas ficarem alinhadas. Uma embalagem mostra-se inteira com [ContentScale.Fit].
 */
@Composable
fun Thumb(imageId: String?, name: String, modifier: Modifier = Modifier, size: Dp = 40.dp, contentScale: ContentScale = ContentScale.Crop) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size / 5)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (imageId == null) {
            val style = if (size >= 64.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium
            Text(name.take(1).uppercase(), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            RemoteImage(imageId, Modifier.size(size), contentScale)
        }
    }
}

/** Uma miniatura com um ícone em vez de imagem: um item em texto livre, que ainda não tem produto. */
@Composable
fun IconThumb(icon: DrawableResource, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size / 5)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(size * 0.55f), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** A miniatura de um produto, com a imagem mostrada dele (docs/modelo-de-dados.md, Produtos). */
@Composable
fun ProductThumb(productId: String?, name: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val images by koinInject<ProductImages>().byProduct.collectAsStateWithLifecycle()
    Thumb(productId?.let { images[it] }, name, modifier, size)
}

/** Uma imagem da casa, pelo id. Enquanto não chega, ou se falhar, fica o fundo de quem a mostra. */
@Composable
fun RemoteImage(imageId: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val account = koinInject<Account>()
    AsyncImage(model = account.imageUrl(imageId), contentDescription = null, modifier = modifier, contentScale = contentScale)
}

/**
 * A imagem de um registo num formulário: a atual e os botões para escolher outra, tirar uma fotografia
 * (no Android) e removê-la. O recorte confirmado e a remoção gravam à parte do "Guardar" do formulário.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageField(imageId: String?, enabled: Boolean, onPicked: (ByteArray) -> Unit, onRemove: () -> Unit, onFailed: () -> Unit, modifier: Modifier = Modifier) {
    var pending by remember { mutableStateOf<ImageBitmap?>(null) }
    val picker = rememberImagePicker({ pending = it }, onFailed)
    pending?.let { image ->
        key(image) {
            ImageCropDialog(
                image = image,
                onConfirm = {
                    pending = null
                    onPicked(it)
                },
                onDismiss = { pending = null },
                onFailed = {
                    pending = null
                    onFailed()
                },
            )
        }
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (imageId == null) {
                Icon(painterResource(Res.drawable.ic_image), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                RemoteImage(imageId, Modifier.fillMaxSize())
            }
        }
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(picker::pick, enabled = enabled) { Text(stringResource(Res.string.image_pick)) }
            if (picker.canTakePhoto) {
                OutlinedButton(picker::takePhoto, enabled = enabled) {
                    Icon(painterResource(Res.drawable.ic_photo_camera), null)
                    Text(stringResource(Res.string.image_photo), Modifier.padding(start = 8.dp))
                }
            }
            if (imageId != null) {
                TextButton(onRemove, enabled = enabled) { Text(stringResource(Res.string.image_remove), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
