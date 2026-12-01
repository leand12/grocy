package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.recipes.RecipeAvailabilityDto
import io.github.leand12.grocy.recipes.RecipeDto
import io.github.leand12.grocy.recipes.RecipeSummaryDto
import io.github.leand12.grocy.stock.CookInput
import io.github.leand12.grocy.stock.CookResultDto
import io.github.leand12.grocy.units.Quantity
import kotlinx.coroutines.CancellationException

/** Um item que "Pôr na lista o que falta" acrescenta; sem [qty], conta como uma embalagem. [qty] está na unidade base. */
data class MissingItem(val productId: String, val qty: Quantity?)

/** O que falta para cozinhar: o que vai para a lista, e os produtos que já estão numa (o produto e a lista). */
data class Shortfall(val add: List<MissingItem>, val listed: List<Pair<String, String>>)

/**
 * "Pôr na lista o que falta" (docs/fluxos.md, percurso 5): um item por produto que não chega, com o que
 * falta para estas porções. "Só ver se há", q.b. e os produtos por presença vão sem quantidade. Um
 * produto que já está numa lista fica onde está.
 */
fun House.shortfall(availability: RecipeAvailabilityDto): Shortfall {
    val live = shoppingListItems.values.filter { it.appliedBatchId == null }
    val add = mutableListOf<MissingItem>()
    val listed = mutableListOf<Pair<String, String>>()
    for ((productId, lines) in availability.ingredients.filter { !it.enough }.groupBy { it.productId }) {
        val onList = live.firstOrNull { it.productId == productId }
        if (onList != null) {
            listed += productId to onList.listId
            continue
        }
        // As linhas que descontam, do mesmo produto, somam-se, como no servidor.
        val counted = lines.filter { it.stockRule == "consume" && it.needed != null && it.inStock != null }
        val needed = counted.fold(Quantity.ZERO) { sum, line -> sum + Quantity.parse(line.needed!!) }
        val short = counted.firstOrNull()?.let { needed - Quantity.parse(it.inStock!!) }?.takeIf { it > Quantity.ZERO }
        add += MissingItem(productId, short)
    }
    return Shortfall(add, listed)
}

/**
 * As receitas (docs/receitas.md). Não ficam no telemóvel, por isso precisam de rede; a disponibilidade
 * calcula-a o servidor, e cozinhar é uma operação de stock, que se desfaz no histórico.
 */
class Recipes(private val account: Account, private val sync: Sync, private val lists: ShoppingLists, private val store: HouseStore) {

    suspend fun list(): List<RecipeSummaryDto> = account.api().recipes(includeArchived = false)

    suspend fun get(id: String): RecipeDto = account.api().recipe(id)

    suspend fun availability(id: String, servings: Quantity): RecipeAvailabilityDto = account.api().recipeAvailability(id, servings.toString())

    /** Desconta os ingredientes escalados; a resposta diz o que o stock não tinha (docs/receitas.md, Cozinhar). */
    suspend fun cook(id: String, servings: Quantity): CookResultDto {
        val result = account.api().cook(id, CookInput(servings.toString()))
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
