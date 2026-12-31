package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.money.Money
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.units.Quantity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PricesTest {

    private fun lot(id: String, store: String?, price: String?, perQty: String?, purchasedOn: String, barcode: String? = "b", source: String? = null) =
        LotDto(id, "leite", "ambient", "6000", null, null, purchasedOn, store, barcode, price, perQty, source, null)

    private fun house(vararg lots: LotDto) = House(lots = lots.associateBy { it.id })

    @Test
    fun `o último preço é o da compra mais recente nessa loja, por embalagem`() {
        // 5,34 € por 6 L: a embalagem de 1 L sai a 0,89 €.
        val house = house(
            lot("a", "sup", "5.34", "6000", "2026-11-12"),
            lot("b", "sup", "6.00", "6000", "2026-10-01"),
            lot("c", "mer", "4.00", "6000", "2026-11-20"),
        )
        assertEquals(LastPrice(Money.parse("0.89"), null, "2026-11-12"), house.lastPrice("leite", "sup", "b", "1000"))
    }

    @Test
    fun `o último preço diz também quanto dá por litro`() {
        val milk = ProductDto("leite", "Leite", null, null, null, "volume", "quantity", "ml", null, false, null, false)
        val house = House(products = mapOf("leite" to milk), lots = mapOf("a" to lot("a", "sup", "5.34", "6000", "2026-11-12")))
        assertEquals(LastPrice(Money.parse("1.78"), Money.parse("0.89"), "2026-11-12"), house.lastPrice("leite", "sup", "b", "2000"))
    }

    @Test
    fun `um preço por kg, litro ou unidade passa a 1 kg, 1 L ou 1 un`() {
        // 5,34 € por 6 L dá 0,89 €/L; 1,99 € por 750 g dá 2,65 €/kg; 2,49 € pela dúzia dá 0,21 €/un.
        assertEquals(Money.parse("0.89"), unitPrice("5.34", "6000", "volume"))
        assertEquals(Money.parse("2.65"), unitPrice("1.99", "750", "mass"))
        assertEquals(Money.parse("0.21"), unitPrice("2.49", "12", "count"))
        assertNull(unitPrice("1.50", null, "mass"))
    }

    @Test
    fun `um preço escrito por kg guarda-se por 1 kg, e pela embalagem por ela`() {
        val pack = Quantity.parse("750")
        assertEquals(Quantity.parse("1000"), priceQty(perUnit = true, basis = pack, dimension = "mass"))
        assertEquals(Quantity.parse("1"), priceQty(perUnit = true, basis = Quantity.parse("12"), dimension = "count"))
        assertEquals(pack, priceQty(perUnit = false, basis = pack, dimension = "mass"))
        // Sem base (por presença), fica como foi pago, mesmo que se tenha escolhido o kg.
        assertNull(priceQty(perUnit = true, basis = null, dimension = "mass"))
        // 2,49 €/kg num lote de 600 g: o lote custou 1,49 €.
        assertEquals(Money.parse("1.49"), pricePer("2.49", "1000", Quantity.parse("600")))
    }

    @Test
    fun `um lote que veio de abrir ou mudar outro não conta`() {
        val house = house(lot("a", "sup", "1.00", "1000", "2026-11-12"), lot("b", "sup", "9.00", "1000", "2026-11-29", source = "a"))
        assertEquals(Money.parse("1.00"), house.lastPrice("leite", "sup", "b", "1000")?.perPack)
    }

    @Test
    fun `sem embalagem conhecida, o preço fica como foi pago, e sem compras não há preço`() {
        val house = house(lot("a", "sup", "5.34", "6000", "2026-11-12"))
        assertEquals(Money.parse("5.34"), house.lastPrice("leite", "sup", "b", null)?.perPack)
        assertNull(house.lastPrice("leite", "mer", "b", "1000"))
    }

    @Test
    fun `o preço de um lote passa à embalagem ou ao que o lote tem`() {
        // 5,34 € por 6 L: 0,89 € por embalagem de 1 L, ou 2,67 € pelos 3 L que restam.
        assertEquals(Money.parse("0.89"), pricePer("5.34", "6000", Quantity.parse("1000")))
        assertEquals(Money.parse("2.67"), pricePer("5.34", "6000", Quantity.parse("3000")))
        // Por presença não há quantidades: fica como foi pago.
        assertEquals(Money.parse("1.50"), pricePer("1.50", null, null))
    }
}
