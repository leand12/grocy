package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.CategoryInput
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.LocationRuleInput
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.sync.Hlc
import io.github.leand12.grocy.sync.HlcClock
import io.github.leand12.grocy.sync.PushInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** O que se cria numa casa vazia antes de a usar (docs/fluxos.md, Primeira utilização). Os nomes vêm na língua de quem a prepara. */
data class Preparation(
    val mealSlots: List<String>,
    /** O nome e o tipo de armazenamento (docs/modelo-de-dados.md, Armazenamento). */
    val locations: List<Pair<String, String>>,
    val stores: List<String>,
    val firstList: String?,
    /** A árvore das categorias, pela ordem em que se mostram (docs/fluxos.md, As categorias sugeridas). */
    val categories: List<CategorySeed> = emptyList(),
    /** Criar também os produtos das categorias (docs/fluxos.md, Os produtos básicos). */
    val basicProducts: Boolean = false,
)

/**
 * Uma categoria a criar ao preparar a casa, com os produtos básicos e as filhas. As localizações ainda
 * não existem quando se escreve a sugestão, por isso cada regra de localização diz só o tipo de
 * armazenamento do sítio, e [Sync.prepare] liga-a à primeira localização desse tipo.
 */
data class CategorySeed(
    val name: String,
    val dueRules: List<DueRuleInput> = emptyList(),
    /** O evento ([LotEvent]) e o tipo de armazenamento ([Storage]); NULL é "sem localização" ao comprar e "fica onde está" ao abrir. */
    val locationRules: List<Pair<String, String?>> = emptyList(),
    val dueKind: String? = null,
    /** O código de uma unidade do sistema ("kg"); a dimensão sugerida é a dela. */
    val displayUnit: String? = null,
    val stockMode: String? = null,
    val products: List<ProductSeed> = emptyList(),
    val children: List<CategorySeed> = emptyList(),
    /** Sugestão copiada para o produto ao criá-lo, mesmo se ainda não houver uma localização desse tipo. */
    val profileKey: String? = null,
)

/** Um produto básico, na categoria onde está escrito. As regras são só as exceções à categoria, como em [CategorySeed]. */
data class ProductSeed(
    val name: String,
    /** O código de uma unidade do sistema ("kg"); a dimensão do produto é a dela. */
    val displayUnit: String,
    val stockMode: String = "quantity",
    val dueKind: String? = null,
    val dueRules: List<DueRuleInput> = emptyList(),
    val locationRules: List<Pair<String, String?>> = emptyList(),
    /** Quanto vale uma unidade (un) na base do produto: "150" numa batata em gramas. */
    val perPiece: String? = null,
    /** Se estiver vazio, o servidor copia a sugestão de conservação da categoria mais próxima. */
    val profileKey: String? = null,
    val basicKey: String? = null,
)

/** O que o ecrã da lista mostra em baixo: "3 alterações por enviar" ou "Sincronizado às 18:42". */
data class SyncStatus(val syncing: Boolean = false, val lastPullMillis: Long? = null)

/** O push nunca leva mais do que isto de uma vez (docs/lista-de-compras.md, Push). */
private const val MAX_OPS = 500

/**
 * O push e o pull (docs/lista-de-compras.md). Um de cada vez: o [mutex] garante que um pull nunca
 * corre a meio de um push.
 */
@OptIn(ExperimentalTime::class)
class Sync(
    private val account: Account,
    private val store: HouseStore,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val mutex = Mutex()

    /** Só para o relógio: riscar um item não pode ficar à espera de um push lento. */
    private val clockMutex = Mutex()
    private val statusState = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = statusState.asStateFlow()

    private var clock: HlcClock? = null
    private var clockNode: String? = null

    /** Envia a outbox e descarrega o que mudou. É o que corre ao abrir a app, depois de cada alteração e quando a rede volta. */
    suspend fun sync(): House = running {
        pushLocked()
        pullLocked()
    }

    /** Descarrega o que mudou desde o último pull. Se o servidor já não aceita o token, a conta volta ao ecrã de entrada. */
    suspend fun pull(): House = running { pullLocked() }

    /** As refeições do dia não vêm no pull; contam como casa vazia só se também não houver nenhuma. */
    suspend fun isEmpty(house: House): Boolean = house.isEmpty && account.api().mealSlots().isEmpty()

    suspend fun prepare(preparation: Preparation): House {
        val api = account.api()
        preparation.mealSlots.forEachIndexed { i, name -> api.createNamed("/meal-slots", NamedItemInput(name, sortOrder = i)) }
        val locations = preparation.locations.mapIndexed { i, (name, storage) ->
            api.createNamed("/locations", NamedItemInput(name, sortOrder = i, storage = storage))
        }
        preparation.stores.forEachIndexed { i, name -> api.createNamed("/stores", NamedItemInput(name, sortOrder = i)) }
        preparation.firstList?.let { api.createShoppingList(it) }
        // O primeiro sítio de cada tipo, como o "sítio de um tipo" (docs/modelo-de-dados.md, Armazenamento).
        val places = locations.groupBy { it.storage }.mapValues { (_, same) -> same.first().id }
        val units = store.load().units.values.filter { it.code != null }.associateBy { it.code }
        Seeding(api, places, units, preparation.basicProducts).categories(preparation.categories, parentId = null)
        return pull()
    }

    /**
     * O carimbo de uma alteração feita agora neste telemóvel, maior do que todos os que já viu, incluindo
     * os dos outros dispositivos no field_clock das listas e dos itens.
     */
    suspend fun stamp(): String = clockMutex.withLock {
        val node = account.tokenId ?: error("Sem token não há alterações offline")
        val clock = clock.takeIf { clockNode == node } ?: HlcClock(node, now).also { fresh ->
            clock = fresh
            clockNode = node
            observe(fresh, store.load())
        }
        clock.tick().toString()
    }

    private suspend fun pushLocked() {
        while (true) {
            val ops = store.pending().take(MAX_OPS)
            if (ops.isEmpty()) return
            // As ops recusadas também saem: não voltam a ser tentadas, e o pull repõe o estado do servidor.
            authenticated { account.api().push(PushInput(ops.map { it.op })) }
            store.sent(ops.map { it.op.opId })
        }
    }

    private suspend fun pullLocked(): House {
        val house = store.load()
        val changes = authenticated { account.api().pull(house.cursor) }
        return store.applyPull(changes).also { pulled ->
            clockMutex.withLock { clock?.let { observe(it, pulled) } }
            statusState.update { it.copy(lastPullMillis = now()) }
        }
    }

    private suspend fun <T> running(block: suspend () -> T): T = mutex.withLock {
        statusState.update { it.copy(syncing = true) }
        try {
            block()
        } finally {
            statusState.update { it.copy(syncing = false) }
        }
    }

    private suspend fun <T> authenticated(block: suspend () -> T): T = try {
        block()
    } catch (e: SessionExpired) {
        account.expire()
        throw e
    }

    private fun observe(clock: HlcClock, house: House) {
        val clocks = house.shoppingLists.values.flatMap { it.fieldClock.values } + house.shoppingListItems.values.flatMap { it.fieldClock.values }
        clocks.maxOrNull()?.let { clock.observe(Hlc.parse(it)) }
    }
}

/** Cria as categorias e os produtos sugeridos (docs/fluxos.md, As categorias sugeridas) com as localizações e as unidades da casa. */
private class Seeding(
    private val api: Api,
    /** O primeiro sítio de cada tipo de armazenamento. */
    private val places: Map<String?, String>,
    /** As unidades do sistema, pelo código. */
    private val units: Map<String?, UnitDto>,
    private val withProducts: Boolean,
) {
    /** Cada categoria antes dos seus produtos e das filhas, que precisam do id dela. */
    suspend fun categories(seeds: List<CategorySeed>, parentId: String?) {
        seeds.forEachIndexed { i, seed ->
            val unit = seed.displayUnit?.let(units::getValue)
            val input = CategoryInput(
                name = seed.name,
                sortOrder = i,
                parentId = parentId,
                profileKey = seed.profileKey,
                dueKind = seed.dueKind,
                dimension = unit?.dimension,
                displayUnitId = unit?.id,
                stockMode = seed.stockMode,
                dueRules = seed.dueRules,
                locationRules = locationRules(seed.locationRules),
            )
            val id = api.createCategory(input).category.id
            if (withProducts) seed.products.forEach { product(it, id) }
            categories(seed.children, id)
        }
    }

    private suspend fun product(seed: ProductSeed, categoryId: String) {
        val unit = units.getValue(seed.displayUnit)
        val input = ProductInput(
            name = seed.name,
            categoryId = categoryId,
            profileKey = seed.profileKey,
            basicKey = seed.basicKey,
            dimension = checkNotNull(unit.dimension),
            stockMode = seed.stockMode,
            displayUnitId = unit.id,
            dueKind = seed.dueKind,
            dueRules = seed.dueRules,
            locationRules = locationRules(seed.locationRules),
        )
        val id = api.createProduct(input).product.id
        // "1 un = 150 g": a conversão fica na unidade base das contagens (docs/catalogo.md, Conversões).
        seed.perPiece?.let { api.putConversion(id, units.getValue(PIECE).id, ProductUnitInput(unitQty = "1", baseQty = it)) }
    }

    /** Sem nenhum sítio desse tipo, a regra fica de fora, e herda-se. */
    private fun locationRules(rules: List<Pair<String, String?>>): List<LocationRuleInput> = rules.mapNotNull { (event, storage) ->
        if (storage == null) LocationRuleInput(event, null) else places[storage]?.let { LocationRuleInput(event, it) }
    }

    private companion object {
        const val PIECE = "pc"
    }
}
