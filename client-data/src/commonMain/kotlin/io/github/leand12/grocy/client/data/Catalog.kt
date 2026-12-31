package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.off.OffSuggestionDto
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** O que é um código lido. */
sealed interface CodeLookup {
    data class Known(val productId: String, val barcodeId: String) : CodeLookup

    data class Unknown(val code: String) : CodeLookup
}

/** A sugestão do Open Food Facts para um código desconhecido, ou porque não veio (docs/open-food-facts.md). */
sealed interface OffLookup {
    data class Found(val suggestion: OffSuggestionDto) : OffLookup

    /** O Open Food Facts não conhece o código. */
    data object NotFound : OffLookup

    /** Esta casa desligou-o (`OPEN_FOOD_FACTS_ENABLED=false`). */
    data object Disabled : OffLookup

    /** Não respondeu. */
    data object Unavailable : OffLookup
}

/**
 * Um produto novo, com o mínimo que se pede ao ler um código (docs/fluxos.md, percurso 3); o resto
 * completa-se na web. A categoria sugere um perfil. Uma variedade pode seguir o pai.
 */
data class NewProduct(
    val name: String,
    val dimension: String,
    val dueDays: Int?,
    val categoryId: String? = null,
    val parentId: String? = null,
    val stockMode: String = "quantity",
    val profileKey: String? = null,
)

/**
 * Ler um código em casa (docs/fluxos.md, percurso 3): saber de que produto é e, se a casa não o
 * conhece, juntá-lo a um produto genérico, com a ajuda do Open Food Facts. Criar precisa de rede.
 * A imagem do Open Food Facts importa-se em [scope], que vive tanto como a app, e chega com [requestSync].
 */
class Catalog(
    private val account: Account,
    private val store: HouseStore,
    private val sync: Sync,
    private val scope: CoroutineScope,
    private val requestSync: () -> Unit,
) {

    /**
     * Com rede, pergunta ao servidor, que pode conhecer um código que o telemóvel ainda não recebeu.
     * Sem rede, ou se a rede falhar a meio, procura nos códigos guardados.
     */
    suspend fun lookup(code: String, online: Boolean): CodeLookup {
        val clean = code.trim()
        if (online) {
            try {
                val found = account.api().barcode(clean)
                if (store.load().barcodes[found.barcode.id] == null) sync.pull()
                return CodeLookup.Known(found.product.id, found.barcode.id)
            } catch (e: ApiFailure) {
                if (e.code == "barcode_not_found") return CodeLookup.Unknown(clean)
                throw e
            } catch (_: NetworkFailure) {
                // Procura-se no telemóvel, como sem rede.
            }
        }
        val barcode = store.load().barcodes.values.firstOrNull { it.code == clean }
        return if (barcode != null) CodeLookup.Known(barcode.productId, barcode.id) else CodeLookup.Unknown(clean)
    }

    suspend fun suggestion(code: String): OffLookup = try {
        OffLookup.Found(account.api().offSuggestion(code))
    } catch (e: ApiFailure) {
        when (e.code) {
            "off_product_not_found" -> OffLookup.NotFound
            "open_food_facts_disabled" -> OffLookup.Disabled
            "open_food_facts_unavailable" -> OffLookup.Unavailable
            else -> throw e
        }
    }

    /** Junta o código a um produto que já existe, com a marca e a embalagem sugeridas, e importa a imagem se se quiser. */
    suspend fun addTo(productId: String, code: String, suggestion: OffSuggestionDto?, importImage: Boolean): CodeLookup.Known {
        val product = store.load().products[productId] ?: error("Produto desconhecido: $productId")
        return addBarcode(product, code, suggestion, importImage)
    }

    /**
     * Cria um produto genérico (sem a marca, que fica no código) e o código nele. A unidade de
     * visualização sai da embalagem sugerida: 1 L mostra-se em litros, 330 ml em mililitros.
     */
    suspend fun create(product: NewProduct, code: String, suggestion: OffSuggestionDto?, importImage: Boolean): CodeLookup.Known {
        val pack = suggestion?.takeIf { it.dimension == product.dimension }?.packQty?.let(Quantity::parse)
        return addBarcode(newProduct(product, pack), code, suggestion, importImage)
    }

    /**
     * Cria um produto sem código, onde se escolhe um e ele não existe (docs/fluxos.md, Criar onde se
     * escolhe): um ingrediente, um item em texto livre. Devolve o id.
     */
    suspend fun create(product: NewProduct): String = newProduct(product, pack = null).id.also { sync.pull() }

    /** Sem embalagem, a unidade de visualização é a base: g, ml ou un. */
    private suspend fun newProduct(product: NewProduct, pack: Quantity?): ProductDto {
        val house = store.load()
        val unitCode = when (product.dimension) {
            "mass" -> if (pack != null && pack >= THOUSAND) "kg" else "g"
            "volume" -> if (pack != null && pack >= THOUSAND) "l" else "ml"
            else -> "pc"
        }
        val unit = house.units.values.firstOrNull { it.code == unitCode } ?: error("Falta a unidade do sistema '$unitCode'")
        // Como o servidor: sem pai, a sugestão da categoria ou "Definir no lote"; uma variedade sem perfil segue o pai.
        val profile = product.profileKey ?: if (product.parentId != null) null else house.tree.suggestedProfileKey(product.categoryId) ?: Profiles.MANUAL
        val storage = Profiles.get(profile ?: product.parentId?.let { house.tree.profileKey(it) })?.defaultStorage ?: Storage.AMBIENT
        return account.api().createProduct(
            ProductInput(
                name = product.name.trim(),
                profileKey = product.profileKey,
                categoryId = product.categoryId.takeIf { product.parentId == null },
                parentId = product.parentId,
                stockMode = product.stockMode,
                dimension = product.dimension,
                displayUnitId = unit.id,
                // O lembrete é o do sítio para onde o perfil manda o que se compra.
                dueRules = listOfNotNull(product.dueDays?.let { DueRuleInput(storage, it) }),
            ),
        ).product
    }

    private suspend fun addBarcode(product: ProductDto, code: String, suggestion: OffSuggestionDto?, importImage: Boolean): CodeLookup.Known {
        val api = account.api()
        // O packQty sugerido está em g ou ml: só serve a um produto da mesma dimensão.
        val packQty = suggestion?.takeIf { it.dimension == product.dimension }?.packQty
        val barcode = api.createBarcode(product.id, BarcodeInput(code.trim(), brand = suggestion?.brand, packQty = packQty))
        // O que vem a seguir (riscar, a ficha) não precisa da imagem.
        if (importImage && suggestion?.imageUrl != null) api.importOffImageLater(scope, product.id, barcode.id, requestSync)
        sync.pull()
        return CodeLookup.Known(product.id, barcode.id)
    }

    private companion object {
        val THOUSAND = Quantity.parse("1000")
    }
}

/**
 * Importa a imagem do Open Food Facts para o código, e diz se correu bem. Se falhar, o código fica na mesma:
 * importa-se depois, na web.
 */
private suspend fun Api.tryImportOffImage(productId: String, barcodeId: String): Boolean =
    try {
        importOffImage(productId, barcodeId)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Fica sem imagem.
        false
    }

/**
 * Importa a imagem do Open Food Facts sem a esperar: o servidor vai duas vezes ao Open Food Facts (o produto e a
 * imagem), e quem gravou o código não precisa dela para seguir. Corre em [scope], que vive tanto como a app, para não
 * parar quando o painel fecha; quando acaba, [requestSync] traz a foto. Até lá, o código fica sem ela.
 */
internal fun Api.importOffImageLater(scope: CoroutineScope, productId: String, barcodeId: String, requestSync: () -> Unit) {
    scope.launch { if (tryImportOffImage(productId, barcodeId)) requestSync() }
}
