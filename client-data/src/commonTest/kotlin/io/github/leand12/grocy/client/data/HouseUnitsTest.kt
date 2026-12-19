package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.sync.SyncProductUnitDto
import io.github.leand12.grocy.units.Quantity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseUnitsTest {

    private val units = listOf(
        UnitDto("g", "g", "grama", null, "g", "mass", "1", true, true, 0),
        UnitDto("kg", "kg", "quilograma", null, "kg", "mass", "1000", false, true, 1),
        UnitDto("ml", "ml", "mililitro", null, "ml", "volume", "1", true, true, 2),
        UnitDto("l", "l", "litro", null, "L", "volume", "1000", false, true, 3),
        UnitDto("pc", "pc", "unidade", null, "un", "count", "1", true, true, 4),
    ).associateBy { it.id }

    private val bases = mapOf("mass" to "g", "volume" to "ml", "count" to "pc")

    private fun product(id: String, dimension: String, display: String = bases.getValue(dimension)) =
        ProductDto(id, id, null, null, null, dimension, "quantity", display, null, false, null, null, false)

    private fun lot(id: String, product: String, qty: String, barcode: String? = null, opened: String? = null, location: String? = null) =
        LotDto(id, product, location, qty, null, opened, null, null, barcode, null, null, null, null)

    private fun barcode(id: String, product: String, pack: String) = BarcodeDto(id, product, "560$id", null, null, pack, null)

    private fun house(products: List<ProductDto>, lots: List<LotDto> = emptyList(), barcodes: List<BarcodeDto> = emptyList()) = House(
        units = units,
        products = products.associateBy { it.id },
        lots = lots.associateBy { it.id },
        barcodes = barcodes.associateBy { it.id },
        settings = SettingsDto(5),
    )

    private fun amount(value: String, unit: String) = Amount(Quantity.parse(value), units.getValue(unit))

    @Test
    fun `na unidade base, a unidade escolhe-se pela quantidade`() {
        val rice = product("arroz", "mass")
        val milk = product("leite", "volume")
        val eggs = product("ovos", "count")
        val house = house(listOf(rice, milk, eggs))
        assertEquals(amount("850", "g"), house.amount(rice, Quantity.parse("850")))
        assertEquals(amount("1", "kg"), house.amount(rice, Quantity.parse("1000")))
        assertEquals(amount("1.25", "kg"), house.amount(rice, Quantity.parse("1250")))
        // A partir de 10, uma casa decimal: 10 801 g lê-se 10,8 kg
        assertEquals(amount("10.8", "kg"), house.amount(rice, Quantity.parse("10801")))
        assertEquals(amount("330", "ml"), house.amount(milk, Quantity.parse("330")))
        assertEquals(amount("1.5", "l"), house.amount(milk, Quantity.parse("1500")))
        assertEquals(amount("12", "pc"), house.amount(eggs, Quantity.parse("12")))
        // Com outra unidade escolhida no produto, fica nela, sem arredondar; abaixo de 1, na base
        val flour = product("farinha", "mass", display = "kg")
        assertEquals(amount("10.801", "kg"), house.amount(flour, Quantity.parse("10801")))
        assertEquals(amount("500", "g"), house.amount(flour, Quantity.parse("500")))
    }

    @Test
    fun `o stock conta-se em embalagens, uma linha por tamanho, e os lotes sem código no fim`() {
        val beer = product("cerveja", "volume")
        val rice = product("arroz", "mass")
        val milk = product("leite", "volume")
        val oil = product("azeite", "volume")
        val house = house(
            listOf(beer, rice, milk, oil, product("batata", "mass"), product("ovos", "count")),
            lots = listOf(
                lot("garrafas", "cerveja", "2640", barcode = "33cl"),
                lot("outra marca", "cerveja", "660", barcode = "33cl-b"),
                lot("mini", "cerveja", "1200", barcode = "20cl"),
                lot("fechado", "arroz", "2000", barcode = "1kg"),
                lot("aberto", "arroz", "300", barcode = "1kg", opened = "2026-12-01"),
                lot("começado", "arroz", "1200", barcode = "1kg"),
                lot("mimosa", "leite", "1000", barcode = "mimosa"),
                lot("pacotes", "leite", "3000"),
                lot("jarro", "leite", "400", opened = "2026-12-01"),
                lot("garrafa", "azeite", "210", barcode = "75cl", opened = "2026-12-01"),
                lot("horta", "batata", "10801"),
                lot("caixa", "ovos", "12", barcode = "duzia"),
            ),
            barcodes = listOf(
                barcode("33cl", "cerveja", "330"),
                barcode("33cl-b", "cerveja", "330"),
                barcode("20cl", "cerveja", "200"),
                barcode("1kg", "arroz", "1000"),
                barcode("mimosa", "leite", "1000"),
                barcode("75cl", "azeite", "750"),
                barcode("duzia", "ovos", "12"),
            ),
        )
        fun packs(product: ProductDto) = house.packs(product, house.lotsInUse(product.id))
        // Duas marcas do mesmo tamanho ficam na mesma linha
        assertEquals(Packs(listOf(PackLine(10, amount("330", "ml"), null), PackLine(6, amount("200", "ml"), null))), packs(beer))
        // O aberto e o que sobra da começada somam-se: 300 g + 200 g
        assertEquals(Packs(listOf(PackLine(3, amount("1", "kg"), amount("500", "g")))), packs(rice))
        // Os lotes sem código não contam na embalagem preferida: ficam no fim, com o fechado e o aberto à parte
        assertEquals(Packs(listOf(PackLine(1, amount("1", "l"), null), PackLine(null, amount("3", "l"), amount("400", "ml")))), packs(milk))
        // Só com a começada, a linha não tem fechadas
        assertEquals(Packs(listOf(PackLine(0, amount("750", "ml"), amount("210", "ml")))), packs(oil))
        // Num produto sem códigos, a linha é o total
        val potato = packs(house.products.getValue("batata"))
        assertEquals(Packs(listOf(PackLine(null, amount("10.8", "kg"), null))), potato)
        assertTrue(potato!!.isTotal)
        // Só com a começada, a linha também é o total; com fechadas, ou com o fechado e o aberto sem código, não
        assertTrue(packs(oil)!!.isTotal)
        assertFalse(packs(rice)!!.isTotal)
        assertFalse(packs(milk)!!.isTotal)
        // Contado à unidade ou com outra unidade escolhida, fica só o total
        assertNull(packs(house.products.getValue("ovos")))
        assertNull(house.packs(rice.copy(displayUnitId = "kg"), house.lotsInUse("arroz")))
    }

    @Test
    fun `um lote num congelador mostra-se na unidade base, e nas embalagens conta como os outros`() {
        // A cebola conta-se à unidade, com 1 un = 150 g; o saco congelado vai ao peso.
        val onion = product("cebola", "mass", display = "pc")
        val rice = product("arroz", "mass")
        val house = house(
            listOf(onion, rice),
            lots = listOf(
                lot("fresca", "cebola", "600"),
                lot("saco", "cebola", "400", location = "congelador"),
                lot("fechado", "arroz", "2000", barcode = "1kg"),
                lot("congelado", "arroz", "1000", barcode = "1kg", location = "congelador"),
            ),
            barcodes = listOf(barcode("1kg", "arroz", "1000")),
        ).copy(
            productUnits = mapOf("c" to SyncProductUnitDto("c", "cebola", "pc", "1", "150")),
            locations = mapOf("congelador" to NamedItemDto("congelador", "Congelador", 0, Storage.FREEZER)),
        )
        val lots = house.lots
        assertEquals(amount("4", "pc"), house.amount(onion, lots.getValue("fresca"), Quantity.parse("600")))
        assertEquals(amount("400", "g"), house.amount(onion, lots.getValue("saco"), Quantity.parse("400")))
        assertEquals(amount("1.5", "kg"), house.baseAmount(onion, Quantity.parse("1500")))
        assertEquals(Packs(listOf(PackLine(3, amount("1", "kg"), null))), house.packs(rice, house.lotsInUse("arroz")))
    }
}
