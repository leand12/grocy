package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.plan.MealPlanCellDto
import kotlinx.datetime.LocalDate

/** As refeições de um dia, já resolvidas, com o nome das refeições do dia e das receitas. */
data class DayMeals(val slots: Map<String, NamedItemDto>, val cells: List<MealPlanCellDto>, val recipes: Map<String, String>)

/**
 * O plano de refeições (docs/plano.md). Não fica no telemóvel: precisa de rede (docs/fluxos.md,
 * Regras comuns).
 */
class Meals(private val account: Account) {

    suspend fun of(date: LocalDate): DayMeals {
        val api = account.api()
        val cells = api.mealPlan(date.toString(), date.toString())
        val slots = api.mealSlots().associateBy { it.id }
        val recipes = if (cells.any { cell -> cell.entries.any { it.recipeId != null } }) api.recipes(includeArchived = true).associate { it.id to it.name } else emptyMap()
        return DayMeals(slots, cells, recipes)
    }
}
