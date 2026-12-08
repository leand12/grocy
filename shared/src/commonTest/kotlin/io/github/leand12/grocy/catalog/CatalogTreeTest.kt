package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.units.Conversion
import io.github.leand12.grocy.units.Quantity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogTreeTest {
    // Legumes e vegetais → Tubérculos → Batata (pai) → Batata roxa; Conservas → Atum; o sal sem categoria.
    private val categories = listOf(
        CategoryNode("legumes", null, null),
        CategoryNode("tuberculos", "legumes", "use_by"),
        CategoryNode("conservas", null, null),
    )
    private val products = listOf(
        ProductNode("batata", null, "tuberculos", null),
        ProductNode("batata-roxa", "batata", null, null),
        ProductNode("batata-branca", "batata", null, "best_before"),
        ProductNode("atum", null, "conservas", null),
        ProductNode("sal", null, null, null),
    )
    private val dueRules = listOf(
        due("legumes", category = true, event = LotEvent.PURCHASE, days = 7),
        due("tuberculos", category = true, event = LotEvent.PURCHASE, days = 30),
        due("batata", event = LotEvent.PURCHASE, days = 45),
        due("batata-branca", event = LotEvent.PURCHASE, days = null),
        due("conservas", category = true, event = LotEvent.PURCHASE, days = 365),
        due("conservas", category = true, event = LotEvent.OPEN, days = 2),
    )
    private val locationRules = listOf(
        location("conservas", category = true, event = LotEvent.PURCHASE, locationId = "despensa"),
        location("conservas", category = true, event = LotEvent.OPEN, locationId = "frigorifico"),
        location("batata", event = LotEvent.PURCHASE, locationId = "despensa"),
    )
    private val tree = CatalogTree(products, categories, dueRules, locationRules)

    @Test
    fun `a variedade herda do pai antes da categoria`() {
        assertEquals(days(45, Origin.Parent("batata")), tree.dueDays("batata-roxa", LotEvent.PURCHASE))
        assertEquals(place("despensa", Origin.Parent("batata")), tree.location("batata-roxa", LotEvent.PURCHASE))
    }

    @Test
    fun `sem validade é uma exceção, e não herdar`() {
        assertEquals(days(null, Origin.Own), tree.dueDays("batata-branca", LotEvent.PURCHASE))
    }

    @Test
    fun `a categoria e as de cima`() {
        assertEquals(days(45, Origin.Own), tree.dueDays("batata", LotEvent.PURCHASE))
        assertEquals(days(30, Origin.Own), tree.categoryDueDays("tuberculos", LotEvent.PURCHASE))
        assertEquals(days(7, Origin.Own), tree.categoryDueDays("legumes", LotEvent.PURCHASE))
        // A variedade usa a categoria do pai, e o due_kind vem de Tubérculos
        assertEquals("tuberculos", tree.categoryOf("batata-roxa"))
        assertEquals(Inherited("use_by", Origin.Category("tuberculos")), tree.dueKind("batata-roxa"))
        assertEquals(Inherited("best_before", Origin.Own), tree.dueKind("batata-branca"))
        assertEquals(listOf("tuberculos", "legumes"), tree.categoryChain("tuberculos"))
        assertEquals("legumes", tree.rootOf("tuberculos"))
    }

    @Test
    fun `sem ninguém a definir, vale o sistema`() {
        assertEquals(days(null, Origin.System), tree.dueDays("sal", LotEvent.PURCHASE))
        assertEquals(place(null, Origin.System), tree.location("sal", LotEvent.OPEN))
        assertEquals(Inherited(CatalogTree.DEFAULT_DUE_KIND, Origin.System), tree.dueKind("sal"))
        assertEquals(days(null, Origin.System), tree.dueDays("batata-roxa", LotEvent.OPEN))
    }

    @Test
    fun `a lata de atum abre para o frigorífico, e a batata não abre sozinha`() {
        assertEquals(place("frigorifico", Origin.Category("conservas")), tree.location("atum", LotEvent.OPEN))
        assertEquals(days(2, Origin.Category("conservas")), tree.dueDays("atum", LotEvent.OPEN))
        assertTrue(tree.opensOnUse("atum"))
        assertFalse(tree.opensOnUse("batata"))
    }

    @Test
    fun `o que se herdaria, sem as regras próprias, para o formulário`() {
        // A branca tem "sem validade" como exceção; sem ela, herdaria os 45 dias do pai
        assertEquals(days(45, Origin.Parent("batata")), tree.inheritedDueDays("batata", null, LotEvent.PURCHASE))
        // Um produto novo em Tubérculos herdaria os 30 dias dela; uma categoria nova dentro de Legumes, os 7
        assertEquals(days(30, Origin.Category("tuberculos")), tree.inheritedDueDays(null, "tuberculos", LotEvent.PURCHASE))
        assertEquals(days(7, Origin.Category("legumes")), tree.inheritedDueDays(null, "legumes", LotEvent.PURCHASE))
        assertEquals(Inherited("use_by", Origin.Category("tuberculos")), tree.inheritedDueKind("batata", null))
        assertEquals(place(null, Origin.System), tree.inheritedLocation(null, null, LotEvent.OPEN))
    }

    @Test
    fun `a família`() {
        assertEquals("batata", tree.topOf("batata-roxa"))
        assertEquals("batata", tree.topOf("batata"))
        assertEquals(setOf("batata", "batata-roxa", "batata-branca"), tree.familyOf("batata-roxa").toSet())
        // Quem pede o pai aceita a família; quem pede uma variedade, só ela
        assertEquals(setOf("batata", "batata-roxa", "batata-branca"), tree.servedBy("batata").toSet())
        assertEquals(listOf("batata-roxa"), tree.servedBy("batata-roxa"))
        assertEquals(listOf("sal"), tree.familyOf("sal"))
    }

    @Test
    fun `uma árvore com um ciclo não encrava`() {
        val looped = CatalogTree(emptyList(), listOf(CategoryNode("a", "b", null), CategoryNode("b", "a", null)), emptyList(), emptyList())
        assertEquals(listOf("a", "b"), looped.categoryChain("a"))
        assertNull(looped.rootOf("c"))
    }

    @Test
    fun `a variedade usa as conversões do pai que não tem`() {
        val parent = listOf(Conversion("pc", q("1"), q("150")), Conversion("saco", q("1"), q("3000")))
        val own = listOf(Conversion("pc", q("1"), q("90")))
        val merged = inheritConversions(own, parent).associate { it.unitId to it.baseQty }
        assertEquals(mapOf("pc" to q("90"), "saco" to q("3000")), merged)
    }

    private fun q(text: String) = Quantity.parse(text)

    private fun days(value: Int?, origin: Origin) = Inherited(value, origin)

    private fun place(value: String?, origin: Origin) = Inherited(value, origin)

    private fun due(owner: String, category: Boolean = false, event: String, days: Int?) =
        DueRuleDto("$owner-$event", if (category) null else owner, if (category) owner else null, event, days)

    private fun location(owner: String, category: Boolean = false, event: String, locationId: String?) =
        LocationRuleDto("$owner-$event", if (category) null else owner, if (category) owner else null, event, locationId)
}
