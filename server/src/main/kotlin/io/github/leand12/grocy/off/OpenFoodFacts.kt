package io.github.leand12.grocy.off

import io.github.leand12.grocy.images.ImageService
import io.github.leand12.grocy.units.Quantity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.ExecutionException
import java.util.concurrent.Flow
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** O que o Open Food Facts sabe de um código. `packQty` está na unidade base de `dimension` (g ou ml). */
data class OffProduct(
    val code: String,
    val name: String?,
    val brand: String?,
    val quantity: String?,
    val dimension: String?,
    val packQty: Quantity?,
    val imageUrl: String?,
)

/** O Open Food Facts não respondeu, ou respondeu com um erro. */
class OffUnavailableException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * A base de dados pública de produtos. Atrás desta interface, os testes usam uma versão falsa e não
 * vão à rede. As operações bloqueiam.
 */
interface OpenFoodFacts {
    /** O produto com este código, ou null se o Open Food Facts não o conhecer. */
    fun product(code: String): OffProduct?

    /** O ficheiro de uma imagem do Open Food Facts, até ao limite das imagens. */
    fun image(url: String): ByteArray
}

/**
 * Pedidos HTTP à API v2, com o HttpClient do próprio Java. Cada pedido tem [deadline] para tudo, dos cabeçalhos ao fim
 * do corpo (docs/open-food-facts.md, Pedidos).
 */
class HttpOpenFoodFacts(
    private val baseUrl: String,
    private val deadline: Duration = DEADLINE,
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(TIMEOUT)
        .followRedirects(HttpClient.Redirect.NEVER)
        .build(),
) : OpenFoodFacts {

    override fun product(code: String): OffProduct? {
        val url = "${baseUrl.trimEnd('/')}/api/v2/product/${URLEncoder.encode(code, Charsets.UTF_8)}.json?fields=$FIELDS"
        val response = send(URI(url), HttpResponse.BodyHandlers.ofString())
        return when (response.statusCode()) {
            200 -> parseProduct(code, response.body())
            404 -> null
            else -> throw OffUnavailableException("O Open Food Facts respondeu ${response.statusCode()}")
        }
    }

    /** Só descarrega de *.openfoodfacts.org, por HTTPS: o endereço vem de uma resposta, e não do utilizador. */
    override fun image(url: String): ByteArray {
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host.orEmpty()
        if (uri?.scheme != "https" || !(host == IMAGE_HOST || host.endsWith(".$IMAGE_HOST"))) {
            throw OffUnavailableException("Imagem fora do Open Food Facts: $url")
        }
        // Um byte a mais do que o limite chega para a validação da imagem a recusar.
        return download(uri, ImageService.MAX_BYTES + 1)
    }

    /** O corpo de [uri], até [limit] bytes: com mais, pára de ler e fica com os primeiros. Só um 200 serve. */
    internal fun download(uri: URI, limit: Int): ByteArray {
        val response = send(uri) { info -> if (info.statusCode() == 200) LimitedBytes(limit) else HttpResponse.BodySubscribers.replacing(ByteArray(0)) }
        if (response.statusCode() != 200) throw OffUnavailableException("O Open Food Facts respondeu ${response.statusCode()} à imagem")
        return response.body()
    }

    /**
     * O `timeout` do pedido só conta até aos cabeçalhos: um servidor que os manda e depois deixa de enviar o corpo
     * deixava o pedido pendurado sem fim, como já fez o servidor das imagens. Por isso, o pedido inteiro tem [deadline],
     * e, passado esse tempo, cancela-se.
     */
    private fun <T> send(uri: URI, handler: HttpResponse.BodyHandler<T>): HttpResponse<T> {
        val request = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("User-Agent", USER_AGENT).GET().build()
        val response = client.sendAsync(request, handler)
        return try {
            response.get(deadline.toMillis(), TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            response.cancel(true)
            throw OffUnavailableException("O Open Food Facts não acabou de responder em ${deadline.toSeconds()} s", e)
        } catch (e: ExecutionException) {
            throw OffUnavailableException("O Open Food Facts não respondeu", e.cause)
        } catch (e: InterruptedException) {
            response.cancel(true)
            throw e
        }
    }

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(5)

        /** Chega para os 2 MB de uma imagem numa ligação lenta; a resposta da API é muito menor. */
        val DEADLINE: Duration = Duration.ofSeconds(20)
        const val IMAGE_HOST = "openfoodfacts.org"

        /** O Open Food Facts pede um User-Agent que identifique a app. */
        const val USER_AGENT = "leand12-grocy/1.0 (+https://github.com/leand12/grocy)"
        const val FIELDS = "product_name,product_name_pt,product_name_en,brands,quantity,product_quantity,product_quantity_unit,image_front_url,image_url"
    }
}

/** Junta o corpo até [limit] bytes; ao chegar lá, deixa de ler e fica com o que tem. */
private class LimitedBytes(private val limit: Int) : HttpResponse.BodySubscriber<ByteArray> {
    private val result = CompletableFuture<ByteArray>()
    private val bytes = ByteArrayOutputStream()
    private lateinit var subscription: Flow.Subscription

    override fun getBody(): CompletionStage<ByteArray> = result

    override fun onSubscribe(subscription: Flow.Subscription) {
        this.subscription = subscription
        subscription.request(Long.MAX_VALUE)
    }

    override fun onNext(item: List<ByteBuffer>) {
        if (result.isDone) return
        for (buffer in item) {
            val chunk = ByteArray(minOf(buffer.remaining(), limit - bytes.size()))
            buffer.get(chunk)
            bytes.write(chunk)
        }
        if (bytes.size() >= limit) {
            subscription.cancel()
            result.complete(bytes.toByteArray())
        }
    }

    override fun onError(throwable: Throwable) {
        result.completeExceptionally(throwable)
    }

    override fun onComplete() {
        result.complete(bytes.toByteArray())
    }
}

private val json = Json { ignoreUnknownKeys = true }

/**
 * Lê a resposta da API v2. O conteúdo da embalagem só se aproveita se vier em g ou ml, que são as
 * unidades base; os números leem-se como texto decimal, sem passar por vírgula flutuante.
 */
internal fun parseProduct(code: String, body: String): OffProduct? {
    val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
    if ((root["status"] as? JsonPrimitive)?.intOrNull != 1) return null
    val product = root["product"] as? JsonObject ?: return null
    fun text(key: String) = (product[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.ifEmpty { null }

    val dimension = when (text("product_quantity_unit")?.lowercase()) {
        "g" -> "mass"
        "ml" -> "volume"
        else -> null
    }
    val packQty = (product["product_quantity"] as? JsonPrimitive)?.content
        ?.let { runCatching { Quantity.parse(it) }.getOrNull() }
        ?.takeIf { it > Quantity.ZERO && dimension != null }
    return OffProduct(
        code = code,
        // Português, senão inglês, senão a língua principal do produto
        name = text("product_name_pt") ?: text("product_name_en") ?: text("product_name"),
        brand = text("brands")?.substringBefore(',')?.trim()?.ifEmpty { null },
        quantity = text("quantity"),
        dimension = dimension?.takeIf { packQty != null },
        packQty = packQty,
        imageUrl = text("image_front_url") ?: text("image_url"),
    )
}
