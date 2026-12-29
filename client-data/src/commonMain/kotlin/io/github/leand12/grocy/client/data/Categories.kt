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
