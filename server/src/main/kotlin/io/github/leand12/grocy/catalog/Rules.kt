package io.github.leand12.grocy.catalog

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.DueEvent
import io.github.leand12.grocy.db.tables.records.DueRuleRecord
import io.github.leand12.grocy.db.tables.references.CATEGORY
import io.github.leand12.grocy.db.tables.references.DUE_RULE
import io.github.leand12.grocy.db.tables.references.PRODUCT
import io.ktor.http.HttpStatusCode
import org.jooq.DSLContext
import java.util.UUID

// Os lembretes de um produto (docs/catalogo.md, Valores herdados): sem linha, uma variedade que segue o pai herda os dele.

/** Os lembretes de um produto, já validados: os dias (NULL = sem lembrete) em cada sítio e depois de aberto. */
internal fun parseRules(due: List<DueRuleInput>): Map<DueEvent, Int?> {
    if (due.map { it.event }.toSet().size != due.size) throw invalidRule("Cada evento só pode ter uma regra de validade")
    if (due.any { (it.days ?: 0) < 0 }) throw invalidRule("Os dias de validade não podem ser negativos")
    return due.associate { rule ->
        val event = DueEvent.entries.firstOrNull { it.literal == rule.event }
            ?: throw invalidRule("Evento desconhecido nas regras de validade: '${rule.event}' (aceita ${DueEvent.entries.joinToString { it.literal }})")
        event to rule.days
    }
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
internal fun DSLContext.replaceRules(productId: UUID, rules: Map<DueEvent, Int?>) {
    deleteFrom(DUE_RULE).where(DUE_RULE.PRODUCT_ID.eq(productId), DUE_RULE.EVENT.notIn(rules.keys)).execute()
    for ((event, days) in rules) {
        insertInto(DUE_RULE)
            .set(DUE_RULE.PRODUCT_ID, productId)
            .set(DUE_RULE.EVENT, event)
            .set(DUE_RULE.DAYS, days)
            .onConflict(DUE_RULE.PRODUCT_ID, DUE_RULE.EVENT)
            .doUpdate().set(DUE_RULE.DAYS, days).where(DUE_RULE.DAYS.isDistinctFrom(days))
            .execute()
    }
}

/** As regras próprias de [productId], como se escrevem, pela ordem do enum. */
internal fun DSLContext.dueRulesOf(productId: UUID): List<DueRuleInput> =
    selectFrom(DUE_RULE).where(DUE_RULE.PRODUCT_ID.eq(productId)).orderBy(DUE_RULE.EVENT)
        .fetch { DueRuleInput(it.event.literal, it.days) }

internal fun DueRuleRecord.toDto() = DueRuleDto(id!!.toString(), productId.toString(), event.literal, days)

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
)

private fun DSLContext.categoryNodes() =
    select(CATEGORY.ID, CATEGORY.PARENT_ID, CATEGORY.PROFILE_KEY).from(CATEGORY).fetch {
        CategoryNode(it.value1()!!.toString(), it.value2()?.toString(), it.value3())
    }

/** Para sugerir um perfil ao criar o produto basta ler as categorias. */
internal fun DSLContext.suggestedProfileKey(categoryId: UUID): String? =
    CatalogTree(emptyList(), categoryNodes(), emptyList()).suggestedProfileKey(categoryId.toString())
