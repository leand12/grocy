package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.MovementDto
import io.github.leand12.grocy.sync.SyncProductUnitDto
import io.github.leand12.grocy.units.Quantity
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PantryTest {

    private val units = listOf(
        UnitDto("ml", "ml", "mililitro", null, "ml", "volume", "1", true, true, 0),
        UnitDto("l", "l", "litro", null, "L", "volume", "1000", false, true, 1),
        UnitDto("g", "g", "grama", null, "g", "mass", "1", true, true, 2),
        UnitDto("pc", "pc", "unidade", null, "un", "count", "1", true, true, 3),
    ).associateBy { it.id }

    private fun product(id: String, dimension: String = "volume", unit: String = "l", minStock: String? = null, presence: Boolean = false, keep: Boolean = false, archived: Boolean = false, image: String? = null) =
        ProductDto(
            id, id, null, null, null, dimension, if (presence) "presence" else "quantity", unit, minStock, keep, null, image, archived,
        )

    private fun lot(
        id: String,
        product: String = "leite",
        qty: String? = "1000",
        due: String? = null,
        opened: String? = null,
        purchased: String? = null,
        barcode: String? = null,
        location: String? = null,
        source: String? = null,
    ) = LotDto(id, product, location, qty, due, opened, purchased, null, barcode, null, null, source, null)

    private fun barcode(id: String, product: String = "leite", pack: String? = null, image: String? = null) = BarcodeDto(id, product, "560$id", null, null, pack, image)

    private fun house(products: List<ProductDto>, lots: List<LotDto> = emptyList(), barcodes: List<BarcodeDto> = emptyList(), dueSoonDays: Int = 5) = House(
        units = units,
        products = products.associateBy { it.id },
        lots = lots.associateBy { it.id },
        barcodes = barcodes.associateBy { it.id },
        settings = SettingsDto(dueSoonDays),
    )

    @Test
    fun `num pai, os lotes, o total, a embalagem e o que falta são os da família`() {
        val potato = product("batata", dimension = "mass", unit = "g", minStock = "5000")
        val purple = product("batata-roxa", dimension = "mass", unit = "g", minStock = "500").copy(parentId = "batata")
        val white = product("batata-branca", dimension = "mass", unit = "g").copy(parentId = "batata")
        val house = House(
            units = units,
            products = listOf(potato, purple, white).associateBy { it.id },
            lots = listOf(
                lot("horta", "batata", qty = "2000", due = "2026-12-20"),
                lot("roxa", "batata-roxa", qty = "1000", due = "2026-12-05"),
                lot("branca", "batata-branca", qty = "1500", due = "2026-12-10", barcode = "saco"),
            ).associateBy { it.id },
            barcodes = listOf(barcode("saco", "batata-branca", pack = "1500")).associateBy { it.id },
            productUnits = mapOf("unidade" to SyncProductUnitDto("unidade", "batata", "pc", "1", "150")),
            settings = SettingsDto(5),
        )
        // O pai tira da família pela ordem de uso; uma variedade, só dos lotes dela
        assertEquals(listOf("roxa", "branca", "horta"), house.lotsInUse("batata").map { it.id })
        assertEquals(listOf("roxa"), house.lotsInUse("batata-roxa").map { it.id })
        assertEquals(Quantity.parse("4500"), house.total("batata"))
        // Um pai sem códigos seus compra a embalagem da família
        assertEquals(Quantity.parse("1500"), house.onePack(potato))
        // A variedade converte pela conversão do pai: 2 batatas são 300 g
        assertEquals(Quantity.parse("300"), house.converter(purple).toBase(Quantity.parse("2"), "pc"))
        // O stock mínimo do pai conta a família; o da roxa, só ela
        assertEquals(listOf("batata"), house.attention(LocalDate(2026, 11, 29)).missing.map { it.id })
    }

    @Test
    fun `os lotes saem pela ordem de uso, os abertos primeiro`() {
        val house = house(
            listOf(product("leite")),
            listOf(
                lot("sem-data"),
                lot("fecha-dia-1-recente", due = "2026-12-01", purchased = "2026-11-20"),
                lot("aberto", due = "2026-12-05", opened = "2026-11-28"),
                lot("fecha-dia-1-antigo", due = "2026-12-01", purchased = "2026-11-02"),
                lot("esgotado", qty = "0", due = "2026-11-01"),
            ),
        )
        assertEquals(listOf("aberto", "fecha-dia-1-antigo", "fecha-dia-1-recente", "sem-data"), house.lotsInUse("leite").map { it.id })
        assertEquals(Quantity.parse("4000"), house.total("leite"))
    }

    @Test
    fun `o botão rápido gasta 1 unidade ou 1 embalagem, sem passar do lote`() {
        val eggs = product("ovos", dimension = "count", unit = "pc")
        val milk = product("leite")
        val jam = product("doce", dimension = "mass", unit = "g")
        val house = house(listOf(eggs, milk, jam), barcodes = listOf(barcode("duzia", "ovos", "12"), barcode("pacote", "leite", "1000")))

        // Nos ovos conta 1 ovo, mesmo vindo de uma caixa de 12, e abrir também abre 1: a caixa não conta.
        val box = lot("caixa", "ovos", qty = "8", barcode = "duzia")
        assertEquals(Quantity.ONE, house.quickAmount(eggs, box))
        assertEquals(Quantity.ONE, house.packOf(eggs, box))
        // O pacote aberto acaba-se; um lote de dois pacotes gasta um.
        assertEquals(Quantity.parse("600"), house.quickAmount(milk, lot("a", qty = "600", barcode = "pacote", opened = "2026-12-10")))
        assertEquals(Quantity.parse("1000"), house.quickAmount(milk, lot("b", qty = "2000", barcode = "pacote")))
        // Sem código, gastar e abrir perguntam quanto; um aberto acaba-se inteiro (a meia courgette).
        assertNull(house.quickAmount(jam, lot("c", "doce", qty = "900")))
        assertNull(house.openingUnit(jam, lot("c", "doce", qty = "900")))
        assertEquals(Quantity.parse("450"), house.quickAmount(jam, lot("c2", "doce", qty = "450", opened = "2026-12-10")))
        assertNull(house.quickAmount(product("sal", presence = true), lot("d", "sal", qty = null)))
    }

    @Test
    fun `abrir abre uma unidade, ou o que se disser ao peso, e gasta logo o que se disser`() {
        val onion = product("cebola", dimension = "mass", unit = "pc")
        val house = House(
            units = units,
            products = mapOf("cebola" to onion),
            productUnits = mapOf("unidade" to SyncProductUnitDto("unidade", "cebola", "pc", "1", "150")),
            settings = SettingsDto(5),
        )
        val bag = lot("saco", "cebola", qty = "600")
        assertTrue(house.cutsInUnits(onion, bag))
        // No congelador, ao peso; e um produto em g não se corta em unidades.
        assertFalse(house.cutsInUnits(product("farinha", dimension = "mass", unit = "g"), lot("f", "farinha", qty = "600")))

        // A cebola em unidades abre 1 un (150 g); "Gastei 0,5" gasta logo metade dela, e vazio é só abrir.
        assertEquals(Quantity.parse("150"), house.opens(onion, bag))
        assertEquals("150" to "75", house.openInput(onion, bag, null, Quantity.parse("0.5"))?.let { it.qty to it.usedQty })
        assertEquals("150" to null, house.openInput(onion, bag, null, null)?.let { it.qty to it.usedQty })
        // Não se gasta mais do que se abre.
        assertNull(house.openInput(onion, bag, null, Quantity.parse("1.5")))

        // Ao peso, diz-se quanto se abriu, e sem isso não se abre.
        val flour = product("farinha", dimension = "mass", unit = "g")
        val sack = lot("f", "farinha", qty = "600")
        assertNull(house.opens(flour, sack))
        assertEquals("200" to "50", house.openInput(flour, sack, Quantity.parse("200"), Quantity.parse("50"))?.let { it.qty to it.usedQty })
        assertNull(house.openInput(flour, sack, null, null))
    }

    @Test
    fun `gastar e abrir agrupam os lotes pela embalagem e pelo sítio, e gastar acaba primeiro os abertos`() {
        val milk = product("leite")
        val lots = listOf(
            lot("agros-frigorifico", barcode = "agros", location = "frigorifico", due = "2026-12-20"),
            lot("mimosa-frigorifico-1", barcode = "mimosa", location = "frigorifico", due = "2026-12-14"),
            lot("mimosa-frigorifico-2", barcode = "mimosa", location = "frigorifico", due = "2026-12-18"),
            lot("mimosa-despensa", barcode = "mimosa", location = "despensa", due = "2026-12-30"),
        )
        fun ids(groups: List<List<LotDto>>) = groups.map { group -> group.map { it.id } }
        // Os grupos vêm pela ordem de uso; dentro do grupo, decide também a ordem de uso.
        val expected = listOf(listOf("mimosa-frigorifico-1", "mimosa-frigorifico-2"), listOf("agros-frigorifico"), listOf("mimosa-despensa"))
        val closed = house(listOf(milk), lots)
        assertEquals(expected, ids(closed.consumeGroups("leite")))
        assertEquals(expected, ids(closed.openGroups("leite")))

        // Com um aberto, gastar acaba-o sem perguntar; abrir continua a escolher entre os fechados.
        val opened = house(listOf(milk), lots + lot("aberto", barcode = "agros", location = "frigorifico", opened = "2026-12-10"))
        assertEquals(listOf(listOf("aberto")), ids(opened.consumeGroups("leite")))
        assertEquals(expected, ids(opened.openGroups("leite")))
    }

    @Test
    fun `comprar sem quantidade compra a embalagem lida, a do último comprado ou 1 unidade de visualização`() {
        val codes = listOf(barcode("0001", pack = "1000"), barcode("0002", pack = "1500"), barcode("0003", pack = "200"))
        val milk = product("leite")
        // O 0002 foi comprado mais vezes, mas o último foi o 0001; um lote que veio de dividir outro não conta.
        val bought = listOf(
            lot("x", barcode = "0002", purchased = "2026-11-01"),
            lot("y", barcode = "0002", purchased = "2026-11-10"),
            lot("z", barcode = "0001", purchased = "2026-11-20"),
            lot("w", barcode = "0003", purchased = "2026-11-25", source = "z"),
        )

        assertEquals(Quantity.parse("200"), house(listOf(milk), bought, codes).onePack(milk, "0003"))
        assertEquals(Quantity.parse("1000"), house(listOf(milk), bought, codes).onePack(milk))
        // No mesmo dia, o registado depois (os ids crescem com o tempo); sem data, depois dos que a têm.
        assertEquals(Quantity.parse("1500"), house(listOf(milk), bought + lot("zz", barcode = "0002", purchased = "2026-11-20"), codes).onePack(milk))
        assertEquals(Quantity.parse("1000"), house(listOf(milk), bought + lot("zzz", barcode = "0003"), codes).onePack(milk))
        // Sem compras, o mais antigo.
        assertEquals(Quantity.parse("1000"), house(listOf(milk), barcodes = codes).onePack(milk))
        assertEquals(Quantity.parse("1000"), house(listOf(milk)).onePack(milk))
    }

    @Test
    fun `as embalagens para comprar vão da última comprada às nunca compradas, e num pai são as da família`() {
        val rice = product("arroz", dimension = "mass", unit = "g")
        val basmati = product("basmati", dimension = "mass", unit = "g").copy(parentId = "arroz")
        val house = house(
            listOf(rice, basmati),
            lots = listOf(
                lot("l1", "basmati", barcode = "basmati-1kg", purchased = "2026-11-01"),
                lot("l2", "arroz", barcode = "arroz-5kg", purchased = "2026-11-10"),
            ),
            barcodes = listOf(barcode("arroz-1kg", "arroz"), barcode("arroz-5kg", "arroz"), barcode("basmati-1kg", "basmati")),
        )
        assertEquals(listOf("arroz-5kg", "basmati-1kg", "arroz-1kg"), house.packsToBuy(rice).map { it.id })
        assertEquals(listOf("basmati-1kg"), house.packsToBuy(basmati).map { it.id })
    }

    @Test
    fun `a imagem mostrada é a do produto ou a da embalagem preferida`() {
        val house = house(
            listOf(product("laranjas", image = "foto-laranjas"), product("leite"), product("arroz"), product("sal")),
            lots = listOf(
                lot("l1", barcode = "leite-6l", purchased = "2026-11-01"),
                lot("l2", barcode = "leite-6l", purchased = "2026-11-02"),
                lot("l3", barcode = "leite-1l", purchased = "2026-11-03"),
                lot("a1", "arroz", barcode = "arroz-1kg", purchased = "2026-11-05"),
            ),
            barcodes = listOf(
                barcode("leite-6l", image = "foto-pack"),
                barcode("leite-1l", image = "foto-pacote"),
                barcode("arroz-1kg", "arroz"),
                barcode("arroz-5kg", "arroz", image = "foto-saco"),
            ),
        )
        // O leite mostra o último comprado, mesmo com menos compras; o arroz também, mesmo sem imagem; o sal não tem nenhuma.
        val expected = mapOf("laranjas" to "foto-laranjas", "leite" to "foto-pacote")
        assertEquals(expected, house.shownImages())
        assertEquals(listOf("foto-laranjas", "foto-pacote", null, null), listOf("laranjas", "leite", "arroz", "sal").map { house.shownImageId(house.products.getValue(it)) })
    }

    @Test
    fun `o que pede atenção vem dos lotes e dos mínimos, sem os arquivados`() {
        val today = LocalDate.parse("2026-11-30")
        val house = house(
            listOf(
                product("leite", minStock = "2000"),
                product("farinha", dimension = "mass", unit = "g", minStock = "1000"),
                product("sal", presence = true, keep = true),
                product("tomilho", presence = true, keep = true),
                product("velho", archived = true, minStock = "5000"),
            ),
            listOf(
                lot("passou", due = "2026-11-29", qty = "600"),
                lot("fim-do-aviso", due = "2026-12-05"),
                lot("depois-do-aviso", due = "2026-12-06"),
                lot("esgotado", due = "2026-11-01", qty = "0"),
                lot("farinha", "farinha", due = "2026-11-30"),
                lot("tomilho", "tomilho", qty = null),
                lot("arquivado", "velho", due = "2026-11-01"),
            ),
        )

        val attention = house.attention(today)
        assertEquals(listOf("passou"), attention.expired.map { it.id })
        assertEquals(listOf("farinha", "fim-do-aviso"), attention.dueSoon.map { it.id })
        // O leite tem 2,6 L, acima do mínimo de 2 L; o tomilho "há". Só falta o sal.
        assertEquals(listOf("sal"), attention.missing.map { it.id })

        val fewer = house.copy(lots = house.lots - "depois-do-aviso" - "fim-do-aviso")
        assertEquals(listOf("leite", "sal"), fewer.attention(today).missing.map { it.id })
    }

    @Test
    fun `um batch resume-se pela operação, com quanto mudou num só produto`() {
        fun move(lot: String, kind: String, before: String?, after: String?, product: String = "leite") = MovementDto("m$lot", lot, product, kind, before, after)
        fun batch(vararg movements: MovementDto, lots: List<LotDto> = emptyList(), recipe: String? = null) =
            BatchDto("b", "u", recipe, "2026-11-30T08:05:00Z", null, movements.toList(), lots)

        // Gastar 1 L que estava em dois lotes.
        val consumed = batch(move("a", "consume", "600", "0"), move("b", "consume", "2000", "1600")).summary()
        assertEquals(BatchSummary(BatchKind.Consume, listOf("leite"), Quantity.parse("1000"), null, null, listOf("a", "b")), consumed)

        // Consumir parte de um pacote fechado abre o resto, no mesmo batch.
        val opening = batch(move("a", "consume", "1000", "750"), move("a2", "open", "750", "0"), move("c", "open", "0", "750")).summary()
        assertEquals(BatchKind.Consume to Quantity.parse("250"), opening.kind to opening.amount)

        // Abrir uma cebola e gastar logo um terço dela é abrir, com o gasto à parte.
        val cut = batch(move("a", "open", "600", "450", "cebola"), move("c", "open", "0", "150", "cebola"), move("c", "consume", "150", "100", "cebola")).summary()
        assertEquals(Triple(BatchKind.Open, Quantity.parse("150"), Quantity.parse("50")), Triple(cut.kind, cut.amount, cut.used))

        // Mudar de sítio cria um lote no destino.
        val moved = batch(move("a", "transfer", "1000", "0"), move("c", "transfer", "0", "1000"), lots = listOf(lot("c", location = "frig"))).summary()
        assertEquals(Triple(BatchKind.Transfer, Quantity.parse("1000"), "frig"), Triple(moved.kind, moved.amount, moved.locationId))

        // Mudar para um congelador é congelar, e tirar de lá é descongelar; entre outros sítios, é só mudar.
        val storages = mapOf("frig" to Storage.FRIDGE, "cong" to Storage.FREEZER)
        val storageOf = { id: String? -> storages[id] ?: Storage.AMBIENT }
        val freezing = batch(move("a", "transfer", "1000", "600"), move("f", "transfer", "0", "400"), lots = listOf(lot("a"), lot("f", location = "cong")))
        val frozen = freezing.summary(storageOf)
        assertEquals(Triple(BatchKind.Freeze, Quantity.parse("400"), listOf("a")), Triple(frozen.kind, frozen.amount, frozen.lotIds))
        val thawing = batch(move("f", "transfer", "400", "0"), move("t", "transfer", "0", "400"), lots = listOf(lot("f", location = "cong"), lot("t", location = "frig")))
        assertEquals(BatchKind.Thaw, thawing.summary(storageOf).kind)
        assertEquals(BatchKind.Transfer, moved.kind)

        // Arrumar a lista mexe em vários produtos; por presença, não há quantidade.
        val applied = batch(move("a", "purchase", "0", "1000"), move("s", "purchase", "0", null, product = "sal")).summary()
        assertEquals(BatchKind.Purchase to listOf("leite", "sal"), applied.kind to applied.productIds)
        assertNull(applied.amount)
        assertNull(batch(move("s", "consume", null, "0", product = "sal")).summary().amount)

        assertEquals(Quantity.parse("-200"), batch(move("a", "adjust", "1000", "800")).summary().amount)
        assertEquals(BatchKind.Cook, batch(move("a", "consume", "1000", "500"), recipe = "r").summary().kind)
    }
}
