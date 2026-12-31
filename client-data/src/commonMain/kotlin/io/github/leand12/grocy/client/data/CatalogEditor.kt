package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.CategoryInput
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.catalog.UnitInput
import kotlinx.coroutines.CoroutineScope

/**
 * As listas com nome do catálogo, pelo caminho da API. As refeições do dia e as categorias das receitas não vêm no
 * pull ([fromApi]): leem-se da API, com rede.
 */
enum class NamedKind(val path: String, val fromApi: Boolean = false) {
    Category("/categories"),
    Store("/stores"),
    MealSlot("/meal-slots", fromApi = true),
    RecipeCategory("/recipe-categories", fromApi = true),
}

/**
 * Editar o catálogo (docs/catalogo.md): produtos, códigos, conversões, unidades e as listas com nome.
 * Vai à API, por isso precisa de rede, e um pull traz o resultado. A imagem do Open Food Facts de um código novo
 * importa-se em [scope], que vive tanto como a app, e chega com [requestSync].
 */
class CatalogEditor(
    private val account: Account,
    private val sync: Sync,
    private val store: HouseStore,
    private val scope: CoroutineScope,
    private val requestSync: () -> Unit,
) {

    /** Devolve o id do produto novo. */
    suspend fun createProduct(input: ProductInput): String = write { it.createProduct(input).product.id }

    suspend fun updateProduct(id: String, input: ProductInput) = write { it.updateProduct(id, input) }

    suspend fun setArchived(id: String, archived: Boolean) = write { it.setProductArchived(id, archived) }

    suspend fun deleteProduct(id: String) = write { it.deleteProduct(id) }

    /**
     * Sem [barcodeId], cria um código novo e, com [importImage], importa-lhe a imagem do Open Food Facts, sem a esperar
     * (docs/open-food-facts.md, No formulário do produto).
     */
    suspend fun saveBarcode(productId: String, barcodeId: String?, input: BarcodeInput, importImage: Boolean = false) = write { api ->
        if (barcodeId != null) {
            api.updateBarcode(productId, barcodeId, input)
        } else {
            val barcode = api.createBarcode(productId, input)
            if (importImage) api.importOffImageLater(scope, productId, barcode.id, requestSync)
        }
    }

    suspend fun deleteBarcode(productId: String, barcodeId: String) = write { it.deleteBarcode(productId, barcodeId) }

    suspend fun saveConversion(productId: String, unitId: String, input: ProductUnitInput) = write { it.putConversion(productId, unitId, input) }

    suspend fun deleteConversion(productId: String, unitId: String) = write { it.deleteConversion(productId, unitId) }

    /**
     * A imagem do produto, para os que não têm código (a fruta), ou, com [barcodeId], a da embalagem
     * (docs/imagens.md). [bytes] já vem reduzido; sem ele, tira-se a imagem.
     */
    suspend fun setImage(productId: String, barcodeId: String?, bytes: ByteArray?) {
        val path = if (barcodeId == null) "/products/$productId" else "/products/$productId/barcodes/$barcodeId"
        write { api -> if (bytes == null) api.deleteImage(path) else api.putImage(path, bytes) }
    }

    /** Sem [id], cria uma unidade da casa. */
    suspend fun saveUnit(id: String?, input: UnitInput) = write { if (id == null) it.createUnit(input) else it.updateUnit(id, input) }

    suspend fun deleteUnit(id: String) = write { it.deleteUnit(id) }

    /** Uma lista que não vem no pull ([NamedKind.fromApi]), pela ordem dela. */
    suspend fun fetchNamed(kind: NamedKind): List<NamedItemDto> =
        account.api().namedList(kind.path).sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))

    /**
     * Cria uma loja no fim da lista e devolve o id, para ficar escolhida onde se criou, no Editar de um
     * lote (docs/fluxos.md, Criar onde se escolhe).
     */
    suspend fun createStore(name: String): String {
        val order = store.house.value?.stores?.size ?: 0
        return write { it.createNamed(NamedKind.Store.path, NamedItemInput(name.trim(), order)) }.id
    }

    /** Sem [id], cria; um item novo vai para o fim da lista ([sortOrder]). */
    suspend fun saveNamed(kind: NamedKind, id: String?, input: NamedItemInput) {
        write { api ->
            when {
                kind == NamedKind.Category -> saveCategory(api, id, input)
                id == null -> api.createNamed(kind.path, input)
                else -> api.updateNamed(kind.path, id, input)
            }
        }
    }

    /** Uma categoria inteira (docs/catalogo.md, Categorias); sem [id], cria. Devolve o id. */
    suspend fun saveCategory(id: String?, input: CategoryInput): String =
        write { api -> if (id == null) api.createCategory(input) else api.updateCategory(id, input) }.id

    suspend fun deleteNamed(kind: NamedKind, id: String) = write { it.deleteNamed(kind.path, id) }

    /** Grava a ordem de [items]: cada um fica com a sua posição, e só se grava o que mudou. */
    suspend fun reorder(kind: NamedKind, items: List<NamedItemDto>) = write { api ->
        items.forEachIndexed { position, item ->
            if (item.sortOrder == position) return@forEachIndexed
            val input = NamedItemInput(item.name, position)
            if (kind == NamedKind.Category) saveCategory(api, item.id, input) else api.updateNamed(kind.path, item.id, input)
        }
    }

    /**
     * Uma categoria é gravada inteira (docs/catalogo.md, Categorias). Mudar só o nome ou a ordem mantém a
     * categoria de cima e as sugestões que ela já tem.
     */
    private suspend fun saveCategory(api: Api, id: String?, input: NamedItemInput) {
        val house = store.load()
        val current = id?.let { house.categories[it] }
        val category = CategoryInput(
            name = input.name,
            sortOrder = input.sortOrder,
            parentId = current?.parentId,
            profileKey = current?.profileKey,
            dimension = current?.dimension,
            displayUnitId = current?.displayUnitId,
            stockMode = current?.stockMode,
        )
        if (id == null) api.createCategory(category) else api.updateCategory(id, category)
    }

    private suspend fun <T> write(block: suspend (Api) -> T): T = block(account.api()).also { sync.pull() }
}
