package io.github.leand12.grocy.client.data

/**
 * Uma categoria na árvore (docs/catalogo.md, Categorias): a profundidade (0 numa raiz) e o caminho,
 * como aparece nas escolhas ("Legumes e vegetais › Tubérculos").
 */
data class CategoryLine(val id: String, val name: String, val parentId: String?, val depth: Int, val path: String)

/** As categorias em árvore: cada uma logo a seguir à de cima, e as irmãs pela ordem e pelo nome. */
fun House.categoryTree(): List<CategoryLine> {
    val children = categories.values.groupBy { it.parentId?.takeIf { parent -> parent in categories } }
    val lines = mutableListOf<CategoryLine>()
    val seen = mutableSetOf<String>()
    fun visit(parent: String?, depth: Int, path: String?) {
        for (category in children[parent].orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))) {
            // O servidor recusa os ciclos; uma casa a meio de ser guardada não deve encravar aqui.
            if (!seen.add(category.id)) continue
            val here = path?.let { "$it › ${category.name}" } ?: category.name
            lines += CategoryLine(category.id, category.name, parent, depth, here)
            visit(category.id, depth + 1, here)
        }
    }
    visit(null, 0, null)
    return lines
}

/**
 * O que uma raiz tem, para a linha dela no catálogo (docs/clientes.md, Catálogo): as subcategorias logo abaixo, as que
 * se abrem com a seta, e os produtos ativos do ramo inteiro. Uma variedade não tem categoria, por isso cada família
 * conta uma vez, como aparece nos produtos.
 */
data class RootCount(val subcategories: Int, val products: Int)

/** O [RootCount] de cada raiz. */
fun House.rootCounts(): Map<String, RootCount> {
    val products = this.products.values.filter { !it.archived }.groupingBy { tree.rootOf(it.categoryId) }.eachCount()
    val children = categories.values.groupingBy { it.parentId }.eachCount()
    // As raízes são as da árvore: uma que aponta para uma categoria que já não está na casa também conta.
    return categories.values.filter { it.parentId?.takeIf { parent -> parent in categories } == null }
        .associate { it.id to RootCount(children[it.id] ?: 0, products[it.id] ?: 0) }
}

/**
 * As linhas da árvore que se veem com os ramos de [open] abertos: uma subcategoria só aparece com todas as de cima
 * abertas. A árvore vem com cada uma logo a seguir à de cima, por isso a de cima já foi vista.
 */
fun List<CategoryLine>.withOpenBranches(open: Set<String>): List<CategoryLine> {
    val shown = mutableSetOf<String>()
    return filter { line ->
        val parent = line.parentId
        (parent == null || (parent in shown && parent in open)).also { if (it) shown += line.id }
    }
}

/**
 * Por onde passa a árvore numa linha à vista (docs/clientes.md, Catálogo). [through] diz, para cada nível acima do da
 * de cima, se o ramo desse nível continua para uma irmã mais abaixo; [last], se a linha é a última das irmãs, onde o
 * ramo dela acaba; [open], se as de dentro vêm logo a seguir.
 */
data class TreeLines(val through: List<Boolean>, val last: Boolean, val open: Boolean)

/** As [TreeLines] das linhas à vista, pela mesma ordem. As irmãs de uma linha à vista estão todas à vista. */
fun List<CategoryLine>.treeLines(): List<TreeLines> {
    val lastOfParent = withIndex().associate { (i, line) -> line.parentId to i }
    val last = indices.map { lastOfParent[this[it].parentId] == it }
    // As de cima da linha, uma por nível: cada uma vem antes das de dentro, por isso é a última vista desse nível.
    val above = mutableListOf<Int>()
    return mapIndexed { i, line ->
        while (above.size > line.depth) above.removeAt(above.lastIndex)
        val through = (1 until line.depth).map { !last[above[it]] }
        above += i
        TreeLines(through, last[i], getOrNull(i + 1)?.parentId == line.id)
    }
}
