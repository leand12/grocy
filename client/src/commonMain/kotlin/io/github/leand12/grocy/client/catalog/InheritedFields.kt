package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.inherit
import io.github.leand12.grocy.client.resources.inherited_default
import io.github.leand12.grocy.client.resources.inherited_from
import io.github.leand12.grocy.client.resources.inherited_none_note
import io.github.leand12.grocy.client.resources.inherited_origin_default
import io.github.leand12.grocy.client.resources.inherited_origin_from
import io.github.leand12.grocy.client.resources.inherited_own
import io.github.leand12.grocy.client.resources.no_due
import io.github.leand12.grocy.client.resources.product_due_days
import io.github.leand12.grocy.client.ui.Tag
import org.jetbrains.compose.resources.painterResource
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
    val none = stringResource(Res.string.no_due)
    val inherited = hint.value?.let { pluralStringResource(Res.plurals.days_count, it, it) } ?: none.lowercase()
    val value = when (own) {
        Own.Inherit -> inherited
        Own.None -> none.lowercase()
        is Own.Value -> own.value.trim().toIntOrNull()?.let { pluralStringResource(Res.plurals.days_count, it, it) } ?: own.value
    }
    // Um número que não serve deixa a linha aberta, com o erro à vista.
    InheritedRow(label, value, own, hint.from, forceOpen = invalid) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(own == Own.Inherit, { onChange(Own.Inherit) }, label = { Text(stringResource(Res.string.inherit)) })
            FilterChip(own == Own.None, { onChange(Own.None) }, label = { Text(none) })
        }
        OutlinedTextField(
            value = (own as? Own.Value)?.value.orEmpty(),
            onValueChange = { text -> onChange(if (text.isBlank()) Own.Inherit else Own.Value(text)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.product_due_days)) },
            supportingText = {
                when (own) {
                    Own.Inherit -> Text(inheritedText(inherited, hint.from))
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
    val value = when (own) {
        Own.Inherit -> hint.value ?: noneLabel.orEmpty().lowercase()
        Own.None -> noneLabel.orEmpty().lowercase()
        is Own.Value -> options.firstOrNull { it.first == own.value }?.second.orEmpty()
    }
    InheritedRow(label, value, own, hint.from, forceOpen = false) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(own == Own.Inherit, { onChange(Own.Inherit) }, label = { Text(stringResource(Res.string.inherit)) })
            if (noneLabel != null) FilterChip(own == Own.None, { onChange(Own.None) }, label = { Text(noneLabel) })
            options.forEach { (option, name) ->
                FilterChip(own == Own.Value(option), { onChange(Own.Value(option)) }, label = { Text(name) })
            }
        }
    }
}

/**
 * Um valor que se herda, numa linha (docs/clientes.md, Catálogo): o nome, o que vale agora e de onde vem
 * ("de Tubérculos", "por omissão" ou "exceção"). Fechada, ocupa uma linha; tocar abre o [editor], com
 * "Herdar", "sem valor" e o valor próprio.
 */
@Composable
private fun InheritedRow(label: String, value: String, own: Own<*>, from: String?, forceOpen: Boolean, editor: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(label) { mutableStateOf(false) }
    val shown = open || forceOpen
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { open = !shown }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when {
                        own != Own.Inherit -> Tag(stringResource(Res.string.inherited_own), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                        from != null -> Tag(
                            stringResource(Res.string.inherited_origin_from, from),
                            MaterialTheme.colorScheme.tertiaryContainer,
                            MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        else -> Tag(
                            stringResource(Res.string.inherited_origin_default),
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Icon(painterResource(if (shown) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (shown) Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = editor)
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
