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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.Inherited
import io.github.leand12.grocy.catalog.LocationRuleInput
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.Origin
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.inherit
import io.github.leand12.grocy.client.resources.inherited_default
import io.github.leand12.grocy.client.resources.inherited_from
import io.github.leand12.grocy.client.resources.inherited_origin_default
import io.github.leand12.grocy.client.resources.inherited_origin_from
import io.github.leand12.grocy.client.resources.inherited_own
import io.github.leand12.grocy.client.resources.storage_ambient
import io.github.leand12.grocy.client.resources.storage_freezer
import io.github.leand12.grocy.client.resources.storage_fridge
import io.github.leand12.grocy.client.ui.Tag
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Um valor que se herda (docs/catalogo.md, Valores herdados): herdar, sem valor (uma variedade sem o lembrete
 * que o pai tem), ou um valor próprio, que é uma exceção.
 */
sealed interface Own<out T> {
    data object Inherit : Own<Nothing>

    data object None : Own<Nothing>

    data class Value<T>(val value: T) : Own<T>
}

/** O que se herdaria e de onde ([from] é o pai, ou a categoria que sugere o perfil; null é o valor por omissão). */
data class Hint<T>(val value: T, val from: String?)

/** O nome de onde vem um valor herdado: o pai; null no valor por omissão. */
fun <T> House.hint(inherited: Inherited<T>): Hint<T> = Hint(
    inherited.value,
    when (val origin = inherited.origin) {
        is Origin.Parent -> products[origin.productId]?.name
        Origin.Own, Origin.System -> null
    },
)

/** A regra própria de um evento, a partir do que a casa guarda: sem linha herda, e uma linha sem valor é "sem valor". */
internal fun <T> own(defined: Boolean, value: T?): Own<T> = when {
    !defined -> Own.Inherit
    value == null -> Own.None
    else -> Own.Value(value)
}

/** Os eventos das regras de validade: os dias em cada tipo de armazenamento, e depois de aberto. */
internal val dueEvents = Storage.all + LotEvent.OPEN

/** Os eventos das regras de localização: onde se guarda, e para onde vai depois de aberto. */
internal val placeEvents = listOf(LotEvent.PURCHASE, LotEvent.OPEN)

/**
 * As regras próprias de um produto, por evento: os dias de validade e a localização.
 * Começam todas a herdar, para dois formulários iguais serem iguais.
 */
data class OwnRules(
    val days: Map<String, Own<String>> = dueEvents.associateWith { Own.Inherit },
    val places: Map<String, Own<String>> = placeEvents.associateWith { Own.Inherit },
) {
    fun days(event: String): Own<String> = days[event] ?: Own.Inherit

    fun place(event: String): Own<String> = places[event] ?: Own.Inherit

    fun withDays(event: String, own: Own<String>) = copy(days = days + (event to own))

    fun withPlace(event: String, own: Own<String>) = copy(places = places + (event to own))

    /** Algum número de dias escrito não serve. */
    val invalid: Boolean get() = days.values.any { it.invalidDays() }

    /**
     * As regras de validade a gravar: herdar não escreve nada, e "sem validade" escreve uma regra sem dias.
     * Null se um número de dias não for válido.
     */
    fun dueInputs(): List<DueRuleInput>? = dueEvents.mapNotNull { event ->
        when (val own = days(event)) {
            Own.Inherit -> null
            Own.None -> DueRuleInput(event, null)
            is Own.Value -> DueRuleInput(event, own.value.trim().toIntOrNull()?.takeIf { it >= 0 } ?: return null)
        }
    }

    /** As regras de localização a gravar: "Nenhuma" ou "Fica onde está" escrevem uma regra sem localização. */
    fun locationInputs(): List<LocationRuleInput> = placeEvents.mapNotNull { event ->
        when (val own = place(event)) {
            Own.Inherit -> null
            Own.None -> LocationRuleInput(event, null)
            is Own.Value -> LocationRuleInput(event, own.value)
        }
    }
}

/** As regras guardadas de um produto. */
internal fun House.productRules(productId: String): OwnRules = ownRules(
    dueRules.values.filter { it.productId == productId }.associate { it.event to it.days },
    locationRules.values.filter { it.productId == productId }.associate { it.event to it.locationId },
)

private fun ownRules(days: Map<String, Int?>, places: Map<String, String?>) = OwnRules(
    dueEvents.associateWith { own(it in days, days[it]?.toString()) },
    placeEvents.associateWith { own(it in places, places[it]) },
)

/** O que cada regra herdaria, por evento, e de onde; a localização já com o nome. */
data class RuleHints(val days: Map<String, Hint<Int?>> = emptyMap(), val places: Map<String, Hint<String?>> = emptyMap()) {
    fun days(event: String): Hint<Int?> = days[event] ?: Hint(null, null)

    fun place(event: String): Hint<String?> = places[event] ?: Hint(null, null)
}

/** O que uma variedade de [parentId] herdaria; sem pai, nada. */
internal fun House.ruleHints(parentId: String?): RuleHints = RuleHints(
    dueEvents.associateWith { hint(tree.inheritedDueDays(parentId, it)) },
    placeEvents.associateWith { event ->
        hint(tree.inheritedLocation(parentId, event)).let { Hint(it.value?.let { id -> locations[id]?.name }, it.from) }
    },
)

/** O nome de um tipo de armazenamento. */
internal val storageNames = mapOf(
    Storage.AMBIENT to Res.string.storage_ambient,
    Storage.FRIDGE to Res.string.storage_fridge,
    Storage.FREEZER to Res.string.storage_freezer,
)

/** O nome do tipo de um sítio, para o ícone dele dizer a um leitor de ecrã o que o nome do sítio não diz ("Arca"). */
@Composable
internal fun storageName(storage: String?): String? = storageNames[storage]?.let { stringResource(it) }

/**
 * Uma escolha que se herda: a localização, com [noneLabel] ("Nenhuma" ou "Fica onde está"). [options] são os pares (valor, nome); [hint] já traz o nome do valor herdado.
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
    InheritedRow(label, value, own != Own.Inherit, hint.from, forceOpen = false) {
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
private fun InheritedRow(label: String, value: String, own: Boolean, from: String?, forceOpen: Boolean, editor: @Composable ColumnScope.() -> Unit) {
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
                InheritedValue(value, own, from)
            }
            Icon(painterResource(if (shown) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (shown) Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = editor)
    }
}

@Composable
private fun inheritedText(value: String, from: String?): String =
    if (from != null) stringResource(Res.string.inherited_from, value, from) else stringResource(Res.string.inherited_default, value)

/** Um número de dias escrito que não serve (não é um número, ou é negativo). */
internal fun Own<String>.invalidDays(): Boolean = this is Own.Value && value.trim().toIntOrNull()?.takeIf { it >= 0 } == null

/**
 * O que um valor herdado vale agora e de onde vem, numa etiqueta: "de Tubérculos", "por omissão" ou "exceção". Com
 * [inherits] a false, o valor é só do próprio (o perfil de um produto, que a categoria só sugere ao criá-lo), sem etiqueta.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InheritedValue(value: String, own: Boolean, from: String?, inherits: Boolean = true) {
    // Se a etiqueta não couber ao lado do valor, passa inteira para baixo dele: no Row, partia-se letra a letra.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            !inherits -> Unit
            own -> Tag(stringResource(Res.string.inherited_own), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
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

/** O nome da categoria mais próxima que sugere um perfil, para a etiqueta "de …"; null se nenhuma sugere. */
internal fun House.profileSuggestedBy(categoryId: String?): String? =
    tree.categoryChain(categoryId).firstNotNullOfOrNull { id -> categories[id]?.takeIf { it.profileKey != null }?.name }
