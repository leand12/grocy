package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.recipes.RecipeAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeInput
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.stock.CookInput
import io.github.leand12.grocy.stock.CookResultDto
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Um item que "Pôr na lista o que falta" acrescenta; sem [qty], conta como uma embalagem. [qty] está na unidade base. */
data class MissingItem(val productId: String, val qty: Quantity?)

/** O que falta para cozinhar: o que vai para a lista, e os produtos que já estão numa (o produto e a lista). */
data class Shortfall(val add: List<MissingItem>, val listed: List<Pair<String, String>>)

/**
 * O que falta para estas porções, descontando o que há em casa e o que já está em qualquer lista,
 * mesmo no carrinho. Nunca se alteram os itens existentes. Sem quantidade, basta haver um item.
 */
fun House.shortfall(availability: RecipeAvailabilityDto): Shortfall {
    val missing = availability.ingredients.filter { !it.enough }.groupBy { it.productId }.mapValues { (_, lines) ->
        // Um produto pode aparecer em várias secções. O stock é o mesmo em todas.
        val counted = lines.filter { it.stockRule == "consume" && it.needed != null && it.inStock != null }
        val needed = counted.fold(Quantity.ZERO) { sum, line -> sum + Quantity.parse(line.needed!!) }
        counted.firstOrNull()?.let { needed - Quantity.parse(it.inStock!!) }
    }
    val live = shoppingListItems.values.filter { it.appliedBatchId == null && it.productId != null }.groupBy { it.productId }
    val add = mutableListOf<MissingItem>()
    val listed = linkedSetOf<Pair<String, String>>()
    for ((id, short) in missing) {
        val family = tree.servedBy(id)
        val items = family.flatMap { live[it].orEmpty() }
        items.forEach { item -> item.productId?.let { listed += it to item.listId } }
        if (short == null) {
            if (items.isEmpty()) add += MissingItem(id, null)
            continue
        }
        // Como no plano, só o que sobra de uma variedade pode cobrir um ingrediente genérico.
        val covered = family.fold(Quantity.ZERO) { total, member ->
            val amount = live[member].orEmpty().fold(Quantity.ZERO) { sum, item ->
                val qty = item.qty?.let(Quantity::parse) ?: products[member]?.let { onePack(it, item.barcodeId) }
                // Com o catálogo incompleto, não se duplica uma embalagem de tamanho desconhecido.
                sum + (qty ?: short)
            }
            val reserved = if (member == id) Quantity.ZERO else missing[member] ?: Quantity.ZERO
            total + maxOf(Quantity.ZERO, amount - reserved)
        }
        if (short > covered) add += MissingItem(id, short - covered)
    }
    return Shortfall(add, listed.toList())
}

/**
 * As receitas (docs/receitas.md). Não ficam no telemóvel, por isso precisam de rede; a disponibilidade
 * calcula-a o servidor, e cozinhar é uma operação de stock, que se desfaz no histórico.
 */
class Recipes(private val account: Account, private val sync: Sync, private val lists: ShoppingLists, private val store: HouseStore) {
    private val changes = MutableStateFlow(0)

    /** Sobe a cada receita escrita, arquivada ou apagada: os ecrãs que as mostram leem-nas outra vez. */
    val edits: StateFlow<Int> = changes

    /** Sem as arquivadas, a não ser com [includeArchived]. */
    suspend fun list(includeArchived: Boolean = false): List<RecipeSummaryDto> = account.api().recipes(includeArchived)

    suspend fun get(id: String): RecipeDto = account.api().recipe(id)

    /** Devolve a receita criada. */
    suspend fun create(input: RecipeInput): RecipeDto = account.api().createRecipe(input).also { changes.update { it + 1 } }

    suspend fun update(id: String, input: RecipeInput): RecipeDto = account.api().updateRecipe(id, input).also { changes.update { it + 1 } }

    /** Arquivar esconde a receita da lista; no plano, continua (docs/receitas.md). */
    suspend fun setArchived(id: String, archived: Boolean) {
        account.api().setRecipeArchived(id, archived)
        changes.update { it + 1 }
    }

    /** A fotografia da receita; sem [bytes], tira-se. Devolve o id da imagem nova, ou null. */
    suspend fun setImage(id: String, bytes: ByteArray?): String? {
        val api = account.api()
        val imageId = if (bytes == null) {
            api.deleteImage("/recipes/$id")
            null
        } else {
            api.putImage("/recipes/$id", bytes).id
        }
        changes.update { it + 1 }
        return imageId
    }

    /** Uma receita que está no plano não se apaga (`409 recipe_in_use`). */
    suspend fun delete(id: String) {
        account.api().deleteRecipe(id)
        changes.update { it + 1 }
    }

    suspend fun availability(id: String, servings: Quantity): RecipeAvailabilityDto = account.api().recipeAvailability(id, servings.toString())

    /**
     * Desconta os ingredientes escalados; a resposta diz o que o stock não tinha (docs/receitas.md, Cozinhar).
     * Com [meal], cozinha para essa refeição do plano, que fica feita (`409 meal_already_done` se já estava).
     * [choices] diz, para um ingrediente genérico (o pai), de que produto da família tirar.
     */
    suspend fun cook(id: String, servings: Quantity, meal: MealRef? = null, choices: Map<String, String> = emptyMap()): CookResultDto {
        val result = account.api().cook(id, CookInput(servings.toString(), meal?.date, meal?.slotId, choices))
        // Já está descontado: se o pull falhar, o próximo traz os lotes.
        try {
            sync.pull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        return result
    }

    /** Acrescenta os itens a [listId], como manuais. A quantidade fica escrita na unidade de visualização. */
    suspend fun putOnList(listId: String, items: List<MissingItem>) {
        val house = store.load()
        for (item in items) {
            val unitId = item.qty?.let { house.products[item.productId]?.displayUnitId }
            lists.addItem(listId, productId = item.productId, qty = item.qty?.toString(), unitId = unitId)
        }
    }
}
