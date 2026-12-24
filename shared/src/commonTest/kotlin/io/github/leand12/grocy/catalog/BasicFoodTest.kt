package io.github.leand12.grocy.catalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BasicFoodTest {
    @Test
    fun `os 38 básicos têm chaves próprias e só 25 começam com avisos ativos`() {
        val foods = BasicFood.entries
        val events = Storage.all + LotEvent.OPEN
        val products = foods.map { ProductNode(it.key, null, null, null, it.profileKey, it.key) }
        val tree = CatalogTree(products, emptyList(), emptyList(), emptyList())
        assertEquals(38, foods.map { it.key }.distinct().size)
        assertEquals(25, foods.count { food -> events.any { tree.dueDays(food.key, it).value != null } })
        assertEquals(8, foods.count { food -> events.all { food.suggestedDays(it) == null } })
        assertEquals(setOf("coffee", "pepper", "paprika", "bay_leaf", "vinegar"), foods.filter { it.optional }.map { it.key }.toSet())
        assertEquals(0, tree.dueDays("minced_meat", "fridge").value)
        assertEquals(90, tree.dueDays("sliced_bread", "freezer").value)
        assertNull(tree.dueDays("sliced_bread", "ambient").value)
        assertEquals(21, BasicFood.COFFEE.suggestedDays("open"))
        assertNull(tree.dueDays("coffee", "open").value)
        for (food in foods) {
            assertEquals(food, tree.basicFood(food.key))
            for (event in events) {
                assertEquals(food.suggestedDays(event)?.takeUnless { food.optional }, tree.dueDays(food.key, event).value)
            }
        }
    }

    @Test
    fun `a variedade segue o básico salvo escolha própria ou outro perfil`() {
        val parent = ProductNode("p", null, null, null, Profiles.PANTRY, "olive_oil")
        val child = ProductNode("c", "p", null, null)
        val products = listOf(parent, child, child.copy(id = "outro", profileKey = Profiles.PANTRY))
        fun tree(vararg rules: DueRuleDto) = CatalogTree(products, emptyList(), rules.toList(), emptyList())
        val custom = DueRuleDto("1", "p", null, "open", 42)
        val off = DueRuleDto("2", "c", null, "open", null)
        assertEquals(Inherited<Int?>(90, Origin.Parent("p")), tree().dueDays("c", "open"))
        assertEquals(42, tree(custom).dueDays("c", "open").value)
        assertNull(tree(custom, off).dueDays("c", "open").value)
        assertEquals(180, tree(custom, off).dueDays("c", "ambient").value)
        assertNull(tree().dueDays("outro", "open").value)
        assertNull(tree().dueDays("c", "open", Profiles.PANTRY).value)
        assertNull(tree().basicFood("c", Profiles.CHILLED))
        val changed = CatalogTree(listOf(parent.copy(profileKey = Profiles.MANUAL)), emptyList(), emptyList(), emptyList())
        assertNull(changed.dueDays("p", "open").value)
    }
}
