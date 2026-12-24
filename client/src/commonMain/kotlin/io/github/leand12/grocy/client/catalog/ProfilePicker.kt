package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.ic_chevron_right
import io.github.leand12.grocy.client.resources.inherit
import io.github.leand12.grocy.client.resources.profile_after_open
import io.github.leand12.grocy.client.resources.profile_after_open_examples
import io.github.leand12.grocy.client.resources.profile_after_open_help
import io.github.leand12.grocy.client.resources.profile_chilled
import io.github.leand12.grocy.client.resources.profile_chilled_examples
import io.github.leand12.grocy.client.resources.profile_chilled_help
import io.github.leand12.grocy.client.resources.profile_counter
import io.github.leand12.grocy.client.resources.profile_counter_examples
import io.github.leand12.grocy.client.resources.profile_counter_help
import io.github.leand12.grocy.client.resources.profile_frozen
import io.github.leand12.grocy.client.resources.profile_frozen_examples
import io.github.leand12.grocy.client.resources.profile_frozen_help
import io.github.leand12.grocy.client.resources.profile_legacy
import io.github.leand12.grocy.client.resources.profile_legacy_help
import io.github.leand12.grocy.client.resources.profile_manual
import io.github.leand12.grocy.client.resources.profile_manual_examples
import io.github.leand12.grocy.client.resources.profile_manual_help
import io.github.leand12.grocy.client.resources.profile_pantry
import io.github.leand12.grocy.client.resources.profile_pantry_examples
import io.github.leand12.grocy.client.resources.profile_pantry_help
import io.github.leand12.grocy.client.resources.profile_prepared
import io.github.leand12.grocy.client.resources.profile_prepared_examples
import io.github.leand12.grocy.client.resources.profile_prepared_help
import io.github.leand12.grocy.client.resources.profile_produce
import io.github.leand12.grocy.client.resources.profile_produce_examples
import io.github.leand12.grocy.client.resources.profile_produce_help
import io.github.leand12.grocy.client.resources.profile_question
import io.github.leand12.grocy.client.resources.profile_quiet
import io.github.leand12.grocy.client.resources.profile_quiet_examples
import io.github.leand12.grocy.client.resources.profile_quiet_help
import io.github.leand12.grocy.client.resources.profile_whole
import io.github.leand12.grocy.client.resources.profile_whole_examples
import io.github.leand12.grocy.client.resources.profile_whole_help
import io.github.leand12.grocy.client.stock.SheetColumn
import io.github.leand12.grocy.client.stock.rememberFullSheetState
import io.github.leand12.grocy.client.ui.placeIcon
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private data class ProfileCopy(val name: StringResource, val help: StringResource, val examples: StringResource)

private val descriptions = mapOf(
    Profiles.PANTRY to ProfileCopy(Res.string.profile_pantry, Res.string.profile_pantry_help, Res.string.profile_pantry_examples),
    Profiles.QUIET to ProfileCopy(Res.string.profile_quiet, Res.string.profile_quiet_help, Res.string.profile_quiet_examples),
    Profiles.WHOLE to ProfileCopy(Res.string.profile_whole, Res.string.profile_whole_help, Res.string.profile_whole_examples),
    Profiles.AFTER_OPEN to ProfileCopy(Res.string.profile_after_open, Res.string.profile_after_open_help, Res.string.profile_after_open_examples),
    Profiles.PRODUCE to ProfileCopy(Res.string.profile_produce, Res.string.profile_produce_help, Res.string.profile_produce_examples),
    Profiles.CHILLED to ProfileCopy(Res.string.profile_chilled, Res.string.profile_chilled_help, Res.string.profile_chilled_examples),
    Profiles.COUNTER to ProfileCopy(Res.string.profile_counter, Res.string.profile_counter_help, Res.string.profile_counter_examples),
    Profiles.PREPARED to ProfileCopy(Res.string.profile_prepared, Res.string.profile_prepared_help, Res.string.profile_prepared_examples),
    Profiles.FROZEN to ProfileCopy(Res.string.profile_frozen, Res.string.profile_frozen_help, Res.string.profile_frozen_examples),
    Profiles.MANUAL to ProfileCopy(Res.string.profile_manual, Res.string.profile_manual_help, Res.string.profile_manual_examples),
)

@Composable
internal fun profileName(key: String) = stringResource(descriptions[key]?.name ?: Res.string.profile_manual)

/**
 * O perfil de conservação (docs/conservacao.md, Perfis), com a forma dos valores herdados: o nome, o perfil e de onde
 * vem, numa etiqueta ("de Laticínios", "por omissão", "exceção"), e por baixo o que o perfil faz. Tocar abre o painel
 * dos perfis. [inherited] é o que vale sem escolha (a sugestão da categoria, o perfil do pai ou do produto); null quando
 * o perfil é só do próprio, como num produto já criado, a que a categoria só o sugeriu. Um [inherited] sem perfil
 * chama-se [noneName]: as regras anteriores, ou uma categoria sem sugestão.
 */
@Composable
internal fun ProfileField(
    label: String,
    selected: String?,
    inherited: Hint<String?>?,
    noneName: StringResource = Res.string.profile_legacy,
    noneHelp: StringResource = Res.string.profile_legacy_help,
    onSelect: (String?) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val effective = selected ?: inherited?.value
    val name = effective?.let { profileName(it) } ?: stringResource(noneName)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { open = true }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            InheritedValue(name, own = selected != null, from = inherited?.from, inherits = inherited != null)
            Text(stringResource(descriptions[effective]?.help ?: noneHelp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // A seta para o lado, como nas linhas que abrem um painel: a de baixo abre ali mesmo.
        Icon(painterResource(Res.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) ProfileSheet(selected, inherited, noneName, noneHelp, onDismiss = { open = false }) { key ->
        open = false
        if (key != selected) onSelect(key)
    }
}

/**
 * Os perfis todos à vista, agrupados pelo tipo de armazenamento ao comprar, com o ícone dele (docs/fluxos.md, O sítio
 * diz o frio); "Definir no lote", que não tem tipo, fica no fim. Comparar é para que serve o painel: num acordeão,
 * ficavam escondidos oito dos dez. Com [inherited], o primeiro é "Herdar", com o perfil e de onde vem.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileSheet(
    selected: String?,
    inherited: Hint<String?>?,
    noneName: StringResource,
    noneHelp: StringResource,
    onDismiss: () -> Unit,
    choose: (String?) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            SheetColumn {
                Text(stringResource(Res.string.profile_question), style = MaterialTheme.typography.headlineSmall)
                if (inherited != null) {
                    ProfileOption(stringResource(Res.string.inherit), selected == null, { choose(null) }) {
                        val name = inherited.value?.let { profileName(it) } ?: stringResource(noneName)
                        InheritedValue(name, own = false, from = inherited.from)
                        Text(stringResource(descriptions[inherited.value]?.help ?: noneHelp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                for (storage in Storage.all) {
                    HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) { heading() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(painterResource(placeIcon(storage)), null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(storageNames.getValue(storage)), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Profiles.all.filter { it.defaultStorage == storage }.forEach { ProfileOption(it.key, selected, choose) }
                }
                HorizontalDivider()
                Profiles.all.filter { it.defaultStorage == null }.forEach { ProfileOption(it.key, selected, choose) }
                TextButton(onDismiss, Modifier.align(Alignment.End)) { Text(stringResource(Res.string.cancel)) }
            }
        }
    }
}

@Composable
private fun ProfileOption(key: String, selected: String?, choose: (String?) -> Unit) {
    val copy = descriptions.getValue(key)
    ProfileOption(stringResource(copy.name), key == selected, { choose(key) }) {
        Text(stringResource(copy.help), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(copy.examples), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// O anel do foco segue a forma da opção: o retângulo por omissão perdia os cantos dentro dela.
private val OptionShape = RoundedCornerShape(16.dp)

@Composable
private fun ProfileOption(title: String, selected: Boolean, choose: () -> Unit, details: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        shape = OptionShape,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .selectable(selected, interactionSource = null, indication = ripple(focusRingShape = OptionShape), role = Role.RadioButton, onClick = choose)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(selected, onClick = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                details()
            }
        }
    }
}
