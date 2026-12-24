package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.BasicFood
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.days
import io.github.leand12.grocy.client.resources.days_count
import io.github.leand12.grocy.client.resources.days_count_invalid
import io.github.leand12.grocy.client.resources.inherited_default
import io.github.leand12.grocy.client.resources.inherited_from
import io.github.leand12.grocy.client.resources.product_rules_help
import io.github.leand12.grocy.client.resources.profile_auto_place
import io.github.leand12.grocy.client.resources.profile_change
import io.github.leand12.grocy.client.resources.profile_change_text
import io.github.leand12.grocy.client.resources.profile_change_title
import io.github.leand12.grocy.client.resources.profile_changes
import io.github.leand12.grocy.client.resources.profile_label
import io.github.leand12.grocy.client.resources.profile_legacy
import io.github.leand12.grocy.client.resources.profile_more
import io.github.leand12.grocy.client.resources.profile_no_review
import io.github.leand12.grocy.client.resources.profile_review_ambient
import io.github.leand12.grocy.client.resources.profile_review_cut
import io.github.leand12.grocy.client.resources.profile_review_freezer
import io.github.leand12.grocy.client.resources.profile_review_fridge
import io.github.leand12.grocy.client.resources.profile_review_help
import io.github.leand12.grocy.client.resources.profile_review_open
import io.github.leand12.grocy.client.resources.review_bread
import io.github.leand12.grocy.client.resources.review_cod
import io.github.leand12.grocy.client.resources.review_custom
import io.github.leand12.grocy.client.resources.review_day_zero
import io.github.leand12.grocy.client.resources.review_dry
import io.github.leand12.grocy.client.resources.review_eggs
import io.github.leand12.grocy.client.resources.review_grain
import io.github.leand12.grocy.client.resources.review_ground
import io.github.leand12.grocy.client.resources.review_ham
import io.github.leand12.grocy.client.resources.review_help
import io.github.leand12.grocy.client.resources.review_label
import io.github.leand12.grocy.client.resources.review_maturity
import io.github.leand12.grocy.client.resources.review_off
import io.github.leand12.grocy.client.resources.review_optional
import io.github.leand12.grocy.client.resources.review_optional_custom
import io.github.leand12.grocy.client.resources.review_original
import io.github.leand12.grocy.client.resources.review_quiet
import io.github.leand12.grocy.client.resources.review_recommended
import io.github.leand12.grocy.client.resources.review_reset
import io.github.leand12.grocy.client.resources.review_title
import io.github.leand12.grocy.client.resources.rule_due_kind
import io.github.leand12.grocy.client.resources.rule_opened_place
import io.github.leand12.grocy.client.resources.rule_purchase_location
import io.github.leand12.grocy.client.ui.Expander
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** O perfil e a previsão do percurso vêm primeiro. Os lembretes e as localizações concretas são opcionais. */
@Composable
internal fun ProductPreservation(state: ProductEditUi, vm: ProductEditViewModel) {
    val form = state.form
    val profile = Profiles.get(form.profileKey ?: state.defaultProfileKey)
    // Uma variedade segue o pai, e um produto novo a sugestão da categoria. Um produto já criado tem o perfil dele.
    val inherited = if (form.parentId != null || state.isNew || state.savedProfileKey == null) {
        Hint(state.defaultProfileKey, state.defaultProfileFrom)
    } else null
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    ProfileField(stringResource(Res.string.profile_label), form.profileKey, inherited) { key ->
        if (form.rules == OwnRules() && form.dueKind == Own.Inherit) vm.setProfile(key)
        else {
            pending = key
            confirm = true
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(Res.string.profile_change_title)) },
        text = { Text(stringResource(Res.string.profile_change_text)) },
        confirmButton = { TextButton({ vm.setProfile(pending); confirm = false }) { Text(stringResource(Res.string.profile_change)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(Res.string.cancel)) } },
    )
    if (profile == null) {
        Expander(stringResource(Res.string.profile_legacy), forceOpen = form.rules.invalid) {
            Text(stringResource(Res.string.product_rules_help), style = MaterialTheme.typography.bodySmall)
            InheritedChoiceField(
                stringResource(Res.string.rule_due_kind),
                form.dueKind,
                dueKindOptions(),
                null,
                Hint(dueKindName(state.dueKindHint.value), state.dueKindHint.from),
            ) { own -> vm.update { it.copy(dueKind = own) } }
            RuleFields(form.rules, state.ruleHints, state.locations.map { it.id to it.name }, onChange = { rules -> vm.update { it.copy(rules = rules) } })
        }
        return
    }

    Text(stringResource(Res.string.profile_changes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val basic = state.basicFood
    val recommended = dueEvents.filter { basic?.suggestedDays(it) != null }
    if (basic != null) {
        // Sem lembretes sugeridos, fica só a explicação: um título sem nada por baixo lia-se como uma secção vazia.
        if (recommended.isNotEmpty()) Text(stringResource(Res.string.review_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
        val help = when (basic) {
            BasicFood.TOMATO, BasicFood.BANANA -> Res.string.review_maturity
            BasicFood.EGGS -> Res.string.review_eggs
            BasicFood.SALT_COD -> Res.string.review_cod
            BasicFood.MILK, BasicFood.CREAM, BasicFood.WATER, BasicFood.YOGURT -> Res.string.review_label
            BasicFood.SALT, BasicFood.SUGAR -> Res.string.review_quiet
            BasicFood.COFFEE -> Res.string.review_ground
            BasicFood.PASTA, BasicFood.CHICKPEAS, BasicFood.BEANS -> Res.string.review_dry
            BasicFood.RICE, BasicFood.FLOUR -> Res.string.review_grain
            BasicFood.HAM -> Res.string.review_ham
            BasicFood.SLICED_BREAD -> Res.string.review_bread
            else -> Res.string.review_help
        }
        Text(stringResource(help), style = MaterialTheme.typography.bodySmall)
        for (event in recommended) {
            SuggestedReview(reviewLabel(event, profile.cutOnly), form.rules.days(event), basic.suggestedDays(event)!!, basic.optional) { choice ->
                vm.update { it.copy(rules = it.rules.withDays(event, choice)) }
            }
        }
    }
    val extra = dueEvents - recommended
    Expander(stringResource(Res.string.profile_more), forceOpen = extra.any { form.rules.days(it).invalidDays() }) {
        for (event in placeEvents) {
            val storage = if (event == LotEvent.PURCHASE) profile.defaultStorage else profile.afterOpenStorage
            val rule = form.rules.place(event)
            if (event == LotEvent.OPEN && storage == null && rule == Own.Inherit) continue
            val places = state.locations.filter { storage == null || it.storage == storage || it.id == (rule as? Own.Value)?.value }
            if (places.isEmpty() && rule == Own.Inherit) continue
            val inherited = state.ruleHints.place(event)
            InheritedChoiceField(
                stringResource(if (event == LotEvent.PURCHASE) Res.string.rule_purchase_location else Res.string.rule_opened_place),
                rule,
                places.map { it.id to it.name },
                null,
                Hint(inherited.value ?: places.firstOrNull()?.name ?: stringResource(Res.string.profile_auto_place), inherited.from),
            ) { choice -> vm.update { it.copy(rules = it.rules.withPlace(event, choice)) } }
        }
        Text(stringResource(Res.string.profile_review_help), style = MaterialTheme.typography.bodySmall)
        for (event in extra) {
            val current = form.rules.days(event)
            val hint = state.ruleHints.days(event)
            val relevant = when (event) {
                LotEvent.OPEN, Storage.FREEZER -> profile.defaultStorage != Storage.FREEZER
                else -> profile.defaultStorage == null || event == profile.defaultStorage
            }
            if (!relevant && current == Own.Inherit && hint.value == null) continue
            ReviewField(reviewLabel(event, profile.cutOnly), current, hint) { choice ->
                vm.update { it.copy(rules = it.rules.withDays(event, choice)) }
            }
        }
    }
}

private fun reviewLabel(event: String, cutOnly: Boolean) = when (event) {
    Storage.AMBIENT -> Res.string.profile_review_ambient
    Storage.FRIDGE -> Res.string.profile_review_fridge
    Storage.FREEZER -> Res.string.profile_review_freezer
    else -> if (cutOnly) Res.string.profile_review_cut else Res.string.profile_review_open
}

/**
 * Um lembrete que um básico recomenda ou sugere. Um recomendado começa ligado, e desligá-lo grava a exceção sem dias;
 * um [optional] começa desligado, e ligá-lo grava os dias sugeridos. "Repor" volta aos dias de origem.
 */
@Composable
private fun SuggestedReview(label: StringResource, own: Own<String>, days: Int, optional: Boolean, onChange: (Own<String>) -> Unit) {
    val description = if (days == 0) stringResource(Res.string.review_day_zero) else pluralStringResource(Res.plurals.days_count, days, days)
    val on = !(own == Own.None || (optional && own == Own.Inherit))
    val value = (own as? Own.Value)?.value ?: days.toString()
    // O catálogo anterior gravava algumas recomendações como regras próprias: com os mesmos dias, não é uma exceção.
    val original = value == days.toString()
    val support = when {
        !on -> if (optional) Res.string.review_optional else Res.string.review_off
        original -> if (optional) Res.string.review_optional else Res.string.review_recommended
        else -> if (optional) Res.string.review_optional_custom else Res.string.review_original
    }
    ReminderField(
        label = stringResource(label),
        on = on,
        value = value,
        placeholder = null,
        support = stringResource(support, description),
        invalid = own.invalidDays(),
        canReset = on && !original,
        onToggle = { turnOn ->
            onChange(
                when {
                    optional -> if (turnOn) Own.Value(days.toString()) else Own.Inherit
                    else -> if (turnOn) Own.Inherit else Own.None
                },
            )
        },
        onValue = { onChange(Own.Value(it)) },
        onReset = { onChange(if (optional) Own.Value(days.toString()) else Own.Inherit) },
    )
}

/**
 * Um lembrete sem sugestão do básico: herda do pai ou da categoria ([hint]), ou não existe. Desligar um herdado grava a
 * exceção sem dias; ligar um que não existe pede os dias. Vazio, o campo volta a herdar.
 */
@Composable
private fun ReviewField(label: StringResource, own: Own<String>, hint: Hint<Int?>, onChange: (Own<String>) -> Unit) {
    val inherited = hint.value
    val suggested = inherited?.let { pluralStringResource(Res.plurals.days_count, it, it) }
    val on = own is Own.Value || (own == Own.Inherit && inherited != null)
    val support = when {
        own is Own.Value -> stringResource(Res.string.review_custom)
        suggested != null -> hint.from?.let { stringResource(Res.string.inherited_from, suggested, it) } ?: stringResource(Res.string.inherited_default, suggested)
        !on -> stringResource(Res.string.profile_no_review)
        else -> null
    }
    ReminderField(
        label = stringResource(label),
        on = on,
        value = (own as? Own.Value)?.value.orEmpty(),
        placeholder = inherited?.toString(),
        support = support,
        invalid = own.invalidDays(),
        canReset = own is Own.Value && inherited != null,
        onToggle = { turnOn ->
            onChange(
                when {
                    turnOn && inherited != null -> Own.Inherit
                    turnOn -> Own.Value("")
                    inherited != null -> Own.None
                    else -> Own.Inherit
                },
            )
        },
        onValue = { onChange(if (it.isBlank() && inherited != null) Own.Inherit else Own.Value(it)) },
        onReset = { onChange(Own.Inherit) },
    )
}

/**
 * Um lembrete da casa em dias (docs/conservacao.md, Personalizar os avisos): o nome, com o interruptor que o liga e
 * desliga, e, ligado, os dias, com o que valem por baixo ([support]) e "Repor" ao lado. Os botões ficavam dentro do
 * campo, e num telemóvel sobravam três dígitos para escrever. Um campo vazio ainda não é um erro: só pede os dias.
 */
@Composable
private fun ReminderField(
    label: String,
    on: Boolean,
    value: String,
    placeholder: String?,
    support: String?,
    invalid: Boolean,
    canReset: Boolean,
    onToggle: (Boolean) -> Unit,
    onValue: (String) -> Unit,
    onReset: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch, onValueChange = onToggle),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (!on && support != null) Text(support, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(on, onCheckedChange = null)
        }
        if (!on) return@Column
        val error = invalid && value.isNotBlank()
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = value,
                onValueChange = onValue,
                modifier = Modifier.weight(1f),
                placeholder = placeholder?.let { { Text(it) } },
                suffix = { Text(stringResource(Res.string.days)) },
                supportingText = when {
                    invalid -> ({ Text(stringResource(Res.string.days_count_invalid)) })
                    support != null -> ({ Text(support) })
                    else -> null
                },
                isError = error,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            // Ao lado da caixa do campo, e não do texto de apoio.
            if (canReset) TextButton(onReset, Modifier.padding(top = 8.dp)) { Text(stringResource(Res.string.review_reset)) }
        }
    }
}
