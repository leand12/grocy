package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.Inherited
import io.github.leand12.grocy.catalog.Origin
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.days_count
import io.github.leand12.grocy.client.resources.days_count_invalid
import io.github.leand12.grocy.client.resources.due_best_before
import io.github.leand12.grocy.client.resources.due_use_by
import io.github.leand12.grocy.client.resources.inherit
import io.github.leand12.grocy.client.resources.inherited_default
import io.github.leand12.grocy.client.resources.inherited_from
import io.github.leand12.grocy.client.resources.inherited_none_note
import io.github.leand12.grocy.client.resources.no_due
import io.github.leand12.grocy.client.resources.product_due_days
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Um valor que se herda (docs/catalogo.md, Valores herdados): herdar, sem valor (o sal sem validade numa
 * categoria com 365 dias), ou um valor próprio, que é uma exceção.
 */
sealed interface Own<out T> {
    data object Inherit : Own<Nothing>

    data object None : Own<Nothing>

    data class Value<T>(val value: T) : Own<T>
}

/** O que se herdaria e de onde ([from] é o pai ou a categoria; null é o valor por omissão). */
data class Hint<T>(val value: T, val from: String?)

/** O nome de onde vem um valor herdado: o pai ou a categoria; null no valor por omissão. */
fun <T> House.hint(inherited: Inherited<T>): Hint<T> = Hint(
    inherited.value,
    when (val origin = inherited.origin) {
        is Origin.Parent -> products[origin.productId]?.name
        is Origin.Category -> categories[origin.categoryId]?.name
        Origin.Own, Origin.System -> null
    },
)

/** A regra própria de um evento, a partir do que a casa guarda: sem linha herda, e uma linha sem valor é "sem valor". */
internal fun <T> own(defined: Boolean, value: T?): Own<T> = when {
    !defined -> Own.Inherit
    value == null -> Own.None
    else -> Own.Value(value)
}

/** Os dias de validade de um evento: herdar, sem validade, ou um número de dias. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InheritedDaysField(label: String, own: Own<String>, hint: Hint<Int?>, invalid: Boolean, onChange: (Own<String>) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(own == Own.Inherit, { onChange(Own.Inherit) }, label = { Text(stringResource(Res.string.inherit)) })
            FilterChip(own == Own.None, { onChange(Own.None) }, label = { Text(stringResource(Res.string.no_due)) })
        }
        val days = hint.value?.let { pluralStringResource(Res.plurals.days_count, it, it) } ?: stringResource(Res.string.no_due).lowercase()
        OutlinedTextField(
            value = (own as? Own.Value)?.value.orEmpty(),
            onValueChange = { text -> onChange(if (text.isBlank()) Own.Inherit else Own.Value(text)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.product_due_days)) },
            supportingText = {
                when (own) {
                    Own.Inherit -> Text(inheritedText(days, hint.from))
                    Own.None -> Text(stringResource(Res.string.inherited_none_note))
                    is Own.Value -> if (invalid) Text(stringResource(Res.string.days_count_invalid)) else Unit
                }
            },
            isError = invalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

/**
 * Uma escolha que se herda: a localização (com [noneLabel], "Nenhuma" ou "Fica onde está") ou o tipo de
 * validade (sem [noneLabel]). [options] são os pares (valor, nome); [hint] já traz o nome do valor herdado.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InheritedChoiceField(
    label: String,
    own: Own<String>,
    options: List<Pair<String, String>>,
    noneLabel: String?,
    hint: Hint<String?>,
    onChange: (Own<String>) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(own == Own.Inherit, { onChange(Own.Inherit) }, label = { Text(stringResource(Res.string.inherit)) })
            if (noneLabel != null) FilterChip(own == Own.None, { onChange(Own.None) }, label = { Text(noneLabel) })
            options.forEach { (value, name) ->
                FilterChip(own == Own.Value(value), { onChange(Own.Value(value)) }, label = { Text(name) })
            }
        }
        if (own == Own.Inherit) {
            Text(
                inheritedText(hint.value ?: noneLabel.orEmpty().lowercase(), hint.from),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** O nome de um tipo de validade. */
@Composable
internal fun dueKindName(kind: String): String = stringResource(if (kind == "use_by") Res.string.due_use_by else Res.string.due_best_before)

/** As escolhas do tipo de validade, para o [InheritedChoiceField]. */
@Composable
internal fun dueKindOptions(): List<Pair<String, String>> = listOf("best_before" to dueKindName("best_before"), "use_by" to dueKindName("use_by"))

@Composable
private fun inheritedText(value: String, from: String?): String =
    if (from != null) stringResource(Res.string.inherited_from, value, from) else stringResource(Res.string.inherited_default, value)

/** Um número de dias escrito que não serve (não é um número, ou é negativo). */
internal fun Own<String>.invalidDays(): Boolean = this is Own.Value && value.trim().toIntOrNull()?.takeIf { it >= 0 } == null
