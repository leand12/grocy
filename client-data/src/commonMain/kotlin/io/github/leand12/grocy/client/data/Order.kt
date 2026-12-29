package io.github.leand12.grocy.client.data

/**
 * A ordem por guardar do modo Reordenar (docs/clientes.md, Catálogo): os itens pela ordem de [ids]. O que não está lá
 * (um item que chegou num pull a meio) fica no fim, pela ordem que tinha; sem [ids], fica tudo como está.
 */
fun <T> List<T>.inOrder(ids: List<String>?, id: (T) -> String): List<T> {
    if (ids == null) return this
    val position = ids.withIndex().associate { (i, it) -> it to i }
    return sortedBy { position[id(it)] ?: Int.MAX_VALUE }
}

/** Se a ordem de [ids] muda alguma coisa nestes itens: mexer e voltar a pôr no sítio não muda. */
fun <T> List<T>.reorderedBy(ids: List<String>?, id: (T) -> String): Boolean = ids != null && inOrder(ids, id) != this

/** Os ids com [id] uma posição acima ou abaixo; null se já estiver na ponta, ou se não estiver lá. */
fun List<String>.movedBy(id: String, up: Boolean): List<String>? {
    val from = indexOf(id)
    val to = if (up) from - 1 else from + 1
    if (from < 0 || to !in indices) return null
    return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * A casa com a ordem por guardar das categorias, para a árvore se desenhar como vai ficar: [order] tem, pela categoria
 * de cima (null nas raízes), as irmãs pela ordem nova.
 */
fun House.withCategoryOrder(order: Map<String?, List<String>>): House {
    if (order.isEmpty()) return this
    val position = order.values.flatMap { ids -> ids.withIndex().map { (i, id) -> id to i } }.toMap()
    return copy(categories = categories.mapValues { (id, category) -> position[id]?.let { category.copy(sortOrder = it) } ?: category })
}
