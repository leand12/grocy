package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.catalog.NamedItemDto
import io.github.leand12.grocy.plan.EntriesInput
import io.github.leand12.grocy.plan.MealDoneDto
import io.github.leand12.grocy.plan.MealEntryInput
import io.github.leand12.grocy.plan.MealPlanCellDto
import io.github.leand12.grocy.plan.RotationCellDto
import io.github.leand12.grocy.plan.RotationDto
import io.github.leand12.grocy.plan.RotationInput
import io.github.leand12.grocy.plan.RotationSummaryDto
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * O plano resolvido de alguns dias, com as refeições do dia pela ordem delas e o nome das receitas,
 * que não ficam no telemóvel.
 */
data class PlanDays(val slots: List<NamedItemDto>, val cells: List<MealPlanCellDto>, val recipes: Map<String, String>) {
    fun slot(id: String): NamedItemDto? = slots.firstOrNull { it.id == id }
}

/** Uma refeição do plano: a data e a refeição do dia, para que se cozinha (docs/plano.md, Refeições feitas). */
data class MealRef(val date: String, val slotId: String)

/** Quem fez uma refeição: [by] é o nome, ou null se foi quem entrou; [at] é a hora em ISO 8601. */
data class DoneMeal(val by: String?, val at: String)

/** [done] como se mostra; [me] é o id de quem entrou. Uma pessoa apagada fica sem nome (""). */
fun House.doneMeal(done: MealDoneDto?, me: String?): DoneMeal? =
    done?.let { DoneMeal(if (it.userId != null && it.userId == me) null else it.userId?.let { id -> users[id]?.displayName }.orEmpty(), it.cookedAt) }

/** A rotação ativa em [date] (`startsOn ≤ date < endsOn`), se for esta. */
fun RotationSummaryDto.isActiveOn(date: LocalDate): Boolean =
    LocalDate.parse(startsOn) <= date && (endsOn?.let { date < LocalDate.parse(it) } ?: true)

/** A semana do ciclo em [date]: 0 é a semana A (docs/plano.md, O plano de uma data). */
fun RotationSummaryDto.weekOf(date: LocalDate): Int = (LocalDate.parse(startsOn).daysUntil(date) / 7).mod(weekCount)

/**
 * O plano de refeições (docs/plano.md): as refeições de cada dia, as alterações pontuais e as
 * rotações. Não fica no telemóvel, por isso precisa de rede (docs/fluxos.md, Regras comuns).
 */
class Plan(private val account: Account) {
    /** Quem entrou, para dizer "cozinhaste" em vez do nome. */
    val me: String? get() = account.userId

    /** De [from] a [to], inclusive. */
    suspend fun days(from: LocalDate, to: LocalDate): PlanDays {
        val cells = account.api().mealPlan(from.toString(), to.toString())
        val recipes = if (cells.any { cell -> cell.entries.any { it.recipeId != null } }) recipeNames() else emptyMap()
        return PlanDays(slots(), cells, recipes)
    }

    /** As refeições do dia, pela ordem delas. */
    suspend fun slots(): List<NamedItemDto> = account.api().mealSlots().sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))

    /** O nome de todas as receitas, também das arquivadas, que continuam no plano. */
    suspend fun recipeNames(): Map<String, String> = account.api().recipes(includeArchived = true).associate { it.id to it.name }

    /** As receitas para escolher numa refeição, sem as arquivadas, por categoria, como nas Receitas. */
    suspend fun recipes(): List<RecipeSection> = coroutineScope {
        val categories = async { account.api().namedList(NamedKind.RecipeCategory.path) }
        recipeSections(account.api().recipes(includeArchived = false), categories.await())
    }

    /** Muda a refeição só em [date]; sem entradas, fica saltada (jantar fora). */
    suspend fun changeDay(date: LocalDate, slotId: String, entries: List<MealEntryInput>): MealPlanCellDto =
        account.api().putOverride(date.toString(), slotId, EntriesInput(entries))

    /** Desfaz a alteração pontual: a refeição volta a ser a da rotação. */
    suspend fun backToRotation(date: LocalDate, slotId: String) = account.api().deleteOverride(date.toString(), slotId)

    suspend fun rotations(): List<RotationSummaryDto> = account.api().rotations().sortedBy { it.startsOn }

    suspend fun rotation(id: String): RotationDto = account.api().rotation(id)

    /** Uma rotação nova fecha a que estava ativa sem fim (docs/plano.md, Rotações). */
    suspend fun createRotation(input: RotationInput): RotationDto = account.api().createRotation(input)

    suspend fun updateRotation(id: String, input: RotationInput): RotationDto = account.api().updateRotation(id, input)

    suspend fun deleteRotation(id: String) = account.api().deleteRotation(id)

    /** Muda uma célula da rotação: a refeição [slotId] no dia [weekday] da semana [week], em todas as voltas do ciclo. */
    suspend fun changeCell(rotationId: String, week: Int, weekday: Int, slotId: String, entries: List<MealEntryInput>): RotationCellDto =
        account.api().putCell(rotationId, week, weekday, slotId, EntriesInput(entries))
}
