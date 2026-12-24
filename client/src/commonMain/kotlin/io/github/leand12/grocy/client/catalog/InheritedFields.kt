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
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.Inherited
import io.github.leand12.grocy.catalog.LocationRuleInput
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.Origin
import io.github.leand12.grocy.catalog.Storage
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
import io.github.leand12.grocy.client.resources.rule_due
import io.github.leand12.grocy.client.resources.rule_location_none
import io.github.leand12.grocy.client.resources.rule_location_stays
import io.github.leand12.grocy.client.resources.rule_opened
import io.github.leand12.grocy.client.resources.rule_opened_due
import io.github.leand12.grocy.client.resources.rule_opened_place
import io.github.leand12.grocy.client.resources.rule_purchase_location
import io.github.leand12.grocy.client.resources.storage_ambient
import io.github.leand12.grocy.client.resources.storage_freezer
import io.github.leand12.grocy.client.resources.storage_fridge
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

/** Os eventos das regras de validade: os dias em cada tipo de armazenamento, e depois de aberto. */
internal val dueEvents = Storage.all + LotEvent.OPEN

/** Os eventos das regras de localização: onde se guarda, e para onde vai depois de aberto. */
internal val placeEvents = listOf(LotEvent.PURCHASE, LotEvent.OPEN)

/**
 * As regras próprias de um produto ou de uma categoria, por evento: os dias de validade e a localização.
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

/** As regras guardadas de uma categoria. */
internal fun House.categoryRules(categoryId: String): OwnRules = ownRules(
    dueRules.values.filter { it.categoryId == categoryId }.associate { it.event to it.days },
    locationRules.values.filter { it.categoryId == categoryId }.associate { it.event to it.locationId },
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

/** O que um produto com [parentId] e [categoryId] herdaria; uma categoria dentro de [categoryId] usa [parentId] null. */
internal fun House.ruleHints(parentId: String?, categoryId: String?): RuleHints = RuleHints(
    dueEvents.associateWith { hint(tree.inheritedDueDays(parentId, categoryId, it)) },
    placeEvents.associateWith { event ->
        hint(tree.inheritedLocation(parentId, categoryId, event)).let { Hint(it.value?.let { id -> locations[id]?.name }, it.from) }
    },
)

/**
 * As regras de validade e de arrumação em três linhas (docs/clientes.md, Catálogo): onde se guarda, a
 * validade em cada tipo de armazenamento, e depois de aberto (a validade e para onde vai). As duas últimas
 * juntam vários valores e abrem-se para os mudar. [locations] são os pares (id, nome); [separator]
 * desenha-se entre as linhas.
 */
@Composable
internal fun RuleFields(
    rules: OwnRules,
    hints: RuleHints,
    locations: List<Pair<String, String>>,
    onChange: (OwnRules) -> Unit,
    separator: @Composable () -> Unit = {},
) {
    InheritedChoiceField(
        stringResource(Res.string.rule_purchase_location),
        rules.place(LotEvent.PURCHASE),
        locations,
        stringResource(Res.string.rule_location_none),
        hints.place(LotEvent.PURCHASE),
    ) { onChange(rules.withPlace(LotEvent.PURCHASE, it)) }
    separator()
    // Validade: "ambiente: 30 dias · congelado: 180 dias", só com os tipos que têm validade.
    val none = stringResource(Res.string.no_due).lowercase()
    val dueParts = Storage.all.mapNotNull { storage ->
        daysOf(rules.days(storage), hints.days(storage))?.let { "${stringResource(storageNames.getValue(storage)).lowercase()}: ${daysText(it)}" }
    }
    InheritedGroup(
        stringResource(Res.string.rule_due),
        dueParts.joinToString(" · ").ifEmpty { none },
        own = Storage.all.any { rules.days(it) != Own.Inherit },
        from = Storage.all.firstNotNullOfOrNull { hints.days(it).from },
        forceOpen = Storage.all.any { rules.days(it).invalidDays() },
    ) {
        Storage.all.forEach { storage ->
            val days = rules.days(storage)
            InheritedDaysField(stringResource(storageNames.getValue(storage)), days, hints.days(storage), days.invalidDays()) {
                onChange(rules.withDays(storage, it))
            }
        }
    }
    separator()
    // Depois de aberto: "Frigorífico · 3 dias". O sítio vem antes da validade, como em todos os painéis.
    val openDays = rules.days(LotEvent.OPEN)
    val openPlace = rules.place(LotEvent.OPEN)
    val stays = stringResource(Res.string.rule_location_stays)
    val placeName = when (openPlace) {
        Own.Inherit -> hints.place(LotEvent.OPEN).value
        Own.None -> null
        is Own.Value -> locations.firstOrNull { it.first == openPlace.value }?.second
    }
    InheritedGroup(
        stringResource(Res.string.rule_opened),
        listOf(placeName ?: stays, daysOf(openDays, hints.days(LotEvent.OPEN))?.let { daysText(it) } ?: none).joinToString(" · "),
        own = openDays != Own.Inherit || openPlace != Own.Inherit,
        from = hints.place(LotEvent.OPEN).from ?: hints.days(LotEvent.OPEN).from,
        forceOpen = openDays.invalidDays(),
    ) {
        InheritedChoiceField(stringResource(Res.string.rule_opened_place), openPlace, locations, stays, hints.place(LotEvent.OPEN)) {
            onChange(rules.withPlace(LotEvent.OPEN, it))
        }
        InheritedDaysField(stringResource(Res.string.rule_opened_due), openDays, hints.days(LotEvent.OPEN), openDays.invalidDays()) {
            onChange(rules.withDays(LotEvent.OPEN, it))
        }
    }
}

/** Os dias que valem: os próprios ou, a herdar, os herdados; null é "sem validade" (ou um número que não serve). */
private fun daysOf(own: Own<String>, hint: Hint<Int?>): Int? = when (own) {
    Own.Inherit -> hint.value
    Own.None -> null
    is Own.Value -> own.value.trim().toIntOrNull()
}

@Composable
private fun daysText(days: Int): String = pluralStringResource(Res.plurals.days_count, days, days)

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
 * Uma linha que junta vários valores herdados: o resumo deles fechada, e os campos de cada um aberta. É
 * "exceção" se algum for próprio; senão, vem de onde vem o primeiro herdado.
 */
@Composable
private fun InheritedGroup(label: String, value: String, own: Boolean, from: String?, forceOpen: Boolean, content: @Composable ColumnScope.() -> Unit) {
    InheritedRow(label, value, own, from, forceOpen) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp), content = content)
    }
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
    InheritedRow(label, value, own != Own.Inherit, hint.from, forceOpen = invalid) {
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
