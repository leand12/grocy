package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.data.amount
import io.github.leand12.grocy.client.recipes.servingsText
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_chevron_right
import io.github.leand12.grocy.client.resources.meal_note
import io.github.leand12.grocy.client.ui.text
import io.github.leand12.grocy.plan.MealEntryDto
import io.github.leand12.grocy.units.Quantity
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Uma entrada de uma refeição: uma receita com porções, um produto com quantidade ou uma nota. */
data class MealEntryLine(val kind: String, val title: String, val recipeId: String?, val servings: String?, val amount: Amount?)

/** As entradas como se mostram: [recipes] dá o nome às receitas, que não ficam no telemóvel. */
fun House.entryLines(entries: List<MealEntryDto>, recipes: Map<String, String>): List<MealEntryLine> = entries.map { entry ->
    val product = entry.productId?.let { products[it] }
    MealEntryLine(
        kind = entry.kind,
        title = when (entry.kind) {
            "recipe" -> entry.recipeId?.let { recipes[it] }.orEmpty()
            "product" -> product?.name.orEmpty()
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
