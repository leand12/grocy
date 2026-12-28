package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.DueEvent
import io.github.leand12.grocy.db.tables.records.DueRuleRecord
import io.github.leand12.grocy.db.tables.records.LocationRuleRecord
import io.github.leand12.grocy.db.tables.references.CATEGORY
import io.github.leand12.grocy.db.tables.references.DUE_RULE
import io.github.leand12.grocy.db.tables.references.LOCATION_RULE
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.github.leand12.grocy.parseUuid
import io.ktor.http.HttpStatusCode
import org.jooq.DSLContext
import java.util.UUID
import io.github.leand12.grocy.db.enums.LotEvent as DbLotEvent

// As regras de validade e de localização de um produto (docs/catalogo.md, Valores herdados): sem linha, uma
// variedade que segue o pai herda as dele.

/**
 * As regras de um produto, já validadas: os dias (NULL = sem validade) por tipo de armazenamento e depois de
 * aberto, e a localização ao comprar e depois de aberto.
 */
internal class Rules(val due: Map<DueEvent, Int?>, val location: Map<DbLotEvent, UUID?>)

internal fun parseRules(due: List<DueRuleInput>, location: List<LocationRuleInput>): Rules {
    fun <E : Enum<E>> event(literal: String, entries: List<E>, literalOf: (E) -> String, kind: String) =
        entries.firstOrNull { literalOf(it) == literal }
            ?: throw invalidRule("Evento desconhecido nas regras de $kind: '$literal' (aceita ${entries.joinToString { literalOf(it) }})")
    if (due.map { it.event }.toSet().size != due.size || location.map { it.event }.toSet().size != location.size) {
        throw invalidRule("Cada evento só pode ter uma regra de validade e uma de localização")
    }
    if (due.any { (it.days ?: 0) < 0 }) throw invalidRule("Os dias de validade não podem ser negativos")
    return Rules(
        due = due.associate { event(it.event, DueEvent.entries, { e -> e.literal }, "validade") to it.days },
        location = location.associate {
            event(it.event, DbLotEvent.entries, { e -> e.literal }, "localização") to it.locationId?.let { id -> parseUuid("locationId", id) }
        },
    )
}

private fun invalidRule(message: String) = ApiException(HttpStatusCode.BadRequest, "invalid_rule", message)

internal fun validatedProfile(key: String?): String? {
    if (key != null && Profiles.get(key) == null) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid_profile", "Perfil de conservação desconhecido")
    }
    return key
}

/**
 * Substitui as regras de [productId] por [rules]. Só se escreve o que mudou, para as versões (e os pulls)
 * não mexerem em regras iguais; um evento que deixa de vir é apagado e passa a herdar.
 */
internal fun DSLContext.replaceRules(productId: UUID, rules: Rules) {
    deleteFrom(DUE_RULE).where(DUE_RULE.PRODUCT_ID.eq(productId), DUE_RULE.EVENT.notIn(rules.due.keys)).execute()
    for ((event, days) in rules.due) {
        insertInto(DUE_RULE)
            .set(DUE_RULE.PRODUCT_ID, productId)
            .set(DUE_RULE.EVENT, event)
            .set(DUE_RULE.DAYS, days)
            .onConflict(DUE_RULE.PRODUCT_ID, DUE_RULE.EVENT)
            .doUpdate().set(DUE_RULE.DAYS, days).where(DUE_RULE.DAYS.isDistinctFrom(days))
            .execute()
    }

    deleteFrom(LOCATION_RULE).where(LOCATION_RULE.PRODUCT_ID.eq(productId), LOCATION_RULE.EVENT.notIn(rules.location.keys)).execute()
    for ((event, locationId) in rules.location) {
        insertInto(LOCATION_RULE)
            .set(LOCATION_RULE.PRODUCT_ID, productId)
            .set(LOCATION_RULE.EVENT, event)
            .set(LOCATION_RULE.LOCATION_ID, locationId)
            .onConflict(LOCATION_RULE.PRODUCT_ID, LOCATION_RULE.EVENT)
            .doUpdate().set(LOCATION_RULE.LOCATION_ID, locationId).where(LOCATION_RULE.LOCATION_ID.isDistinctFrom(locationId))
            .execute()
    }
}

/** As regras próprias de [productId], como se escrevem, pela ordem do enum. */
internal fun DSLContext.dueRulesOf(productId: UUID): List<DueRuleInput> =
    selectFrom(DUE_RULE).where(DUE_RULE.PRODUCT_ID.eq(productId)).orderBy(DUE_RULE.EVENT)
        .fetch { DueRuleInput(it.event.literal, it.days) }

internal fun DSLContext.locationRulesOf(productId: UUID): List<LocationRuleInput> =
    selectFrom(LOCATION_RULE).where(LOCATION_RULE.PRODUCT_ID.eq(productId)).orderBy(LOCATION_RULE.EVENT)
        .fetch { LocationRuleInput(it.event.literal, it.locationId?.toString()) }

internal fun DueRuleRecord.toDto() = DueRuleDto(id!!.toString(), productId.toString(), event.literal, days)

internal fun LocationRuleRecord.toDto() = LocationRuleDto(id!!.toString(), productId.toString(), event.literal, locationId?.toString())

/**
 * O catálogo inteiro visto pela herança e pelas famílias (o mesmo `CatalogTree` dos clientes). Uma casa
 * tem poucos produtos e categorias, por isso lê-se tudo de uma vez.
 */
fun DSLContext.catalogTree(): CatalogTree = CatalogTree(
    products = select(PRODUCT.ID, PRODUCT.PARENT_ID, PRODUCT.CATEGORY_ID, PRODUCT.PROFILE_KEY, PRODUCT.BASIC_KEY).from(PRODUCT).fetch {
        ProductNode(it.value1()!!.toString(), it.value2()?.toString(), it.value3()?.toString(), it.value4(), it.value5())
    },
    categories = categoryNodes(),
    dueRules = selectFrom(DUE_RULE).fetch { it.toDto() },
    locationRules = selectFrom(LOCATION_RULE).fetch { it.toDto() },
)

private fun DSLContext.categoryNodes() =
    select(CATEGORY.ID, CATEGORY.PARENT_ID, CATEGORY.PROFILE_KEY).from(CATEGORY).fetch {
        CategoryNode(it.value1()!!.toString(), it.value2()?.toString(), it.value3())
    }

/** Para sugerir um perfil ao criar o produto basta ler as categorias. */
internal fun DSLContext.suggestedProfileKey(categoryId: UUID): String? =
    CatalogTree(emptyList(), categoryNodes(), emptyList(), emptyList()).suggestedProfileKey(categoryId.toString())
