package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.NamedItemInput

/** O que se cria numa casa vazia antes de a usar (docs/fluxos.md, Primeira utilização). Os nomes vêm na língua de quem a prepara. */
data class Preparation(
    val mealSlots: List<String>,
    val locations: List<String>,
    val stores: List<String>,
    val firstList: String?,
)

/** Os pulls (docs/lista-de-compras.md, Pull). O push e a outbox entram com a lista de compras. */
class Sync(private val account: Account, private val store: HouseStore) {

    /** Descarrega o que mudou desde o último pull. Se o servidor já não aceita o token, a conta volta ao ecrã de entrada. */
    suspend fun pull(): House {
        val house = store.load()
        val changes = try {
            account.api().pull(house.cursor)
        } catch (e: SessionExpired) {
            account.expire()
            throw e
        }
        return store.applyPull(changes)
    }

    /** As refeições do dia não vêm no pull; contam como casa vazia só se também não houver nenhuma. */
    suspend fun isEmpty(house: House): Boolean = house.isEmpty && account.api().mealSlots().isEmpty()

    suspend fun prepare(preparation: Preparation): House {
        val api = account.api()
        preparation.mealSlots.forEachIndexed { i, name -> api.createNamed("/meal-slots", NamedItemInput(name, sortOrder = i)) }
        preparation.locations.forEachIndexed { i, name -> api.createNamed("/locations", NamedItemInput(name, sortOrder = i)) }
        preparation.stores.forEachIndexed { i, name -> api.createNamed("/stores", NamedItemInput(name, sortOrder = i)) }
        preparation.firstList?.let { api.createShoppingList(it) }
        return pull()
    }
}
