package io.github.leand12.grocy

import io.github.leand12.grocy.catalog.ArchivedRequest
import io.github.leand12.grocy.catalog.BarcodeDto
import io.github.leand12.grocy.catalog.BarcodeInput
import io.github.leand12.grocy.catalog.BarcodeLookupDto
import io.github.leand12.grocy.catalog.CategoryDetailDto
import io.github.leand12.grocy.catalog.CategoryDto
import io.github.leand12.grocy.catalog.CategoryInput
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.LocationRuleInput
import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.catalog.NamedItemInput
import io.github.leand12.grocy.catalog.ProductDetailDto
import io.github.leand12.grocy.catalog.ProductDto
import io.github.leand12.grocy.catalog.ProductInput
import io.github.leand12.grocy.catalog.ProductUnitDto
import io.github.leand12.grocy.catalog.ProductUnitInput
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.catalog.UnitInput
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class CatalogTest {

    @Test
    fun `localizações e lojas`() = catalogTest {
        for (path in listOf("/locations", "/stores")) {
            val created = post(path, NamedItemInput("Despensa", sortOrder = 2))
            assertEquals(HttpStatusCode.Created, created.status, path)
            val item = created.body<NamedItemDto>()

            assertError(HttpStatusCode.Conflict, "duplicate", post(path, NamedItemInput(" despensa ")))
            assertError(HttpStatusCode.BadRequest, "invalid_name", post(path, NamedItemInput("   ")))
            // Só as localizações têm tipo de armazenamento, e sem ele são ambient
            val storage = if (path == "/locations") "ambient" else null
            assertEquals(NamedItemDto(item.id, "Despensa grande", 1, storage), put("$path/${item.id}", NamedItemInput("Despensa grande", 1)).body<NamedItemDto>())
            assertEquals(listOf("Despensa grande"), get(path).body<List<NamedItemDto>>().map { it.name })

            assertEquals(HttpStatusCode.NoContent, delete("$path/${item.id}").status)
            assertEquals(HttpStatusCode.NotFound, delete("$path/${item.id}").status)
        }
    }

    @Test
    fun `o tipo de armazenamento de uma localização`() = catalogTest {
        val freezer = post("/locations", NamedItemInput("Congelador", storage = "freezer")).body<NamedItemDto>()
        assertEquals("freezer", freezer.storage)
        assertEquals("fridge", put("/locations/${freezer.id}", NamedItemInput("Congelador", storage = "fridge")).body<NamedItemDto>().storage)
        // Editar substitui tudo: sem tipo, volta a ambient
        assertEquals("ambient", put("/locations/${freezer.id}", NamedItemInput("Congelador")).body<NamedItemDto>().storage)
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/locations", NamedItemInput("Cave", storage = "cave")))
    }

    @Test
    fun `categorias em árvore, com regras e sugestões`() = catalogTest {
        val created = post("/categories", CategoryInput("Legumes e vegetais", sortOrder = 2))
        assertEquals(HttpStatusCode.Created, created.status)
        val vegetables = created.body<CategoryDetailDto>().category
        val tubers = category(CategoryInput("Tubérculos", parentId = vegetables.id))
        assertEquals(vegetables.id, tubers.parentId)

        assertError(HttpStatusCode.Conflict, "duplicate", post("/categories", CategoryInput(" tubérculos ")))
        assertError(HttpStatusCode.BadRequest, "invalid_name", post("/categories", CategoryInput("   ")))
        assertError(HttpStatusCode.BadRequest, "invalid_reference", post("/categories", CategoryInput("Raízes", parentId = UUID.randomUUID().toString())))

        // Sem ciclos: nem dentro de si própria, nem dentro de uma filha
        assertError(HttpStatusCode.BadRequest, "category_cycle", put("/categories/${vegetables.id}", CategoryInput("Legumes e vegetais", parentId = vegetables.id)))
        assertError(HttpStatusCode.BadRequest, "category_cycle", put("/categories/${vegetables.id}", CategoryInput("Legumes e vegetais", parentId = tubers.id)))

        // A unidade sugerida precisa da dimensão, e tem de ser dela
        val grams = unitId("g")
        assertError(HttpStatusCode.BadRequest, "invalid_value", put("/categories/${tubers.id}", CategoryInput("Tubérculos", displayUnitId = grams)))
        assertError(
            HttpStatusCode.BadRequest,
            "invalid_value",
            put("/categories/${tubers.id}", CategoryInput("Tubérculos", dimension = "volume", displayUnitId = grams)),
        )

        // Uma regra por evento, eventos conhecidos e dias positivos
        val twice = listOf(DueRuleInput("ambient", 30), DueRuleInput("ambient", 45))
        assertError(HttpStatusCode.BadRequest, "invalid_rule", put("/categories/${tubers.id}", CategoryInput("Tubérculos", dueRules = twice)))
        assertError(HttpStatusCode.BadRequest, "invalid_rule", put("/categories/${tubers.id}", CategoryInput("Tubérculos", dueRules = listOf(DueRuleInput("cook", 2)))))
        assertError(HttpStatusCode.BadRequest, "invalid_rule", put("/categories/${tubers.id}", CategoryInput("Tubérculos", dueRules = listOf(DueRuleInput("open", -1)))))

        val pantry = post("/locations", NamedItemInput("Despensa")).body<NamedItemDto>().id
        val full = CategoryInput(
            "Tubérculos",
            parentId = vegetables.id,
            dueKind = "best_before",
            dimension = "mass",
            displayUnitId = grams,
            stockMode = "quantity",
            dueRules = listOf(DueRuleInput("open", null), DueRuleInput("ambient", 30)),
            locationRules = listOf(LocationRuleInput("purchase", pantry)),
        )
        val saved = put("/categories/${tubers.id}", full).body<CategoryDetailDto>()
        assertEquals(CategoryDto(tubers.id, "Tubérculos", 0, vegetables.id, "best_before", "mass", grams, "quantity"), saved.category)
        // Pela ordem dos eventos; "sem validade" ao abrir é uma regra, e não herdar
        assertEquals(listOf(DueRuleInput("ambient", 30), DueRuleInput("open", null)), saved.dueRules)
        assertEquals(listOf(LocationRuleInput("purchase", pantry)), saved.locationRules)

        // Um evento que deixa de vir passa a herdar
        val fewer = put("/categories/${tubers.id}", full.copy(dueRules = listOf(DueRuleInput("ambient", 45)), locationRules = emptyList()))
        assertEquals(listOf(DueRuleInput("ambient", 45)) to emptyList<LocationRuleInput>(), fewer.body<CategoryDetailDto>().let { it.dueRules to it.locationRules })
        assertEquals(listOf("Tubérculos", "Legumes e vegetais"), get("/categories").body<List<CategoryDetailDto>>().map { it.category.name })
    }

    @Test
    fun `a sugestão copia-se só ao criar a raiz e sobrevive à edição num cliente antigo`() = catalogTest {
        val dairy = category(CategoryInput("Laticínios", profileKey = Profiles.CHILLED))
        val milkCategory = category(CategoryInput("Leite", parentId = dairy.id))
        val input = milk().copy(categoryId = milkCategory.id)
        val product = createProduct(input).product
        assertEquals(Profiles.CHILLED, product.profileKey)
        val path = "/categories/${dairy.id}"
        val oldInput = CategoryInput("Laticínios e ovos")
        assertEquals(Profiles.CHILLED, put(path, oldInput).body<CategoryDetailDto>().category.profileKey)
        put(path, oldInput.copy(profileKey = Profiles.AFTER_OPEN))
        val newProduct = createProduct(input.copy(name = "Leite magro")).product
        assertEquals(Profiles.AFTER_OPEN, newProduct.profileKey)
        assertEquals(Profiles.MANUAL, createProduct(input.copy(name = "Leite em pó", profileKey = Profiles.MANUAL)).product.profileKey)
        val food = "/products/${product.id}"
        assertEquals(Profiles.CHILLED, get(food).body<ProductDetailDto>().product.profileKey)
        assertEquals(Profiles.CHILLED, put(food, input.copy(categoryId = null)).body<ProductDetailDto>().product.profileKey)
        assertNull(put(food, input.copy(updatePreservation = true)).body<ProductDetailDto>().product.profileKey)
        assertNull(put(path, oldInput.copy(updatePreservation = true)).body<CategoryDetailDto>().category.profileKey)
        assertError(HttpStatusCode.BadRequest, "invalid_profile", put(path, oldInput.copy(profileKey = "outro")))
        assertError(HttpStatusCode.BadRequest, "invalid_profile", post("/products", cream().copy(profileKey = "outro")))
    }

    @Test
    fun `ao apagar o pai só seguem as regras de conservação que se herdavam`() = catalogTest {
        val parent = createProduct(milk().copy(profileKey = Profiles.AFTER_OPEN, dueKind = "best_before")).product
        val child = cream().copy(parentId = parent.id)
        val inherited = createProduct(child).product
        val own = createProduct(child.copy(name = "Natas frescas", profileKey = Profiles.CHILLED)).product
        assertNull(inherited.profileKey)
        assertEquals(HttpStatusCode.NoContent, delete("/products/${parent.id}").status)
        val released = get("/products/${inherited.id}").body<ProductDetailDto>()
        assertEquals(Profiles.AFTER_OPEN, released.product.profileKey)
        assertEquals(listOf(DueRuleInput("ambient", 90)), released.dueRules)
        val separate = get("/products/${own.id}").body<ProductDetailDto>()
        assertEquals(Profiles.CHILLED, separate.product.profileKey)
        assertNull(separate.product.dueKind)
        assertTrue(separate.dueRules.isEmpty())
    }

    @Test
    fun `as instruções e a unidade de abertura pertencem ao código e chegam ao telemóvel`() = catalogTest {
        val dairy = category(CategoryInput("Laticínios", profileKey = Profiles.CHILLED))
        val product = createProduct(milk().copy(categoryId = dairy.id)).product
        val path = "/products/${product.id}/barcodes"
        val oldInput = BarcodeInput("123", packQty = "4000")
        val input = oldInput.copy(profileKey = Profiles.AFTER_OPEN, afterOpenHours = 24, afterThawHours = 12, openingQty = "1000")
        val code = post(path, input).body<BarcodeDto>()
        assertEquals(Profiles.AFTER_OPEN, code.profileKey)
        assertEquals(24, code.afterOpenHours)
        assertEquals(12, code.afterThawHours)
        assertEquals("1000", code.openingQty)
        val full = pull(0)
        assertEquals(listOf(dairy), full.categories)
        assertEquals(listOf(product), full.products)
        assertEquals(listOf(code), full.barcodes)
        assertEquals(code, put("$path/${code.id}", oldInput).body<BarcodeDto>())
        val cleared = put("$path/${code.id}", oldInput.copy(updatePreservation = true)).body<BarcodeDto>()
        assertEquals(code.copy(profileKey = null, afterOpenHours = null, afterThawHours = null, openingQty = null), cleared)
        assertEquals(listOf(cleared), pull(full.head).barcodes)
        assertError(HttpStatusCode.BadRequest, "invalid_profile", post(path, input.copy(profileKey = "outro")))
        assertError(HttpStatusCode.BadRequest, "invalid_rule", post(path, input.copy(afterOpenHours = 0)))
        assertError(HttpStatusCode.BadRequest, "invalid_rule", post(path, input.copy(afterThawHours = -1)))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post(path, input.copy(openingQty = "300")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post(path, input.copy(packQty = null)))
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/products/${eggs.id}/barcodes", input.copy(code = "124")))
    }

    @Test
    fun `apagar uma categoria passa as filhas e os produtos para a de cima`() = catalogTest {
        val vegetables = category(CategoryInput("Legumes e vegetais"))
        val tubers = category(CategoryInput("Tubérculos", parentId = vegetables.id, dueRules = listOf(DueRuleInput("ambient", 30))))
        val potatoes = category(CategoryInput("Batatas", parentId = tubers.id))
        val milk = createProduct(milk().copy(categoryId = tubers.id)).product.id

        assertEquals(HttpStatusCode.NoContent, delete("/categories/${tubers.id}").status)
        assertEquals(vegetables.id, categories().getValue(potatoes.id).parentId)
        assertEquals(vegetables.id, get("/products/$milk").body<ProductDetailDto>().product.categoryId)

        // Numa raiz, ficam sem categoria
        delete("/categories/${vegetables.id}")
        assertNull(categories().getValue(potatoes.id).parentId)
        assertNull(get("/products/$milk").body<ProductDetailDto>().product.categoryId)
        assertEquals(HttpStatusCode.NotFound, delete("/categories/${vegetables.id}").status)
    }

    @Test
    fun `as regras do produto substituem-se no PUT`() = catalogTest {
        val fridge = post("/locations", NamedItemInput("Frigorífico")).body<NamedItemDto>().id
        val input = milk().copy(
            dueKind = "use_by",
            dueRules = listOf(DueRuleInput("ambient", 90), DueRuleInput("open", 3)),
            locationRules = listOf(LocationRuleInput("purchase", fridge), LocationRuleInput("open", null)),
        )
        val created = createProduct(input)
        assertEquals("use_by", created.product.dueKind)
        assertEquals(input.dueRules to input.locationRules, created.dueRules to created.locationRules)

        val updated = put("/products/${created.product.id}", input.copy(dueKind = null, dueRules = listOf(DueRuleInput("open", 4)))).body<ProductDetailDto>()
        assertNull(updated.product.dueKind)
        assertEquals(listOf(DueRuleInput("open", 4)), updated.dueRules)
        assertError(HttpStatusCode.BadRequest, "invalid_rule", put("/products/${created.product.id}", input.copy(locationRules = listOf(LocationRuleInput("cook", fridge)))))

        // Apagar a localização apaga as regras que a usam
        delete("/locations/$fridge")
        assertEquals(listOf(LocationRuleInput("open", null)), get("/products/${created.product.id}").body<ProductDetailDto>().locationRules)
    }

    @Test
    fun `variedades`() = catalogTest {
        val tubers = category(CategoryInput("Tubérculos"))
        val potato = createProduct(
            ProductInput("Batata", categoryId = tubers.id, dimension = "mass", displayUnitId = unitId("g"), dueRules = listOf(DueRuleInput("ambient", 45))),
        ).product
        put("/products/${potato.id}/units/${unitId("pc")}", ProductUnitInput("1", "150"))

        // Uma variedade nova já converte pela conversão do pai: mostra-se à unidade
        val purple = createProduct(ProductInput("Batata roxa", parentId = potato.id, dimension = "mass", displayUnitId = unitId("pc"))).product
        assertEquals(potato.id to null, purple.parentId to purple.categoryId)

        val grams = unitId("g")
        fun variety(name: String) = ProductInput(name, parentId = potato.id, dimension = "mass", displayUnitId = grams)
        assertError(HttpStatusCode.BadRequest, "invalid_category", post("/products", variety("Batata branca").copy(categoryId = tubers.id)))
        assertError(HttpStatusCode.BadRequest, "invalid_parent", post("/products", variety("Batata neta").copy(parentId = purple.id)))
        assertError(HttpStatusCode.BadRequest, "invalid_parent", post("/products", variety("Batata à unidade").copy(dimension = "count", displayUnitId = unitId("pc"))))
        assertError(HttpStatusCode.BadRequest, "invalid_parent", post("/products", variety("Batata a granel").copy(stockMode = "presence")))
        assertError(HttpStatusCode.BadRequest, "invalid_parent", post("/products", variety("Batata órfã").copy(parentId = UUID.randomUUID().toString())))

        // Um pai com variedades não passa a variedade, nem muda de modo
        val rice = createProduct(ProductInput("Arroz", dimension = "mass", displayUnitId = unitId("g"))).product
        val potatoInput = ProductInput("Batata", categoryId = tubers.id, dimension = "mass", displayUnitId = unitId("g"))
        assertError(HttpStatusCode.BadRequest, "invalid_parent", put("/products/${potato.id}", potatoInput.copy(categoryId = null, parentId = rice.id)))
        assertError(HttpStatusCode.Conflict, "stock_mode_locked", put("/products/${potato.id}", potatoInput.copy(stockMode = "presence")))

        // A conversão do pai é usada pela variedade; sair do pai também
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/${potato.id}/units/${unitId("pc")}"))
        val purpleInput = ProductInput("Batata roxa", parentId = potato.id, dimension = "mass", displayUnitId = unitId("pc"))
        assertError(HttpStatusCode.Conflict, "unit_in_use", put("/products/${purple.id}", purpleInput.copy(parentId = null)))

        // Apagar o pai solta as variedades, que guardam o que herdavam dele
        assertEquals(HttpStatusCode.NoContent, delete("/products/${potato.id}").status)
        val released = get("/products/${purple.id}").body<ProductDetailDto>()
        assertEquals(null to tubers.id, released.product.parentId to released.product.categoryId)
        assertEquals(listOf(ProductUnitDto(unitId("pc"), "1", "150")), released.units)
        assertEquals(listOf(DueRuleInput("ambient", 45)), released.dueRules)
    }

    @Test
    fun `criar produtos valida unidades, quantidades e modos`() = catalogTest {
        val milk = createProduct(milk())
        assertEquals("2000" to "quantity", milk.product.minStock to milk.product.stockMode)

        assertError(HttpStatusCode.BadRequest, "unit_not_convertible", post("/products", cream(displayUnitId = unitId("kg"))))
        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/products", cream().copy(dimension = "peso")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/products", cream().copy(minStock = "0.0001")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/products", cream().copy(minStock = "-5")))
        assertError(HttpStatusCode.BadRequest, "invalid_min_stock", post("/products", cream().copy(stockMode = "presence", minStock = "1")))
        assertError(HttpStatusCode.BadRequest, "invalid_keep_in_stock", post("/products", cream().copy(keepInStock = true)))
        assertError(HttpStatusCode.BadRequest, "invalid_id", post("/products", cream().copy(categoryId = "não é um id")))
        assertError(HttpStatusCode.BadRequest, "invalid_reference", post("/products", cream().copy(categoryId = UUID.randomUUID().toString())))
        assertError(HttpStatusCode.Conflict, "duplicate", post("/products", milk().copy(name = "leite MEIO-GORDO")))

        val thyme = createProduct(
            ProductInput("Tomilho seco", dimension = "mass", stockMode = "presence", keepInStock = true, displayUnitId = unitId("g")),
        )
        assertTrue(thyme.product.keepInStock)
    }

    @Test
    fun `a dimensão só muda enquanto não há quantidades na unidade base`() = catalogTest {
        val id = createProduct(cream(dimension = "mass", displayUnitId = unitId("g"))).product.id
        assertEquals("volume", put("/products/$id", cream()).body<ProductDetailDto>().product.dimension)

        post("/products/$id/barcodes", BarcodeInput("5600000000017", packQty = "200"))
        assertError(
            HttpStatusCode.Conflict,
            "dimension_locked",
            put("/products/$id", cream(dimension = "mass", displayUnitId = unitId("g"))),
        )
    }

    @Test
    fun `o modo de stock só muda sem stock em casa`() = catalogTest {
        val id = createProduct(milk()).product.id
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, qty) VALUES ('$id', 'quantity', 1000)")
        val byPresence = milk().copy(stockMode = "presence", minStock = null, keepInStock = true)
        assertError(HttpStatusCode.Conflict, "stock_mode_locked", put("/products/$id", byPresence))

        db.sql("UPDATE stock_lot SET qty = 0")
        assertEquals("presence", put("/products/$id", byPresence).body<ProductDetailDto>().product.stockMode)
    }

    @Test
    fun `códigos de barras de várias marcas`() = catalogTest {
        val id = createProduct(milk()).product.id
        val mimosa = post("/products/$id/barcodes", BarcodeInput("5601234000001", brand = "Mimosa", packQty = "1000"))
            .also { assertEquals(HttpStatusCode.Created, it.status) }.body<BarcodeDto>()
        val agros = post("/products/$id/barcodes", BarcodeInput(" 5601234000002 ", brand = "Agros", packQty = "1000")).body<BarcodeDto>()
        assertEquals(listOf("5601234000001", "5601234000002"), get("/products/$id").body<ProductDetailDto>().barcodes.map { it.code })

        // Um código só pode ser de um produto, e o erro diz de qual
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val taken = post("/products/$eggs/barcodes", BarcodeInput("5601234000001"))
        assertError(HttpStatusCode.Conflict, "barcode_taken", taken)
        assertTrue("Leite meio-gordo" in taken.bodyAsText())
        assertError(HttpStatusCode.BadRequest, "invalid_barcode", post("/products/$id/barcodes", BarcodeInput("560 123")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/products/$id/barcodes", BarcodeInput("5601234000003", packQty = "0")))

        val lookup = get("/barcodes/5601234000001").body<BarcodeLookupDto>()
        assertEquals("Leite meio-gordo" to "Mimosa", lookup.product.name to lookup.barcode.brand)
        assertError(HttpStatusCode.NotFound, "barcode_not_found", get("/barcodes/0000000"))

        // Apagar um código
        assertEquals(HttpStatusCode.NoContent, delete("/products/$id/barcodes/${mimosa.id}").status)
        assertEquals(listOf("5601234000002"), get("/products/$id").body<ProductDetailDto>().barcodes.map { it.code })

        // Editar substitui tudo: a embalagem passa a pack de 6 e a marca fica vazia
        val edited = put("/products/$id/barcodes/${agros.id}", BarcodeInput("5601234000002", packQty = "6000")).body<BarcodeDto>()
        assertEquals("6000" to null, edited.packQty to edited.brand)

        // Uma embalagem que vai para o congelador; editar sem dizer volta a seguir o produto
        assertNull(agros.storage)
        assertEquals("freezer", put("/products/$id/barcodes/${agros.id}", BarcodeInput("5601234000002", storage = "freezer")).body<BarcodeDto>().storage)
        assertNull(put("/products/$id/barcodes/${agros.id}", BarcodeInput("5601234000002")).body<BarcodeDto>().storage)
        assertError(HttpStatusCode.BadRequest, "invalid_value", put("/products/$id/barcodes/${agros.id}", BarcodeInput("5601234000002", storage = "cave")))
        assertError(HttpStatusCode.NotFound, "barcode_not_found", put("/products/$eggs/barcodes/${agros.id}", BarcodeInput("1")))
    }

    @Test
    fun `conversões de unidades do produto`() = catalogTest {
        val packet = post("/units", UnitInput("pacote", "pacotes")).body<UnitDto>()
        val id = createProduct(ProductInput("Esparguete", dimension = "mass", displayUnitId = unitId("g"))).product.id
        val inPackets = ProductInput("Esparguete", dimension = "mass", displayUnitId = packet.id)
        assertError(HttpStatusCode.BadRequest, "unit_not_convertible", put("/products/$id", inPackets))

        assertEquals(ProductUnitDto(packet.id, "1", "500"), put("/products/$id/units/${packet.id}", ProductUnitInput("1", "500")).body<ProductUnitDto>())
        assertEquals(packet.id, put("/products/$id", inPackets).body<ProductDetailDto>().product.displayUnitId)

        // Voltar a enviar substitui a conversão
        put("/products/$id/units/${packet.id}", ProductUnitInput("1", "1000"))
        assertEquals(listOf("1000"), get("/products/$id").body<ProductDetailDto>().units.map { it.baseQty })

        assertError(HttpStatusCode.BadRequest, "redundant_conversion", put("/products/$id/units/${unitId("kg")}", ProductUnitInput("1", "1000")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", put("/products/$id/units/${packet.id}", ProductUnitInput("0", "500")))
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/$id/units/${packet.id}"))
        assertError(HttpStatusCode.NotFound, "conversion_not_found", delete("/products/$id/units/${unitId("ml")}"))
    }

    @Test
    fun `uma conversão escrita noutra unidade da dimensão fica na unidade base`() = catalogTest {
        val flour = createProduct(ProductInput("Farinha", dimension = "mass", displayUnitId = unitId("g"))).product.id

        // "1 chávena = 120 g" fica "250 ml = 120 g" e passa a servir para colheres e ml
        val stored = put("/products/$flour/units/${unitId("cup")}", ProductUnitInput("1", "120")).body<ProductUnitDto>()
        assertEquals(ProductUnitDto(unitId("ml"), "250", "120"), stored)
        val inSpoons = ProductInput("Farinha", dimension = "mass", displayUnitId = unitId("tbsp"))
        assertEquals(unitId("tbsp"), put("/products/$flour", inSpoons).body<ProductDetailDto>().product.displayUnitId)

        // Outra unidade de volume substitui a mesma conversão: há só uma por dimensão
        put("/products/$flour/units/${unitId("tbsp")}", ProductUnitInput("1", "8"))
        assertEquals(listOf(ProductUnitDto(unitId("ml"), "15", "8")), get("/products/$flour").body<ProductDetailDto>().units)

        // Apagar pela chávena apaga a conversão de volume, desde que já não esteja em uso
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/$flour/units/${unitId("cup")}"))
        put("/products/$flour", inSpoons.copy(displayUnitId = unitId("g")))
        assertEquals(HttpStatusCode.NoContent, delete("/products/$flour/units/${unitId("cup")}").status)
        assertEquals(emptyList<ProductUnitDto>(), get("/products/$flour").body<ProductDetailDto>().units)

        // Ovos: "0,06 kg = 1 ovo" fica "60 g = 1 ovo"
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        assertEquals(ProductUnitDto(unitId("g"), "60", "1"), put("/products/$eggs/units/${unitId("kg")}", ProductUnitInput("0.06", "1")).body<ProductUnitDto>())

        // Uma quantidade que arredonda a zero na base é recusada
        val tiny = post("/units", UnitInput("micrograma", dimension = "mass", toBase = "0.000001")).body<UnitDto>()
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", put("/products/$eggs/units/${tiny.id}", ProductUnitInput("0.001", "1")))
    }

    @Test
    fun `ovos ao quilo passam pela conversão para gramas`() = catalogTest {
        val id = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id
        val inKg = ProductInput("Ovos", dimension = "count", displayUnitId = unitId("kg"))
        assertError(HttpStatusCode.BadRequest, "unit_not_convertible", put("/products/$id", inKg))

        put("/products/$id/units/${unitId("g")}", ProductUnitInput("60", "1"))
        assertEquals(HttpStatusCode.OK, put("/products/$id", inKg).status)
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/$id/units/${unitId("g")}"))

        // Também conta como uso uma quantidade escrita em gramas numa lista de compras
        put("/products/$id", inKg.copy(displayUnitId = unitId("pc")))
        db.sql("INSERT INTO shopping_list (id, name) VALUES ('$LIST', 'Continente')")
        db.sql("INSERT INTO shopping_list_item (list_id, product_id, qty, unit_id) VALUES ('$LIST', '$id', 6, '${unitId("g")}')")
        assertError(HttpStatusCode.Conflict, "unit_in_use", delete("/products/$id/units/${unitId("g")}"))
    }

    @Test
    fun `unidades da casa`() = catalogTest {
        val packet = post("/units", UnitInput("pacote", "pacotes")).also { assertEquals(HttpStatusCode.Created, it.status) }.body<UnitDto>()
        assertEquals(Triple(null, null, false), Triple(packet.dimension, packet.toBase, packet.isSystem))
        val ounce = post("/units", UnitInput("onça", dimension = "mass", toBase = "28.349523")).body<UnitDto>()
        assertEquals("28.349523", ounce.toBase)

        assertError(HttpStatusCode.BadRequest, "invalid_value", post("/units", UnitInput("libra", dimension = "mass")))
        assertError(HttpStatusCode.BadRequest, "invalid_quantity", post("/units", UnitInput("libra", dimension = "mass", toBase = "453.5923701")))
        assertError(HttpStatusCode.Conflict, "duplicate", post("/units", UnitInput("Pacote")))
        assertError(HttpStatusCode.Forbidden, "system_unit", put("/units/${unitId("kg")}", UnitInput("quilo", dimension = "mass", toBase = "1000")))
        assertError(HttpStatusCode.Forbidden, "system_unit", delete("/units/${unitId("kg")}"))

        // Em uso, não se apaga nem muda de dimensão, mas pode mudar de nome
        val pasta = createProduct(ProductInput("Esparguete", dimension = "mass", displayUnitId = unitId("g"))).product.id
        put("/products/$pasta/units/${packet.id}", ProductUnitInput("1", "500"))
        assertError(HttpStatusCode.Conflict, "in_use", delete("/units/${packet.id}"))
        assertError(HttpStatusCode.Conflict, "unit_in_use", put("/units/${packet.id}", UnitInput("pacote", dimension = "count", toBase = "1")))
        assertEquals("embalagem", put("/units/${packet.id}", UnitInput("embalagem")).body<UnitDto>().name)
        assertEquals(HttpStatusCode.NoContent, delete("/units/${ounce.id}").status)
    }

    @Test
    fun `arquivar e apagar produtos`() = catalogTest {
        val milk = createProduct(milk()).product.id
        val eggs = createProduct(ProductInput("Ovos", dimension = "count", displayUnitId = unitId("pc"))).product.id

        assertTrue(put("/products/$eggs/archived", ArchivedRequest(true)).body<ProductDetailDto>().product.archived)
        assertEquals(listOf("Leite meio-gordo"), get("/products").body<List<ProductDto>>().map { it.name })
        assertEquals(listOf("Leite meio-gordo", "Ovos"), get("/products?includeArchived=true").body<List<ProductDto>>().map { it.name })
        assertFalse(put("/products/$eggs/archived", ArchivedRequest(false)).body<ProductDetailDto>().product.archived)

        // Com lotes, mesmo esgotados, só se arquiva
        db.sql("INSERT INTO stock_lot (product_id, stock_mode, qty) VALUES ('$milk', 'quantity', 0)")
        assertError(HttpStatusCode.Conflict, "product_in_use", delete("/products/$milk"))

        // Sem uso, apaga-se com os seus códigos
        post("/products/$eggs/barcodes", BarcodeInput("5609999000006"))
        assertEquals(HttpStatusCode.NoContent, delete("/products/$eggs").status)
        assertError(HttpStatusCode.NotFound, "barcode_not_found", get("/barcodes/5609999000006"))
        assertError(HttpStatusCode.NotFound, "product_not_found", get("/products/$eggs"))
    }

    @Test
    fun `o catálogo exige autenticação`() = apiTest {
        firstUserToken()
        for (path in listOf("/products", "/units", "/categories", "/locations", "/stores", "/barcodes/123")) {
            assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1$path").status, path)
        }
    }

    private companion object {
        const val LIST = "01900000-0000-7000-8000-000000000050"
    }
}

private fun catalogTest(block: suspend LoggedInApi.() -> Unit) = loggedInTest(block = block)

private suspend fun LoggedInApi.milk() =
    ProductInput("Leite meio-gordo", dimension = "volume", displayUnitId = unitId("l"), minStock = "2000", dueRules = listOf(DueRuleInput("ambient", 90)))

private suspend fun LoggedInApi.cream(dimension: String = "volume", displayUnitId: String? = null) =
    ProductInput("Natas", dimension = dimension, displayUnitId = displayUnitId ?: unitId("ml"))

private suspend fun LoggedInApi.category(input: CategoryInput): CategoryDto {
    val response = post("/categories", input)
    assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
    return response.body<CategoryDetailDto>().category
}

private suspend fun LoggedInApi.categories(): Map<String, CategoryDto> =
    get("/categories").body<List<CategoryDetailDto>>().associate { it.category.id to it.category }
