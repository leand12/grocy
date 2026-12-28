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

/** Um produto sem pai tem sempre perfil. Uma variedade sem perfil segue o do pai, e as regras dele. */
data class ProductNode(
    val id: String,
    val parentId: String?,
    val categoryId: String?,
    val profileKey: String? = null,
    val basicKey: String? = null,
)

/** A categoria sugere um perfil apenas quando se cria um alimento de raiz. */
data class CategoryNode(val id: String, val parentId: String?, val profileKey: String? = null)

/** De onde vem um valor, para a app mostrar "herdado de Batata" ao lado do campo. */
sealed interface Origin {
    /** Do próprio produto: uma exceção. */
    data object Own : Origin

    /** Do pai de uma variedade. */
    data class Parent(val productId: String) : Origin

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
 * As regras são dos produtos. Uma variedade sem perfil próprio procura também as do pai; as categorias só
 * sugerem o perfil de um produto novo.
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

    private val dueRules = dueRules.associateBy { it.productId to it.event }
    private val locationRules = locationRules.associateBy { it.productId to it.event }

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

    /** A sugestão da categoria mais próxima, para copiar ao criar um alimento de raiz. */
    fun suggestedProfileKey(categoryId: String?): String? =
        categoryChain(categoryId).firstNotNullOfOrNull { categories[it]?.profileKey }

    /** O perfil do código, do produto ou, numa variedade que o segue, do pai. NULL só num produto que não existe. */
    fun profileKey(productId: String, barcodeProfileKey: String? = null): String? =
        barcodeProfileKey ?: products[productId]?.profileKey ?: products[topOf(productId)]?.profileKey

    private fun ownBasic(owner: String): BasicFood? {
        val product = products[owner] ?: return null
        return BasicFood.find(product.basicKey)?.takeIf { it.profileKey == product.profileKey }
    }

    fun basicFood(productId: String, barcodeProfileKey: String? = null): BasicFood? =
        productOwners(productId, barcodeProfileKey).firstNotNullOfOrNull { (owner, _) -> ownBasic(owner) }

    // Uma regra com dias NULL desliga explicitamente o aviso, mesmo num básico.
    private fun daysOf(owner: String, event: String): Defined<Int?>? =
        dueRules[owner to event]?.let { Defined(it.days) }
            ?: ownBasic(owner)?.takeUnless { it.optional }?.suggestedDays(event)?.let { Defined(it) }

    /** Dias do lembrete de [event]. Um perfil da embalagem substitui todas as sugestões do alimento. */
    fun dueDays(productId: String, event: String, barcodeProfileKey: String? = null): Inherited<Int?> =
        firstDefined(productOwners(productId, barcodeProfileKey), null) { owner -> daysOf(owner, event) }

    /** A localização preferida para [event]. Sem preferência continua a valer o tipo de armazenamento do perfil. */
    fun location(productId: String, event: String, barcodeProfileKey: String? = null): Inherited<String?> =
        firstDefined(productOwners(productId, barcodeProfileKey), null) { owner -> locationRules[owner to event]?.let { Defined(it.locationId) } }

    /**
     * O que uma variedade de [parentId] herdaria, sem as regras dela: o formulário mostra-o enquanto o campo
     * herda, também antes de gravar. Sem pai não há de onde herdar.
     */
    fun inheritedDueDays(parentId: String?, event: String): Inherited<Int?> =
        firstDefined(inheritedOwners(parentId), null) { owner -> daysOf(owner, event) }

    fun inheritedLocation(parentId: String?, event: String): Inherited<String?> =
        firstDefined(inheritedOwners(parentId), null) { owner -> locationRules[owner to event]?.let { Defined(it.locationId) } }

    private fun inheritedOwners(parentId: String?): List<Pair<String, Origin>> = listOfNotNull(parentId?.let { it to Origin.Parent(it) })

    private fun productOwners(productId: String, barcodeProfileKey: String? = null): List<Pair<String, Origin>> {
        if (barcodeProfileKey != null) return emptyList()
        val product = products[productId] ?: return emptyList()
        return buildList {
            add(productId to Origin.Own)
            if (product.profileKey == null) addAll(inheritedOwners(product.parentId))
        }
    }

    /** Um valor definido pode ser NULL, por exemplo para desligar um lembrete herdado. */
    private class Defined<T>(val value: T)

    private inline fun <T> firstDefined(owners: List<Pair<String, Origin>>, fallback: T, lookup: (String) -> Defined<T>?): Inherited<T> {
        for ((owner, origin) in owners) {
            lookup(owner)?.let { return Inherited(it.value, origin) }
        }
        return Inherited(fallback, Origin.System)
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
