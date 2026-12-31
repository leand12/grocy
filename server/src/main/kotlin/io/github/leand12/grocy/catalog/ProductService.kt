package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.UnitDimension
import io.github.leand12.grocy.db.tables.records.ProductRecord
import io.github.leand12.grocy.db.tables.records.UnitRecord
import io.github.leand12.grocy.db.tables.references.DUE_RULE
import io.github.leand12.grocy.db.tables.references.MEAL_OVERRIDE_ENTRY
import io.github.leand12.grocy.db.tables.references.MEAL_ROTATION_ENTRY
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.db.tables.references.PRODUCT_BARCODE
import io.github.leand12.grocy.db.tables.references.PRODUCT_UNIT
import io.github.leand12.grocy.db.tables.references.RECIPE_INGREDIENT
import io.github.leand12.grocy.db.tables.references.SHOPPING_LIST_ITEM
import io.github.leand12.grocy.db.tables.references.STOCK_LOT
import io.github.leand12.grocy.db.tables.references.UNIT
import io.github.leand12.grocy.io
import io.github.leand12.grocy.notFound
import io.github.leand12.grocy.parsePositiveQuantity
import io.github.leand12.grocy.units.Conversion
import io.github.leand12.grocy.units.Quantity
import io.github.leand12.grocy.units.times
import io.ktor.http.HttpStatusCode
import org.jooq.DSLContext
import org.jooq.exception.DataAccessException
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import java.math.BigDecimal
import java.util.UUID

/**
 * Produtos, os seus códigos de barras e as suas conversões de unidades. Além das restrições da
 * base, aplica as regras de docs/modelo-de-dados.md (O que fica no serviço):
 * - a unidade de visualização tem de converter para a base do produto;
 * - a dimensão não muda depois de haver quantidades guardadas na base do produto;
 * - o modo de stock não muda com stock em casa;
 * - uma conversão não pode ser para uma unidade da mesma dimensão (seria redundante) nem ser
 *   apagada enquanto houver quantidades escritas em unidades que dependem dela;
 * - as variedades (docs/catalogo.md, Variedades) têm um pai sem pai, da mesma dimensão e do mesmo
 *   modo, usam as conversões dele, e soltam-se quando ele é apagado;
 * - uma variedade que se solta fica com o nome da família antes, porque o nome só é único entre irmãos.
 */
class ProductService(private val db: DSLContext) {

    suspend fun list(includeArchived: Boolean): List<ProductDto> = db.io {
        it.selectFrom(PRODUCT)
            .where(if (includeArchived) DSL.noCondition() else PRODUCT.ARCHIVED_AT.isNull)
            .orderBy(PRODUCT.NAME)
            .fetch { r -> r.toDto() }
    }

    suspend fun get(id: UUID): ProductDetailDto = db.io { ctx ->
        val product = ctx.fetchOne(PRODUCT, PRODUCT.ID.eq(id)) ?: throw productNotFound()
        ProductDetailDto(
            product = product.toDto(),
            barcodes = ctx.selectFrom(PRODUCT_BARCODE)
                .where(PRODUCT_BARCODE.PRODUCT_ID.eq(id))
                .orderBy(PRODUCT_BARCODE.CREATED_AT, PRODUCT_BARCODE.CODE)
                .fetch { it.toDto() },
            units = ctx.selectFrom(PRODUCT_UNIT)
                .where(PRODUCT_UNIT.PRODUCT_ID.eq(id))
                .orderBy(PRODUCT_UNIT.CREATED_AT)
                .fetch { it.toDto() },
            dueRules = ctx.dueRulesOf(id),
        )
    }

    suspend fun create(input: ProductInput): ProductDetailDto {
        val values = input.toValues()
        val id = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                values.parentId?.let { tx.requireParent(it, values) }
                // Uma variedade nova já converte pelas conversões do pai.
                tx.requireConvertible(values.dimension, values.parentId?.let { tx.ownConversionsOf(it) }.orEmpty(), listOf(values.displayUnitId))
                // A sugestão da categoria copia-se uma vez; sem nenhuma, fica "Definir no lote". Uma variedade segue o pai
                // enquanto não escolher outro perfil.
                val profile = values.profileKey ?: if (values.parentId != null) null else {
                    values.categoryId?.let { tx.suggestedProfileKey(it) } ?: Profiles.MANUAL
                }
                if (input.basicKey != null) {
                    val basic = BasicFood.find(input.basicKey)
                    if (basic == null || values.parentId != null || profile != basic.profileKey) {
                        throw ApiException(HttpStatusCode.BadRequest, "invalid_basic", "Produto básico ou perfil incompatível")
                    }
                }
                val id = tx.insertInto(PRODUCT).set(values.columns(profile)).set(PRODUCT.BASIC_KEY, input.basicKey)
                    .returningResult(PRODUCT.ID).fetchSingle().value1()!!
                tx.replaceRules(id, values.rules)
                id
            }
        }
        return get(id)
    }

    suspend fun update(id: UUID, input: ProductInput): ProductDetailDto {
        val values = input.toValues()
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                val current = tx.selectFrom(PRODUCT).where(PRODUCT.ID.eq(id)).forUpdate().fetchOne() ?: throw productNotFound()
                val hasVarieties = tx.fetchExists(PRODUCT, PRODUCT.PARENT_ID.eq(id))
                if (values.parentId != null) {
                    if (values.parentId == id || hasVarieties) {
                        throw ApiException(HttpStatusCode.BadRequest, "invalid_parent", "Um produto com variedades não pode ser variedade de outro")
                    }
                    tx.requireParent(values.parentId, values)
                }
                if (values.dimension != current.dimension && (hasVarieties || tx.hasQuantitiesInBase(id))) {
                    throw ApiException(
                        HttpStatusCode.Conflict,
                        "dimension_locked",
                        "A dimensão não muda: já há variedades, lotes, conversões, embalagens ou quantidades na unidade base atual",
                    )
                }
                if (values.stockMode != current.stockMode && (hasVarieties || tx.hasStock(id))) {
                    throw ApiException(HttpStatusCode.Conflict, "stock_mode_locked", "O modo de stock só muda sem stock em casa e sem variedades")
                }
                // Com o pai novo (ou sem pai), as conversões herdadas mudam: as unidades em uso têm de continuar a converter.
                val conversions = inheritConversions(tx.ownConversionsOf(id), values.parentId?.let { tx.ownConversionsOf(it) }.orEmpty())
                if (values.parentId != current.parentId) tx.requireUnitsStillConvert(id, values.dimension, conversions)
                tx.requireConvertible(values.dimension, conversions, listOf(values.displayUnitId))
                // Sem perfil, um produto sem pai fica com o que tinha; ao sair do pai, com o que seguia, como ao apagar o pai.
                val profile = values.profileKey ?: if (values.parentId != null) null else {
                    current.profileKey ?: tx.select(PRODUCT.PROFILE_KEY).from(PRODUCT).where(PRODUCT.ID.eq(current.parentId)).fetchOne(PRODUCT.PROFILE_KEY)
                }
                tx.update(PRODUCT).set(values.columns(profile)).where(PRODUCT.ID.eq(id)).execute()
                tx.replaceRules(id, values.rules)
            }
        }
        return get(id)
    }

    /** Arquivar esconde o produto das listas e da pesquisa sem perder o histórico. Num pai, as variedades ficam como estão. */
    suspend fun setArchived(id: UUID, archived: Boolean): ProductDetailDto {
        val updated = db.io {
            it.update(PRODUCT)
                .set(
                    PRODUCT.ARCHIVED_AT,
                    if (archived) DSL.coalesce(PRODUCT.ARCHIVED_AT, DSL.currentOffsetDateTime())
                    else DSL.castNull(SQLDataType.TIMESTAMPWITHTIMEZONE),
                )
                .where(PRODUCT.ID.eq(id))
                .execute()
        }
        if (updated == 0) throw productNotFound()
        return get(id)
    }

    /**
     * Só se apaga um produto sem lotes, receitas nem refeições; os códigos, as conversões, as regras e os
     * itens de listas vão com ele. As variedades de um pai passam a produtos simples, e guardam como seu o
     * que herdavam dele, incluindo o perfil e as regras de conservação, e o nome passa a levar o da família.
     */
    suspend fun delete(id: UUID) {
        val deleted = try {
            db.io { ctx ->
                ctx.transactionResult { cfg ->
                    val tx = DSL.using(cfg)
                    val product = tx.selectFrom(PRODUCT).where(PRODUCT.ID.eq(id)).forUpdate().fetchOne() ?: return@transactionResult 0
                    tx.releaseVarieties(product)
                    tx.deleteFrom(PRODUCT).where(PRODUCT.ID.eq(id)).execute()
                }
            }
        } catch (e: DataAccessException) {
            if (e.sqlState() != "23503") throw e
            throw ApiException(
                HttpStatusCode.Conflict,
                "product_in_use",
                "O produto tem lotes, receitas ou refeições: arquiva-o em vez de o apagar",
            )
        }
        if (deleted == 0) throw productNotFound()
    }

    suspend fun addBarcode(productId: UUID, input: BarcodeInput): BarcodeDto {
        val values = input.toValues()
        val id = rejectingTakenCode(values.code) {
            db.io { ctx ->
                ctx.transactionResult { cfg ->
                    val tx = DSL.using(cfg)
                    tx.requireBarcodeProduct(productId, values)
                    tx.insertInto(PRODUCT_BARCODE)
                        .set(PRODUCT_BARCODE.PRODUCT_ID, productId)
                        .set(values.columns())
                        .returningResult(PRODUCT_BARCODE.ID)
                        .fetchSingle()
                        .value1()!!
                }
            }
        }
        return barcode(id)
    }

    suspend fun updateBarcode(productId: UUID, barcodeId: UUID, input: BarcodeInput): BarcodeDto {
        val values = input.toValues()
        val updated = rejectingTakenCode(values.code) {
            db.io { ctx ->
                ctx.transactionResult { cfg ->
                    val tx = DSL.using(cfg)
                    tx.requireBarcodeProduct(productId, values)
                    tx.update(PRODUCT_BARCODE)
                        .set(values.columns())
                        .where(PRODUCT_BARCODE.ID.eq(barcodeId), PRODUCT_BARCODE.PRODUCT_ID.eq(productId))
                        .execute()
                }
            }
        }
        if (updated == 0) throw barcodeNotFound()
        return barcode(barcodeId)
    }

    /** A dimensão fica estável entre a validação e a escrita da embalagem. */
    private fun DSLContext.requireBarcodeProduct(productId: UUID, values: BarcodeValues) {
        val dimension = select(PRODUCT.DIMENSION).from(PRODUCT).where(PRODUCT.ID.eq(productId)).forShare().fetchOne()?.value1()
            ?: throw productNotFound()
        if (dimension == UnitDimension.count && values.openingQty != null) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "Num produto contado à unidade abre-se uma unidade de cada vez")
        }
    }

    suspend fun deleteBarcode(productId: UUID, barcodeId: UUID) {
        val deleted = db.io {
            it.deleteFrom(PRODUCT_BARCODE).where(PRODUCT_BARCODE.ID.eq(barcodeId), PRODUCT_BARCODE.PRODUCT_ID.eq(productId)).execute()
        }
        if (deleted == 0) throw barcodeNotFound()
    }

    /** O que a app faz ao ler um código: de que produto é, e que embalagem. */
    suspend fun findBarcode(code: String): BarcodeLookupDto = db.io { ctx ->
        val barcode = ctx.fetchOne(PRODUCT_BARCODE, PRODUCT_BARCODE.CODE.eq(normalizeBarcode(code))) ?: throw barcodeNotFound()
        BarcodeLookupDto(barcode.toDto(), ctx.fetchOne(PRODUCT, PRODUCT.ID.eq(barcode.productId))!!.toDto())
    }

    /**
     * Cria ou substitui a conversão do produto para esta unidade. Numa unidade com dimensão, a
     * conversão fica guardada na unidade base dessa dimensão: "1 chávena = 120 g" fica
     * "250 ml = 120 g", e serve para chávenas, colheres e ml. Por isso há no máximo uma
     * conversão por dimensão, e a resposta traz a unidade base, não a do pedido.
     */
    suspend fun putConversion(productId: UUID, unitId: UUID, input: ProductUnitInput): ProductUnitDto {
        val unitQty = parsePositiveQuantity("unitQty", input.unitQty)
        val baseQty = parsePositiveQuantity("baseQty", input.baseQty)
        return db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                val product = tx.selectFrom(PRODUCT).where(PRODUCT.ID.eq(productId)).forUpdate().fetchOne() ?: throw productNotFound()
                val unit = tx.fetchOne(UNIT, UNIT.ID.eq(unitId)) ?: throw unitNotFound()
                if (unit.dimension == product.dimension) {
                    throw ApiException(
                        HttpStatusCode.BadRequest,
                        "redundant_conversion",
                        "'${unit.name}' já converte pela dimensão do produto; não precisa de conversão",
                    )
                }
                val target = tx.conversionUnit(unit)
                val storedQty = unit.toBase?.let { unitQty * it.toFactor() } ?: unitQty
                if (storedQty <= Quantity.ZERO) {
                    throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "unitQty fica a zero na unidade base")
                }
                tx.insertInto(PRODUCT_UNIT)
                    .set(PRODUCT_UNIT.PRODUCT_ID, productId)
                    .set(PRODUCT_UNIT.UNIT_ID, target)
                    .set(PRODUCT_UNIT.UNIT_QTY, storedQty.toBigDecimal())
                    .set(PRODUCT_UNIT.BASE_QTY, baseQty.toBigDecimal())
                    .onConflict(PRODUCT_UNIT.PRODUCT_ID, PRODUCT_UNIT.UNIT_ID)
                    .doUpdate()
                    .set(PRODUCT_UNIT.UNIT_QTY, storedQty.toBigDecimal())
                    .set(PRODUCT_UNIT.BASE_QTY, baseQty.toBigDecimal())
                    .execute()
                ProductUnitDto(target.toString(), storedQty.toString(), baseQty.toString())
            }
        }
    }

    /**
     * Apaga a conversão que serve esta unidade: numa unidade com dimensão, a da unidade base dela. Num
     * pai, contam também as variedades que usam esta conversão por não terem a sua.
     */
    suspend fun deleteConversion(productId: UUID, unitId: UUID) {
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                val product = tx.selectFrom(PRODUCT).where(PRODUCT.ID.eq(productId)).forUpdate().fetchOne() ?: throw productNotFound()
                val target = tx.conversionUnit(tx.fetchOne(UNIT, UNIT.ID.eq(unitId)) ?: throw unitNotFound())
                val own = tx.ownConversionsOf(productId)
                val remaining = own.filter { it.unitId != target.toString() }
                if (remaining.size == own.size) throw notFound("conversion_not_found", "O produto não tem conversão para essa unidade")

                val parentConversions = product.parentId?.let { tx.ownConversionsOf(it) }.orEmpty()
                tx.requireUnitsStillConvert(productId, product.dimension, inheritConversions(remaining, parentConversions))
                tx.selectFrom(PRODUCT).where(PRODUCT.PARENT_ID.eq(productId)).fetch().forEach { variety ->
                    tx.requireUnitsStillConvert(variety.id!!, variety.dimension, inheritConversions(tx.ownConversionsOf(variety.id!!), remaining))
                }
                tx.deleteFrom(PRODUCT_UNIT).where(PRODUCT_UNIT.PRODUCT_ID.eq(productId), PRODUCT_UNIT.UNIT_ID.eq(target)).execute()
            }
        }
    }

    /**
     * Solta as variedades de [parent], que guardam como seu o que herdavam dele. Sozinho, "Café" já não diz de quê, e
     * pode haver outro "Café": cada uma fica com o nome dito numa frase, "Licor café".
     */
    private fun DSLContext.releaseVarieties(parent: ProductRecord) {
        val rows = select(PRODUCT.ID, PRODUCT.PROFILE_KEY, PRODUCT.NAME).from(PRODUCT).where(PRODUCT.PARENT_ID.eq(parent.id)).forUpdate().fetch()
        if (rows.isEmpty()) return
        val varieties = rows.associate { it.value1()!! to it.value2() }
        val names: Map<UUID?, String> = rows.associate { it.value1() to spokenName(it.value3()!!, parent.name) }
        val taken = select(PRODUCT.NAME).from(PRODUCT)
            .where(PRODUCT.PARENT_ID.isNull, DSL.lower(PRODUCT.NAME).`in`(names.values.map { it.lowercase() }))
            .limit(1).fetchOne(PRODUCT.NAME)
        if (taken != null) {
            throw ApiException(HttpStatusCode.Conflict, "variety_name_taken", "Uma variedade passaria a '$taken', que já existe")
        }
        // O nome muda no mesmo UPDATE que a solta: sem pai e ainda "Café", chocaria com o "Café" que já existe.
        update(PRODUCT)
            .setNull(PRODUCT.PARENT_ID)
            .set(PRODUCT.NAME, DSL.case_(PRODUCT.ID).mapValues(names))
            .set(PRODUCT.CATEGORY_ID, parent.categoryId)
            .set(PRODUCT.BASIC_KEY, DSL.`when`(PRODUCT.PROFILE_KEY.isNull, DSL.`val`(parent.basicKey)).otherwise(PRODUCT.BASIC_KEY))
            .set(PRODUCT.PROFILE_KEY, DSL.coalesce(PRODUCT.PROFILE_KEY, DSL.`val`(parent.profileKey)))
            .where(PRODUCT.ID.`in`(varieties.keys))
            .execute()
        val conversions = selectFrom(PRODUCT_UNIT).where(PRODUCT_UNIT.PRODUCT_ID.eq(parent.id)).fetch()
        val dueRules = selectFrom(DUE_RULE).where(DUE_RULE.PRODUCT_ID.eq(parent.id)).fetch()
        // As da variedade ganham: só se copia o que ela não tem.
        for ((variety, profile) in varieties) {
            conversions.forEach {
                insertInto(PRODUCT_UNIT)
                    .set(PRODUCT_UNIT.PRODUCT_ID, variety)
                    .set(PRODUCT_UNIT.UNIT_ID, it.unitId)
                    .set(PRODUCT_UNIT.UNIT_QTY, it.unitQty)
                    .set(PRODUCT_UNIT.BASE_QTY, it.baseQty)
                    .onConflictDoNothing()
                    .execute()
            }
            // Uma variedade com perfil próprio já dispensava todas as regras de conservação do pai.
            if (profile != null) continue
            dueRules.forEach {
                insertInto(DUE_RULE).set(DUE_RULE.PRODUCT_ID, variety).set(DUE_RULE.EVENT, it.event).set(DUE_RULE.DAYS, it.days)
                    .onConflictDoNothing()
                    .execute()
            }
        }
    }

    /**
     * O pai de uma variedade: um produto sem pai, com a mesma dimensão e o mesmo modo. A base garante o
     * mesmo pela FK; aqui o erro diz porquê.
     */
    private fun DSLContext.requireParent(parentId: UUID, values: ProductValues) {
        val parent = selectFrom(PRODUCT).where(PRODUCT.ID.eq(parentId)).forShare().fetchOne()
            ?: throw ApiException(HttpStatusCode.BadRequest, "invalid_parent", "O pai não existe")
        val reason = when {
            parent.parentId != null -> "'${parent.name}' já é uma variedade: as variedades têm um só nível"
            parent.dimension != values.dimension -> "'${parent.name}' tem outra dimensão"
            parent.stockMode != values.stockMode -> "'${parent.name}' conta-se de outra maneira"
            else -> return
        }
        throw ApiException(HttpStatusCode.BadRequest, "invalid_parent", reason)
    }

    /** As unidades da visualização, dos ingredientes, dos itens e do plano de [productId] têm de converter com [conversions]. */
    private fun DSLContext.requireUnitsStillConvert(productId: UUID, dimension: UnitDimension, conversions: List<Conversion>) {
        val displayUnitId = select(PRODUCT.DISPLAY_UNIT_ID).from(PRODUCT).where(PRODUCT.ID.eq(productId)).fetchSingle().value1()!!
        val converter = unitConverter(dimension, conversions)
        val broken = (unitsUsedFor(productId) + displayUnitId).filterNot { converter.isConvertible(it.toString()) }
        if (broken.isNotEmpty()) {
            throw ApiException(
                HttpStatusCode.Conflict,
                "unit_in_use",
                "Sem esta conversão, deixavam de converter unidades em uso: ${broken.joinToString()}",
            )
        }
    }

    /** A unidade em que fica guardada a conversão: a base da dimensão, ou a própria se for de embalagem. */
    private fun DSLContext.conversionUnit(unit: UnitRecord): UUID {
        val dimension = unit.dimension ?: return unit.id!!
        return select(UNIT.ID).from(UNIT).where(UNIT.DIMENSION.eq(dimension), UNIT.IS_BASE.isTrue).fetchSingle().value1()!!
    }

    private fun unitNotFound() = notFound("unit_not_found", "Unidade não encontrada")

    private suspend fun barcode(id: UUID): BarcodeDto = db.io { it.fetchOne(PRODUCT_BARCODE, PRODUCT_BARCODE.ID.eq(id)) }?.toDto() ?: throw barcodeNotFound()

    /** Um código pertence a um só produto da casa; diz a qual, para o utilizador perceber o conflito. */
    private suspend fun <T> rejectingTakenCode(code: String, block: suspend () -> T): T = try {
        block()
    } catch (e: DataAccessException) {
        // Mudar o conteúdo sem mexer na unidade de abertura guardada; as outras regras falham como erro do servidor.
        if (e.sqlState() == "23514" && e.message?.contains("barcode_whole_opening_units") == true) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_quantity", "O conteúdo tem de ser um múltiplo da unidade de abertura")
        }
        if (e.sqlState() != "23505") throw e
        // Numa variedade, com o nome da família: "Café" sozinho não diz qual.
        val parent = PRODUCT.`as`("parent")
        val owner = db.io {
            it.select(PRODUCT.NAME, parent.NAME).from(PRODUCT).join(PRODUCT_BARCODE).on(PRODUCT_BARCODE.PRODUCT_ID.eq(PRODUCT.ID))
                .leftJoin(parent).on(parent.ID.eq(PRODUCT.PARENT_ID))
                .where(PRODUCT_BARCODE.CODE.eq(code)).fetchOne()?.let { (name, family) -> spokenName(name!!, family) }
        }
        throw ApiException(HttpStatusCode.Conflict, "barcode_taken", "O código $code já é de '$owner'")
    }

    /** Quantidades guardadas na unidade base atual, que mudariam de significado com outra dimensão. */
    private fun DSLContext.hasQuantitiesInBase(id: UUID) =
        fetchExists(STOCK_LOT, STOCK_LOT.PRODUCT_ID.eq(id)) ||
            fetchExists(PRODUCT_UNIT, PRODUCT_UNIT.PRODUCT_ID.eq(id)) ||
            fetchExists(PRODUCT_BARCODE, PRODUCT_BARCODE.PRODUCT_ID.eq(id), PRODUCT_BARCODE.PACK_QTY.isNotNull) ||
            fetchExists(RECIPE_INGREDIENT, RECIPE_INGREDIENT.PRODUCT_ID.eq(id), RECIPE_INGREDIENT.QTY.isNotNull) ||
            fetchExists(SHOPPING_LIST_ITEM, SHOPPING_LIST_ITEM.PRODUCT_ID.eq(id), SHOPPING_LIST_ITEM.QTY.isNotNull) ||
            fetchExists(MEAL_ROTATION_ENTRY, MEAL_ROTATION_ENTRY.PRODUCT_ID.eq(id)) ||
            fetchExists(MEAL_OVERRIDE_ENTRY, MEAL_OVERRIDE_ENTRY.PRODUCT_ID.eq(id))

    /** Lotes com quantidade ou "há"; os esgotados (qty = 0) servem nos dois modos. */
    private fun DSLContext.hasStock(id: UUID) =
        fetchExists(STOCK_LOT, STOCK_LOT.PRODUCT_ID.eq(id), STOCK_LOT.QTY.isNull.or(STOCK_LOT.QTY.gt(BigDecimal.ZERO)))

    private fun productNotFound() = notFound("product_not_found", "Produto não encontrado")

    private fun barcodeNotFound() = notFound("barcode_not_found", "Código de barras não encontrado")
}
