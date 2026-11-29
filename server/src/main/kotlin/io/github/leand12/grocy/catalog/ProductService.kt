package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.tables.records.UnitRecord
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
 *   apagada enquanto houver quantidades escritas em unidades que dependem dela.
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
        )
    }

    suspend fun create(input: ProductInput): ProductDetailDto {
        val values = input.toValues()
        if (values.favoriteBarcodeId != null) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_favorite_barcode", "Um produto novo ainda não tem códigos de barras")
        }
        val id = db.io { ctx ->
            ctx.transactionResult { cfg ->
                val tx = DSL.using(cfg)
                tx.requireConvertible(values.dimension, emptyList(), listOf(values.displayUnitId))
                tx.insertInto(PRODUCT).set(values.columns()).returningResult(PRODUCT.ID).fetchSingle().value1()!!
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
                if (values.dimension != current.dimension && tx.hasQuantitiesInBase(id)) {
                    throw ApiException(
                        HttpStatusCode.Conflict,
                        "dimension_locked",
                        "A dimensão não muda: já há lotes, conversões, embalagens ou quantidades na unidade base atual",
                    )
                }
                if (values.stockMode != current.stockMode && tx.hasStock(id)) {
                    throw ApiException(HttpStatusCode.Conflict, "stock_mode_locked", "O modo de stock só muda quando não há stock em casa")
                }
                val favorite = values.favoriteBarcodeId
                if (favorite != null && !tx.fetchExists(PRODUCT_BARCODE, PRODUCT_BARCODE.ID.eq(favorite), PRODUCT_BARCODE.PRODUCT_ID.eq(id))) {
                    throw ApiException(HttpStatusCode.BadRequest, "invalid_favorite_barcode", "O código favorito tem de ser deste produto")
                }
                tx.requireConvertible(values.dimension, tx.conversionsOf(id), listOf(values.displayUnitId))
                tx.update(PRODUCT).set(values.columns()).where(PRODUCT.ID.eq(id)).execute()
            }
        }
        return get(id)
    }

    /** Arquivar esconde o produto das listas e da pesquisa sem perder o histórico. */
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

    /** Só se apaga um produto sem lotes, receitas nem refeições; os códigos, conversões e itens de listas vão com ele. */
    suspend fun delete(id: UUID) {
        val deleted = try {
            db.io { it.deleteFrom(PRODUCT).where(PRODUCT.ID.eq(id)).execute() }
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
                if (!ctx.fetchExists(PRODUCT, PRODUCT.ID.eq(productId))) throw productNotFound()
                ctx.insertInto(PRODUCT_BARCODE)
                    .set(PRODUCT_BARCODE.PRODUCT_ID, productId)
                    .set(values.columns())
                    .returningResult(PRODUCT_BARCODE.ID)
                    .fetchSingle()
                    .value1()!!
            }
        }
        return barcode(id)
    }

    suspend fun updateBarcode(productId: UUID, barcodeId: UUID, input: BarcodeInput): BarcodeDto {
        val values = input.toValues()
        val updated = rejectingTakenCode(values.code) {
            db.io {
                it.update(PRODUCT_BARCODE)
                    .set(values.columns())
                    .where(PRODUCT_BARCODE.ID.eq(barcodeId), PRODUCT_BARCODE.PRODUCT_ID.eq(productId))
                    .execute()
            }
        }
        if (updated == 0) throw barcodeNotFound()
        return barcode(barcodeId)
    }

    /** Se era o favorito, o produto fica sem favorito (ON DELETE SET NULL). */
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

    /** Apaga a conversão que serve esta unidade: numa unidade com dimensão, a da unidade base dela. */
    suspend fun deleteConversion(productId: UUID, unitId: UUID) {
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                val product = tx.selectFrom(PRODUCT).where(PRODUCT.ID.eq(productId)).forUpdate().fetchOne() ?: throw productNotFound()
                val target = tx.conversionUnit(tx.fetchOne(UNIT, UNIT.ID.eq(unitId)) ?: throw unitNotFound())
                val conversions = tx.conversionsOf(productId)
                val remaining = conversions.filter { it.unitId != target.toString() }
                if (remaining.size == conversions.size) throw notFound("conversion_not_found", "O produto não tem conversão para essa unidade")

                val converter = tx.unitConverter(product.dimension, remaining)
                val broken = (tx.unitsUsedFor(productId) + product.displayUnitId).filterNot { converter.isConvertible(it.toString()) }
                if (broken.isNotEmpty()) {
                    throw ApiException(
                        HttpStatusCode.Conflict,
                        "unit_in_use",
                        "Sem esta conversão, deixavam de converter unidades em uso: ${broken.joinToString()}",
                    )
                }
                tx.deleteFrom(PRODUCT_UNIT).where(PRODUCT_UNIT.PRODUCT_ID.eq(productId), PRODUCT_UNIT.UNIT_ID.eq(target)).execute()
            }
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
        if (e.sqlState() != "23505") throw e
        val owner = db.io {
            it.select(PRODUCT.NAME).from(PRODUCT).join(PRODUCT_BARCODE).on(PRODUCT_BARCODE.PRODUCT_ID.eq(PRODUCT.ID))
                .where(PRODUCT_BARCODE.CODE.eq(code)).fetchOne()?.value1()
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
