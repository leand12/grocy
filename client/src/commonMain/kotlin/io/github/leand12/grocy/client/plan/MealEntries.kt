package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.DoneMeal
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.recipes.servingsText
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_check_circle
import io.github.leand12.grocy.client.resources.ic_chevron_right
import io.github.leand12.grocy.client.resources.meal_done_by
import io.github.leand12.grocy.client.resources.meal_done_you
import io.github.leand12.grocy.client.resources.meal_note
import io.github.leand12.grocy.client.resources.meal_on
import io.github.leand12.grocy.client.resources.meal_today
import io.github.leand12.grocy.client.resources.someone
import io.github.leand12.grocy.client.ui.Tag
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.familyName
import io.github.leand12.grocy.client.ui.spokenName
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.client.ui.timeText
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.plan.MealEntryDto
import io.github.leand12.grocy.units.Quantity
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Uma entrada de uma refeição: uma receita com porções, um produto com quantidade ou uma nota. */
data class MealEntryLine(val kind: String, val title: String, val recipeId: String?, val servings: String?, val amount: Amount?)

/** As entradas como se mostram: [recipes] dá o nome às receitas, que não ficam no telemóvel. */
fun House.entryLines(entries: List<MealEntryDto>, recipes: Map<String, String>): List<MealEntryLine> = entries.map { entry ->
    val product = entry.productId?.let { products[it] }
    MealEntryLine(
        kind = entry.kind,
        title = when (entry.kind) {
            "recipe" -> entry.recipeId?.let { recipes[it] }.orEmpty()
            "product" -> product?.let { spokenName(it.name, familyName(it)) }.orEmpty()
            else -> entry.note.orEmpty()
        },
        recipeId = entry.recipeId,
        servings = entry.servings,
        amount = product?.let { p -> entry.qty?.let { amount(p, Quantity.parse(it)) } },
    )
}

/**
 * As entradas de uma refeição, uma por linha, com as porções, a quantidade ou "nota" por baixo. Com
 * [onRecipe], tocar numa receita abre-a.
 */
@Composable
fun MealEntries(entries: List<MealEntryLine>, modifier: Modifier = Modifier, onRecipe: ((String, String?) -> Unit)? = null) {
    Column(modifier) {
        entries.forEach { entry ->
            val recipeId = entry.recipeId
            val open = if (recipeId != null && onRecipe != null) Modifier.clickable { onRecipe(recipeId, entry.servings) } else Modifier
            Row(open.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                    val details = when (entry.kind) {
                        "recipe" -> entry.servings?.let { servingsText(Quantity.parse(it)) }
                        "product" -> entry.amount?.text()
                        else -> stringResource(Res.string.meal_note)
                    }
                    if (details != null) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (recipeId != null && onRecipe != null) Icon(painterResource(Res.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** "Ana cozinhou às 13:10" ou "cozinhaste às 13:10" (docs/plano.md, Refeições feitas). */
@OptIn(ExperimentalTime::class)
@Composable
fun doneText(done: DoneMeal): String {
    val time = timeText(Instant.parse(done.at).toEpochMilliseconds())
    return done.by?.let { stringResource(Res.string.meal_done_by, it.ifEmpty { stringResource(Res.string.someone) }, time) }
        ?: stringResource(Res.string.meal_done_you, time)
}

/** "Jantar de hoje" ou "Jantar de 2 dez". */
@Composable
fun mealLabel(slot: String, date: LocalDate): String =
    if (date == today()) stringResource(Res.string.meal_today, slot) else stringResource(Res.string.meal_on, slot, dateText(date.toString()))

/** A marca de uma refeição feita, nas linhas do Plano e do "Hoje". */
@Composable
fun DoneTag(done: DoneMeal) {
    Tag(doneText(done).replaceFirstChar { it.uppercase() }, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Res.drawable.ic_check_circle)
}

/** Abaixo desta largura, o nome da refeição vai para cima das entradas, que ficam com a largura toda. */
private val STACKED_WIDTH = 600.dp

/** A coluna do nome da refeição, num ecrã largo: cabe "Pequeno-almoço" sem o partir. */
private val SLOT_COLUMN = 128.dp

/**
 * Uma refeição do dia (no Plano e no "Hoje"): o nome e o que tem. Num ecrã estreito o nome fica em cima,
 * para um nome comprido não se partir a meio; num largo, fica numa coluna à esquerda.
 */
@Composable
fun SlotRow(slot: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val stacked = maxWidth < STACKED_WIDTH
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!stacked) SlotName(slot, Modifier.width(SLOT_COLUMN).padding(end = 8.dp))
            Column(Modifier.weight(1f)) {
                if (stacked) SlotName(slot, Modifier.padding(bottom = 2.dp))
                content()
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun SlotName(slot: String, modifier: Modifier) {
    Text(slot, modifier, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
