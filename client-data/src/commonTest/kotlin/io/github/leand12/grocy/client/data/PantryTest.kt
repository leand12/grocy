package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.CategoryDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.settings.SettingsDto
import io.github.leand12.grocy.stock.BatchDto
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotPreservation
import io.github.leand12.grocy.stock.MovementDto
import io.github.leand12.grocy.stock.canUseAutomatically
import io.github.leand12.grocy.sync.SyncProductUnitDto
import io.github.leand12.grocy.units.Quantity
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class PantryTest {

    private val units = listOf(
        UnitDto("ml", "ml", "mililitro", null, "ml", "volume", "1", true, true, 0),
        UnitDto("l", "l", "litro", null, "L", "volume", "1000", false, true, 1),
        UnitDto("g", "g", "grama", null, "g", "mass", "1", true, true, 2),
        UnitDto("pc", "pc", "unidade", null, "un", "count", "1", true, true, 3),
    ).associateBy { it.id }

    private fun product(id: String, dimension: String = "volume", unit: String = "l", minStock: String? = null, presence: Boolean = false, keep: Boolean = false, archived: Boolean = false, image: String? = null) =
        ProductDto(
            id, id, null, null, null, dimension, if (presence) "presence" else "quantity", unit, minStock, keep, image, archived,
        )

    private fun lot(
        id: String,
        product: String = "leite",
        qty: String? = "1000",
        due: String? = null,
        opened: String? = null,
        purchased: String? = null,
        barcode: String? = null,
        storage: String = Storage.AMBIENT,
        source: String? = null,
    ) = LotDto(id, product, storage, qty, due, opened, purchased, null, barcode, null, null, source, null)

    private fun barcode(id: String, product: String = "leite", pack: String? = null, image: String? = null) = BarcodeDto(id, product, "560$id", null, null, pack, image)

    private fun house(products: List<ProductDto>, lots: List<LotDto> = emptyList(), barcodes: List<BarcodeDto> = emptyList(), dueSoonDays: Int = 5) = House(
        units = units,
        products = products.associateBy { it.id },
        lots = lots.associateBy { it.id },
        barcodes = barcodes.associateBy { it.id },
        settings = SettingsDto(dueSoonDays),
    )

    @Test
    fun `a abertura antecipa o sítio guardado no lote`() {
        val milk = product("leite").copy(profileKey = Profiles.CHILLED)
        val home = house(listOf(milk))
        val saved = LotPreservation(profileKey = Profiles.AFTER_OPEN, openStorage = Storage.FRIDGE, openingQty = "1000")
        val pack = lot("pacote", barcode = "1").copy(preservation = saved)
        assertEquals(OpeningPreview(Storage.AMBIENT, Storage.FRIDGE, null, true), pack.openingPreview())
        assertEquals(24, home.openInput(milk, pack, null, null, 24)?.afterOpenHours)
        assertNull(home.openInput(milk, pack, null, null, 0))
        // No Congelador, abrir não muda de sítio
        assertEquals(Storage.FREEZER, pack.copy(storage = Storage.FREEZER).openingPreview().to)
        // No fresco inteiro, só a parte cortada de um lote sem código vai para o frio
        val whole = pack.copy(preservation = saved.copy(profileKey = Profiles.WHOLE, afterOpenHours = 12))
        assertEquals(OpeningPreview(Storage.AMBIENT, Storage.AMBIENT, 12, false), whole.openingPreview())
        assertEquals(Storage.FRIDGE, whole.copy(barcodeId = null).openingPreview().to)
    }

    @Test
    fun `o filtro da despensa mostra só os ramos úteis e mantém a seleção até a limpar`() {
        fun category(id: String, parent: String? = null) = CategoryDto(id, id, 0, parent, null, null, null, null)
        val home = house(
            listOf(
                product("leite").copy(categoryId = "frescos"),
                product("magro").copy(parentId = "leite"),
                product("água").copy(categoryId = "bebidas"),
                product("óleo", archived = true).copy(categoryId = "óleos"),
            ),
            listOf(lot("pacote", "magro", storage = Storage.FRIDGE), lot("garrafa", "água", qty = "0"), lot("antigo", "óleo")),
        ).copy(categories = listOf(
            category("bebidas"), category("laticínios"), category("leites", "laticínios"),
            category("frescos", "leites"), category("queijos", "laticínios"), category("óleos"),
        ).associateBy { it.id })
        fun options(place: String? = null, empty: Boolean = false, selected: String? = null) =
            home.pantryCategories(place, empty, selected).map { it.id }
        val milk = listOf("laticínios", "leites", "frescos")
        assertEquals(milk, options())
        assertEquals(milk, options(Storage.FRIDGE, empty = true))
        assertEquals(listOf("bebidas") + milk, options(empty = true))
        assertTrue(options(Storage.FREEZER).isEmpty())
        assertEquals(milk, options(Storage.FREEZER, selected = "frescos"))
        assertEquals(6, home.categoryTree().size)
    }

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
        // O lote guarda a unidade de abertura do código quando entra.
        val packs = lot("b", qty = "2000", barcode = "pacote").copy(preservation = LotPreservation(openingQty = "1000"))
        assertEquals(Quantity.parse("1000"), house.quickAmount(milk, packs))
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
    fun `gastei fica na unidade de abri, e um pacote abaixo de 1 kg gasta-se em g`() {
        val kg = UnitDto("kg", "kg", "quilograma", null, "kg", "mass", "1000", false, true, 4)
        val penne = product("massa", dimension = "mass", unit = "kg")
        val home = House(units = units + ("kg" to kg), products = mapOf("massa" to penne), settings = SettingsDto(5))
        fun pack(id: String, qty: String) = lot(id, "massa", qty = qty, barcode = id).copy(preservation = LotPreservation(openingQty = qty))

        // "Abri 500 g" e "Gastei 350 g", e não 0,35 kg.
        val small = pack("500", "500")
        assertEquals("g", home.openUnit(penne, small)?.id)
        assertEquals("500" to "350", home.openInput(penne, small, null, Quantity.parse("350"))?.let { it.qty to it.usedQty })
        // Um pacote de 1 kg mostra-se em kg, e gasta-se em kg.
        val big = pack("1000", "1000")
        assertEquals("kg", home.openUnit(penne, big)?.id)
        assertEquals("1000" to "350", home.openInput(penne, big, null, Quantity.parse("0.35"))?.let { it.qty to it.usedQty })
        // No congelador, na base, mesmo num saco de 1 kg; e um lote solto, na de visualização.
        assertEquals("g", home.openUnit(penne, big.copy(storage = Storage.FREEZER))?.id)
        assertEquals("kg", home.openUnit(penne, lot("solto", "massa", qty = "600"))?.id)
    }

    @Test
    fun `gastar e abrir agrupam os lotes pela embalagem e pelo sítio, e gastar acaba primeiro os abertos`() {
        val milk = product("leite")
        val lots = listOf(
            lot("agros-frigorifico", barcode = "agros", storage = Storage.FRIDGE, due = "2026-12-20"),
            lot("mimosa-frigorifico-1", barcode = "mimosa", storage = Storage.FRIDGE, due = "2026-12-14"),
            lot("mimosa-frigorifico-2", barcode = "mimosa", storage = Storage.FRIDGE, due = "2026-12-18"),
            lot("mimosa-despensa", barcode = "mimosa", storage = Storage.AMBIENT, due = "2026-12-30"),
        )
        fun ids(groups: List<List<LotDto>>) = groups.map { group -> group.map { it.id } }
        // Os grupos vêm pela ordem de uso; dentro do grupo, decide também a ordem de uso.
        val expected = listOf(listOf("mimosa-frigorifico-1", "mimosa-frigorifico-2"), listOf("agros-frigorifico"), listOf("mimosa-despensa"))
        val closed = house(listOf(milk), lots)
        assertEquals(expected, ids(closed.consumeGroups("leite")))
        assertEquals(expected, ids(closed.openGroups("leite")))

        // Com um aberto, gastar acaba-o sem perguntar; abrir continua a escolher entre os fechados.
        val opened = house(listOf(milk), lots + lot("aberto", barcode = "agros", storage = Storage.FRIDGE, opened = "2026-12-10"))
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
        assertTrue(attention.expired.isEmpty())
        assertTrue(attention.dueSoon.isEmpty())
        assertEquals(listOf("passou", "farinha", "fim-do-aviso"), attention.checks.map { it.id })
        // O leite tem 2,6 L, acima do mínimo de 2 L; o tomilho "há". Só falta o sal.
        assertEquals(listOf("sal"), attention.missing.map { it.id })

        val fewer = house.copy(lots = house.lots - "depois-do-aviso" - "fim-do-aviso")
        assertEquals(listOf("leite", "sal"), fewer.attention(today).missing.map { it.id })
    }

    @Test
    fun `o rótulo mantém a precisão e apenas a preferência admite mês ou ano`() {
        assertEquals(LabelDate("2028-02-29", "best_before", "month"), parseLabelDate("02/2028", "best_before"))
        assertEquals("02/2028", parseLabelDate("02/2028", "best_before")?.text())
        assertEquals("2027-12-31", parseLabelDate("2027", "best_before")?.date)
        assertNull(parseLabelDate("2027", "use_by"))
        assertNull(parseLabelDate("12/2027", "unknown"))
        assertNull(parseLabelDate("29/02/2027", "use_by"))
        assertEquals("2027-01-03", parseLabelDate("3/1/2027", "use_by")?.date)
        assertEquals("skip", LabelDate().mode)
    }

    @Test
    fun `ainda está bom dispensa o lembrete que chegou ou confirma as condições, e o resto do lote vai como está`() {
        val today = LocalDate(2026, 11, 30)
        val home = house(listOf(product("carne", dimension = "mass", unit = "g")))
        fun with(p: LotPreservation, storage: String = Storage.FRIDGE) = lot("carne", "carne", purchased = "2026-11-28", barcode = "b", storage = storage).copy(
            storeId = "talho", note = "para o arroz", price = "3.20", pricePerQty = "500", preservation = p,
        )
        fun recheck(p: LotPreservation, storage: String = Storage.FRIDGE) = home.recheck(with(p, storage), today)
        val passed = with(LotPreservation(profileKey = Profiles.COUNTER, reviewOn = "2026-11-29", dueReason = "review"))
        assertEquals(Recheck.Review, home.recheck(passed, today))
        assertEquals(Recheck.Review, recheck(LotPreservation(reviewOn = "2026-11-30")))
        assertNull(recheck(LotPreservation(reviewOn = "2026-12-01")))
        assertEquals(Recheck.Conditions, recheck(LotPreservation(issue = "verify")))
        assertEquals(Recheck.Conditions, recheck(LotPreservation(issue = "verify", requiredStorage = Storage.FRIDGE)))
        // Levado para o Congelador quando já não se podia contar com ele: ainda pede frio, e o servidor recusa confirmar ali.
        assertNull(recheck(LotPreservation(issue = "verify", requiredStorage = Storage.FRIDGE), storage = Storage.FREEZER))
        // Mudar de sítio ou registar o rótulo fazem-se no lote.
        assertNull(recheck(LotPreservation(issue = "storage", reviewOn = "2026-11-29")))
        assertNull(recheck(LotPreservation(labelDate = "2026-11-29", labelKind = "unknown")))

        val input = home.recheckInput(passed, today)!!
        assertEquals(true, input.skipReview)
        assertFalse(input.verifyConditions)
        assertEquals(listOf("2026-11-28", "talho", "b", "para o arroz", "3.20", "500"), listOf(input.purchasedOn, input.storeId, input.barcodeId, input.note, input.price, input.pricePerQty))
        // Sem data nem modo, o servidor não mexe no rótulo; sem produto, o lote fica no mesmo.
        assertNull(input.dueDate)
        assertNull(input.dateMode)
        assertNull(input.productId)
        assertEquals(true, home.recheckInput(with(LotPreservation(issue = "verify")), today)?.verifyConditions)
    }

    @Test
    fun `o Hoje separa limites, instruções e revisões, incluindo lotes sem data`() {
        val today = LocalDate(2026, 11, 30)
        val now = Instant.parse("2026-11-30T12:00:00Z")
        fun dated(id: String, date: String, reason: String) = lot(id, due = date)
            .copy(preservation = LotPreservation(labelKind = reason, labelDate = date, dueReason = reason))
        val house = house(listOf(product("leite")), listOf(
            dated("ontem", "2026-11-29", "use_by"),
            dated("hoje", "2026-11-30", "use_by"),
            dated("preferência", "2026-11-29", "best_before"),
            dated("amanhã", "2026-12-01", "review"),
            lot("horas", due = "2026-11-30").copy(preservation = LotPreservation(instructionUntil = now.toString(), dueReason = "open")),
            lot("lugar").copy(preservation = LotPreservation(issue = "storage")),
            lot("dispensado").copy(preservation = LotPreservation(dateSkipped = true)),
        ))
        val attention = house.attention(today, now)
        assertEquals(listOf("ontem", "horas"), attention.expired.map { it.id })
        assertEquals(listOf("hoje"), attention.dueSoon.map { it.id })
        assertEquals(setOf("lugar", "preferência"), attention.checks.map { it.id }.toSet())
    }

    @Test
    fun `o lote fora de prazo continua disponível para deitar fora mas não cobre o mínimo`() {
        val today = LocalDate(2026, 11, 30)
        val now = Instant.parse("2026-11-30T12:00:00Z")
        val expired = lot("antigo", opened = "2026-11-29", barcode = "A")
            .copy(preservation = LotPreservation(instructionUntil = now.toString()))
        val good = lot("novo", barcode = "B")
        val milk = product("leite", minStock = "1500")
        val house = house(listOf(milk), listOf(expired, good))
        assertEquals(Quantity.parse("2000"), house.total("leite"))
        assertEquals(listOf(milk), house.attention(today, now).missing)
        assertEquals(listOf(expired), house.consumeGroups("leite").flatten())
        assertEquals(listOf(good), house.consumeGroups("leite") { it.canUseAutomatically(today.toString(), now) }.flatten())
    }

    @Test
    fun `o lote conserva a unidade interior e uma abertura sem hora conta como aberto`() {
        val milk = product("leite")
        val code = barcode("pack", pack = "6000").copy(openingQty = "1000")
        val old = lot("antigo", barcode = code.id).copy(preservation = LotPreservation(openingQty = "500", openingUnknown = true))
        val house = house(listOf(milk), listOf(old), listOf(code))
        assertTrue(old.isOpen)
        assertEquals(Quantity.parse("500"), house.quickAmount(milk, old))
        // Mesmo que o código diga agora outra coisa
        assertEquals(Quantity.parse("500"), house.openingUnit(milk, old))
        assertTrue(house.openGroups(milk.id).isEmpty())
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
        val moved = batch(move("a", "transfer", "1000", "0"), move("c", "transfer", "0", "1000"), lots = listOf(lot("c", storage = Storage.FRIDGE))).summary()
        assertEquals(Triple(BatchKind.Transfer, Quantity.parse("1000"), Storage.FRIDGE), Triple(moved.kind, moved.amount, moved.storage))

        // Congelar e descongelar também são mudar de sítio, com o destino e o que saiu dos lotes de onde se tirou.
        val frozen = batch(move("a", "transfer", "1000", "600"), move("f", "transfer", "0", "400"), lots = listOf(lot("a"), lot("f", storage = Storage.FREEZER))).summary()
        assertEquals(listOf(BatchKind.Transfer, Quantity.parse("400"), Storage.FREEZER, listOf("a")), listOf(frozen.kind, frozen.amount, frozen.storage, frozen.lotIds))
        val thawing = batch(move("f", "transfer", "400", "0"), move("t", "transfer", "0", "400"), lots = listOf(lot("f", storage = Storage.FREEZER), lot("t", storage = Storage.FRIDGE))).summary()
        assertEquals(BatchKind.Transfer to Storage.FRIDGE, thawing.kind to thawing.storage)

        // Arrumar a lista mexe em vários produtos; por presença, não há quantidade.
        val applied = batch(move("a", "purchase", "0", "1000"), move("s", "purchase", "0", null, product = "sal")).summary()
        assertEquals(BatchKind.Purchase to listOf("leite", "sal"), applied.kind to applied.productIds)
        assertNull(applied.amount)
        assertNull(batch(move("s", "consume", null, "0", product = "sal")).summary().amount)

        assertEquals(Quantity.parse("-200"), batch(move("a", "adjust", "1000", "800")).summary().amount)
        assertEquals(BatchKind.Cook, batch(move("a", "consume", "1000", "500"), recipe = "r").summary().kind)
    }
}
