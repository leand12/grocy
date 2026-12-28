package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.units.Conversion
import io.github.leand12.grocy.units.Quantity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CatalogTreeTest {
    // Legumes e vegetais → Tubérculos → Batata (pai) → Batata roxa e branca; Conservas → Atum; o sal sem categoria.
    private val categories = listOf(
        CategoryNode("legumes", null),
        CategoryNode("tuberculos", "legumes"),
        CategoryNode("conservas", null),
    )
    private val products = listOf(
        ProductNode("batata", null, "tuberculos", Profiles.WHOLE),
        ProductNode("batata-roxa", "batata", null),
        ProductNode("batata-branca", "batata", null),
        ProductNode("atum", null, "conservas", Profiles.AFTER_OPEN),
        ProductNode("sal", null, null, Profiles.QUIET),
    )
    private val dueRules = listOf(
        due("batata", Storage.AMBIENT, 45),
        due("batata-branca", Storage.AMBIENT, null),
        due("atum", Storage.AMBIENT, 365),
        due("atum", LotEvent.OPEN, 2),
    )
    private val locationRules = listOf(
        location("atum", LotEvent.PURCHASE, "despensa"),
        location("atum", LotEvent.OPEN, "frigorifico"),
        location("batata", LotEvent.PURCHASE, "despensa"),
    )
    private val tree = CatalogTree(products, categories, dueRules, locationRules)

    @Test
    fun `a variedade que segue o pai herda o perfil e as regras dele`() {
        assertEquals(Profiles.WHOLE, tree.profileKey("batata-roxa"))
        assertEquals(days(45, Origin.Parent("batata")), tree.dueDays("batata-roxa", Storage.AMBIENT))
        assertEquals(place("despensa", Origin.Parent("batata")), tree.location("batata-roxa", LotEvent.PURCHASE))
    }

    @Test
    fun `sem validade é uma exceção, e não herdar`() {
        assertEquals(days(null, Origin.Own), tree.dueDays("batata-branca", Storage.AMBIENT))
    }

    @Test
    fun `a categoria e as de cima`() {
        assertEquals(days(45, Origin.Own), tree.dueDays("batata", Storage.AMBIENT))
        // A variedade usa a categoria do pai
        assertEquals("tuberculos", tree.categoryOf("batata-roxa"))
        assertEquals(listOf("tuberculos", "legumes"), tree.categoryChain("tuberculos"))
        assertEquals("legumes", tree.rootOf("tuberculos"))
    }

    @Test
    fun `sem ninguém a definir, vale o sistema`() {
        assertEquals(days(null, Origin.System), tree.dueDays("sal", Storage.AMBIENT))
        assertEquals(place(null, Origin.System), tree.location("sal", LotEvent.OPEN))
        assertEquals(days(null, Origin.System), tree.dueDays("batata-roxa", LotEvent.OPEN))
    }

    @Test
    fun `a lata de atum abre para o frigorífico, com 2 dias`() {
        assertEquals(place("frigorifico", Origin.Own), tree.location("atum", LotEvent.OPEN))
        assertEquals(days(2, Origin.Own), tree.dueDays("atum", LotEvent.OPEN))
    }

    @Test
    fun `o que se herdaria, sem as regras próprias, para o formulário`() {
        // A branca tem "sem validade" como exceção; sem ela, herdaria os 45 dias do pai
        assertEquals(days(45, Origin.Parent("batata")), tree.inheritedDueDays("batata", Storage.AMBIENT))
        // Sem pai não há de onde herdar: as categorias não têm regras
        assertEquals(days(null, Origin.System), tree.inheritedDueDays(null, Storage.AMBIENT))
        assertEquals(place(null, Origin.System), tree.inheritedLocation(null, LotEvent.OPEN))
    }

    @Test
    fun `o perfil de uma categoria só é uma sugestão e uma seleção manual interrompe a procura`() {
        val suggestions = listOf(
            CategoryNode("raiz", null, Profiles.COUNTER),
            CategoryNode("peixe", "raiz"),
            CategoryNode("conserva", "peixe", Profiles.AFTER_OPEN),
            CategoryNode("outros", "conserva", Profiles.MANUAL),
        )
        val catalog = CatalogTree(emptyList(), suggestions, emptyList(), emptyList())
        assertEquals(Profiles.COUNTER, catalog.suggestedProfileKey("peixe"))
        assertEquals(Profiles.AFTER_OPEN, catalog.suggestedProfileKey("conserva"))
        assertEquals(Profiles.MANUAL, catalog.suggestedProfileKey("outros"))
        assertNull(catalog.suggestedProfileKey(null))
    }

    @Test
    fun `um perfil próprio, na variedade ou no código, dispensa as regras do pai e do produto`() {
        val catalog = CatalogTree(products + ProductNode("frita", "batata", null, Profiles.FROZEN), categories, dueRules, locationRules)
        assertEquals(Profiles.FROZEN, catalog.profileKey("frita"))
        assertNull(catalog.dueDays("frita", Storage.AMBIENT).value)
        assertNull(catalog.location("frita", LotEvent.PURCHASE).value)
        assertEquals(Profiles.MANUAL, catalog.profileKey("batata-roxa", Profiles.MANUAL))
        assertNull(catalog.dueDays("batata-roxa", Storage.AMBIENT, Profiles.MANUAL).value)
        assertNull(catalog.location("batata", LotEvent.PURCHASE, Profiles.FROZEN).value)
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
        val looped = CatalogTree(emptyList(), listOf(CategoryNode("a", "b"), CategoryNode("b", "a")), emptyList(), emptyList())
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

    private fun due(product: String, event: String, days: Int?) = DueRuleDto("$product-$event", product, event, days)

    private fun location(product: String, event: String, locationId: String?) = LocationRuleDto("$product-$event", product, event, locationId)
}
