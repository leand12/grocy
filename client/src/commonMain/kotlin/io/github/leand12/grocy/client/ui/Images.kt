package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.ImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.PlatformContext
import coil3.request.crossfade
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.shownImages
import io.github.leand12.grocy.client.resources.ic_image
import io.github.leand12.grocy.client.resources.ic_photo_camera
import io.github.leand12.grocy.client.resources.image_photo
import io.github.leand12.grocy.client.resources.image_pick
import io.github.leand12.grocy.client.resources.image_remove
import io.github.leand12.grocy.client.resources.product_image
import io.github.leand12.grocy.client.resources.Res
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
 * das listas ficarem alinhadas. Uma embalagem mostra-se inteira com [ContentScale.Fit]. Com [peek], vê-se em grande
 * enquanto se segura, com o [name] por título (ver [PeekableImage]).
 */
@Composable
fun Thumb(
    imageId: String?,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    contentScale: ContentScale = ContentScale.Crop,
    peek: Boolean = false,
) = PeekableImage(imageId?.takeIf { peek }, name) { peek ->
    Box(
        modifier.size(size).clip(RoundedCornerShape(size / 5)).background(MaterialTheme.colorScheme.surfaceContainerHighest).then(peek),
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

/**
 * Uma miniatura com um ícone em vez de imagem: um item em texto livre, que ainda não tem produto, ou, a verde, para não
 * se confundir com um produto, uma categoria raiz ou uma loja.
 */
@Composable
fun IconThumb(
    icon: DrawableResource,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size / 5)).background(container),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(size * 0.55f), tint = content) }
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
 * (no Android) e removê-la. O recorte confirmado e a remoção gravam à parte do "Guardar" do formulário; enquanto gravam
 * ([busy]), a roda fica por cima da imagem.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageField(
    imageId: String?,
    enabled: Boolean,
    onPicked: (ByteArray) -> Unit,
    onRemove: () -> Unit,
    onFailed: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
) {
    var pending by remember { mutableStateOf<ImageBitmap?>(null) }
    // O [busy] é o do formulário todo: a roda só aparece se foi a imagem que mandou o pedido.
    var sent by rememberTapped<Unit>(busy)
    val picker = rememberImagePicker({ pending = it }, onFailed)
    pending?.let { image ->
        key(image) {
            ImageCropDialog(
                image = image,
                onConfirm = {
                    pending = null
                    sent = Unit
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
                PeekableImage(imageId, stringResource(Res.string.product_image)) { peek -> RemoteImage(imageId, Modifier.fillMaxSize().then(peek)) }
            }
            if (busy && sent != null) CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
        }
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(picker::pick, enabled = enabled && !busy) { Text(stringResource(Res.string.image_pick)) }
            if (picker.canTakePhoto) {
                OutlinedButton(picker::takePhoto, enabled = enabled && !busy) {
                    Icon(painterResource(Res.drawable.ic_photo_camera), null)
                    Text(stringResource(Res.string.image_photo), Modifier.padding(start = 8.dp))
                }
            }
            if (imageId != null) {
                TextButton({
                    sent = Unit
                    onRemove()
                }, enabled = enabled && !busy) { Text(stringResource(Res.string.image_remove), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

/**
 * Uma imagem que se vê em grande enquanto se segura, como as fotografias de perfil do Instagram, e que volta ao normal
 * ao largar (docs/clientes.md, Imagens). [content] recebe o modificador que a abre. Só se usa onde a imagem não é um
 * botão: numa linha de uma lista, segurar disputava o toque que abre o produto. Sem [imageId], não abre nada.
 */
@Composable
fun PeekableImage(imageId: String?, title: String, content: @Composable (peek: Modifier) -> Unit) {
    if (imageId == null) return content(Modifier)
    var peeking by remember(imageId) { mutableStateOf(false) }
    // A vista grande fica dentro de uma caixa com a imagem: solta, contava como mais um filho de quem mostra a imagem, e
    // numa linha com espaço entre os filhos a imagem pequena andava para o lado enquanto se segurava.
    Box(propagateMinConstraints = true) {
        content(Modifier.holdToPeek { peeking = it })
        if (peeking) ImagePeek(imageId, title)
    }
}

/**
 * Segurar mostra e largar esconde. Um toque curto e o arrastar para rolar a lista não abrem nada: só um toque longo,
 * parado. O resto desse gesto fica com a imagem, mesmo com a vista grande por cima.
 */
private fun Modifier.holdToPeek(peek: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
        held.consume()
        peek(true)
        try {
            do {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        } finally {
            peek(false)
        }
    }
}

/**
 * A vista grande, por cima de tudo, também dos painéis: escurece o resto e mostra a imagem inteira com o [title]. Não
 * recebe toques, para o largar chegar a quem a abriu.
 */
@Composable
private fun ImagePeek(imageId: String, title: String) {
    Popup(alignment = Alignment.Center, properties = PopupProperties(focusable = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                RemoteImage(
                    imageId,
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
            }
        }
    }
}
