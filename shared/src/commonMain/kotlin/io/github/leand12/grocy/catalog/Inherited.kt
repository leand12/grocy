package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.units.Conversion

/**
 * Os eventos das regras de localização (`lot_event`): onde se guarda ao comprar, e para onde vai depois de
 * aberto. [OPEN] é também o evento da validade depois de aberto.
 */
object LotEvent {
    const val PURCHASE = "purchase"
    const val OPEN = "open"
}

/**
 * Os tipos de armazenamento de uma localização (`storage_kind`, docs/modelo-de-dados.md, Armazenamento). São
 * também os eventos das regras de validade de um lote fechado (`due_event`), com [LotEvent.OPEN].
 */
object Storage {
    const val AMBIENT = "ambient"
    const val FRIDGE = "fridge"
    const val FREEZER = "freezer"

    val all = listOf(AMBIENT, FRIDGE, FREEZER)
}

/** O que a herança precisa de um produto: o pai, a categoria e o `due_kind` (NULL herda). */
data class ProductNode(val id: String, val parentId: String?, val categoryId: String?, val dueKind: String?)

/** O que a herança precisa de uma categoria: a de cima e o `due_kind` (NULL herda). */
data class CategoryNode(val id: String, val parentId: String?, val dueKind: String?)

/** De onde vem um valor, para a app mostrar "herdado de Tubérculos" ao lado do campo. */
sealed interface Origin {
    /** Do próprio produto, ou da própria categoria: uma exceção. */
    data object Own : Origin

    /** Do pai de uma variedade. */
    data class Parent(val productId: String) : Origin

    data class Category(val categoryId: String) : Origin

    /** Ninguém o define: vale o do sistema. */
    data object System : Origin
}

/** Um valor efetivo e de onde veio. */
data class Inherited<T>(val value: T, val origin: Origin)

/**
 * O catálogo visto pelas famílias e pela herança (docs/modelo-de-dados.md, Variedades e Valores herdados).
 * Corre igual no servidor e nos clientes, que o montam com o que têm: o servidor a partir da base, e os
 * clientes a partir da casa guardada.
 *
 * A cadeia de um produto é: ele, o pai (numa variedade), a categoria e as de cima, e por fim o sistema.
 * Vale o primeiro que define o valor. A cadeia de uma categoria começa nela.
 */
class CatalogTree(
    products: Collection<ProductNode>,
    categories: Collection<CategoryNode>,
    dueRules: Collection<DueRuleDto>,
    locationRules: Collection<LocationRuleDto>,
) {
    private val products = products.associateBy { it.id }
    private val categories = categories.associateBy { it.id }
    private val varieties: Map<String, List<String>> = products.filter { it.parentId != null }.groupBy({ it.parentId!! }, { it.id })

    // Os ids são UUIDs, que não se repetem entre produtos e categorias, por isso o dono é só o id.
    private val dueRules = dueRules.associateBy { (it.productId ?: it.categoryId) to it.event }
    private val locationRules = locationRules.associateBy { (it.productId ?: it.categoryId) to it.event }

    /** O topo da família: o pai, ou o próprio produto se não tiver pai. */
    fun topOf(productId: String): String = products[productId]?.parentId ?: productId

    /** As variedades de um pai; vazio num produto sem variedades. */
    fun varietiesOf(productId: String): List<String> = varieties[productId].orEmpty()

    /** O pai e as variedades da família de [productId], seja ele o pai ou uma variedade. */
    fun familyOf(productId: String): List<String> {
        val top = topOf(productId)
        return listOf(top) + varietiesOf(top)
    }

    /** Os produtos que servem a quem pede [productId]: num pai, a família inteira; numa variedade, só ela. */
    fun servedBy(productId: String): List<String> = listOf(productId) + varietiesOf(productId)

    /** A categoria de um produto: a dele, ou a do pai numa variedade. */
    fun categoryOf(productId: String): String? {
        val product = products[productId] ?: return null
        return product.categoryId ?: product.parentId?.let { products[it]?.categoryId }
    }

    /** A categoria e as de cima, até à raiz. */
    fun categoryChain(categoryId: String?): List<String> {
        val chain = mutableListOf<String>()
        var id = categoryId
        // O serviço recusa os ciclos, mas uma casa a meio de ser guardada não deve encravar aqui.
        while (id != null && id !in chain) {
            val category = categories[id] ?: break
            chain += id
            id = category.parentId
        }
        return chain
    }

    /** A categoria raiz, que agrupa a lista e a Despensa. */
    fun rootOf(categoryId: String?): String? = categoryChain(categoryId).lastOrNull()

    /** Os dias de validade de [event] num produto; o valor a NULL quer dizer "sem validade". */
    fun dueDays(productId: String, event: String): Inherited<Int?> =
        firstDefined(productOwners(productId), null) { owner -> dueRules[owner to event]?.let { Defined(it.days) } }

    /** A localização de [event] num produto; NULL é "sem localização" ao comprar e "fica onde está" ao abrir. */
    fun location(productId: String, event: String): Inherited<String?> =
        firstDefined(productOwners(productId), null) { owner -> locationRules[owner to event]?.let { Defined(it.locationId) } }

    /** O tipo de validade de um produto: `best_before` se ninguém o definir. */
    fun dueKind(productId: String): Inherited<String> = firstDefined(productOwners(productId), DEFAULT_DUE_KIND, ::dueKindOf)

    /** O mesmo para uma categoria, que herda das de cima. */
    fun categoryDueDays(categoryId: String, event: String): Inherited<Int?> =
        firstDefined(categoryOwners(categoryId), null) { owner -> dueRules[owner to event]?.let { Defined(it.days) } }

    fun categoryLocation(categoryId: String, event: String): Inherited<String?> =
        firstDefined(categoryOwners(categoryId), null) { owner -> locationRules[owner to event]?.let { Defined(it.locationId) } }

    fun categoryDueKind(categoryId: String): Inherited<String> = firstDefined(categoryOwners(categoryId), DEFAULT_DUE_KIND, ::dueKindOf)

    /**
     * O que um produto com [parentId] e [categoryId] herdaria, sem as regras dele: o formulário mostra-o
     * enquanto o campo herda, também antes de gravar. Numa variedade, a categoria é a do pai. Para uma
     * categoria, [parentId] é NULL e [categoryId] é a de cima.
     */
    fun inheritedDueDays(parentId: String?, categoryId: String?, event: String): Inherited<Int?> =
        firstDefined(inheritedOwners(parentId, categoryId), null) { owner -> dueRules[owner to event]?.let { Defined(it.days) } }

    fun inheritedLocation(parentId: String?, categoryId: String?, event: String): Inherited<String?> =
        firstDefined(inheritedOwners(parentId, categoryId), null) { owner -> locationRules[owner to event]?.let { Defined(it.locationId) } }

    fun inheritedDueKind(parentId: String?, categoryId: String?): Inherited<String> =
        firstDefined(inheritedOwners(parentId, categoryId), DEFAULT_DUE_KIND, ::dueKindOf)

    private fun inheritedOwners(parentId: String?, categoryId: String?): List<Pair<String, Origin>> = buildList {
        parentId?.let { add(it to Origin.Parent(it)) }
        categoryChain(parentId?.let { products[it]?.categoryId } ?: categoryId).forEach { add(it to Origin.Category(it)) }
    }

    /**
     * Se consumir parte de um lote fechado abre o resto da embalagem (docs/stock.md, Consumir): só com uma
     * regra de abertura efetiva, de validade ou de localização. As peras do pomar não abrem sozinhas.
     */
    fun opensOnUse(productId: String): Boolean =
        dueDays(productId, LotEvent.OPEN).origin != Origin.System || location(productId, LotEvent.OPEN).origin != Origin.System

    private fun productOwners(productId: String): List<Pair<String, Origin>> {
        val product = products[productId] ?: return emptyList()
        return buildList {
            add(productId to Origin.Own)
            product.parentId?.let { add(it to Origin.Parent(it)) }
            categoryChain(categoryOf(productId)).forEach { add(it to Origin.Category(it)) }
        }
    }

    private fun categoryOwners(categoryId: String): List<Pair<String, Origin>> =
        categoryChain(categoryId).mapIndexed { i, id -> id to if (i == 0) Origin.Own else Origin.Category(id) }

    private fun dueKindOf(owner: String): Defined<String>? = (products[owner]?.dueKind ?: categories[owner]?.dueKind)?.let { Defined(it) }

    /** Um valor definido, que pode ser NULL ("sem validade"), para o distinguir de "não define". */
    private class Defined<T>(val value: T)

    private inline fun <T> firstDefined(owners: List<Pair<String, Origin>>, fallback: T, lookup: (String) -> Defined<T>?): Inherited<T> {
        for ((owner, origin) in owners) {
            lookup(owner)?.let { return Inherited(it.value, origin) }
        }
        return Inherited(fallback, Origin.System)
    }

    companion object {
        const val DEFAULT_DUE_KIND = "best_before"
    }
}

/**
 * As conversões de uma variedade (docs/catalogo.md, Conversões): as dela e, para as unidades que ela não
 * tem, as do pai. "1 un ≈ 150 g" na Batata serve para todas as batatas.
 */
fun inheritConversions(own: Collection<Conversion>, parent: Collection<Conversion>): List<Conversion> {
    val units = own.map { it.unitId }.toSet()
    return own + parent.filter { it.unitId !in units }
}
