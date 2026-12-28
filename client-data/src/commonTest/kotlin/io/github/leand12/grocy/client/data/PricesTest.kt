package io.github.leand12.grocy.client.data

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
        assertEquals(LastPrice(Money.parse("0.89"), "2026-11-12"), house.lastPrice("leite", "sup", "b", "1000"))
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
