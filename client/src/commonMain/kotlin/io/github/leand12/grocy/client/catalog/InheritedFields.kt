package io.github.leand12.grocy.client.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.Inherited
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.Origin
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.House
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.inherited_origin_default
import io.github.leand12.grocy.client.resources.inherited_origin_from
import io.github.leand12.grocy.client.resources.inherited_own
import io.github.leand12.grocy.client.resources.storage_ambient
import io.github.leand12.grocy.client.resources.storage_freezer
import io.github.leand12.grocy.client.resources.storage_fridge
import io.github.leand12.grocy.client.ui.Tag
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

/** Os eventos das regras de validade: os dias em cada sítio, e depois de aberto. */
internal val dueEvents = Storage.all + LotEvent.OPEN

/**
 * Os lembretes próprios de um produto, por evento, em dias. Começam todos a herdar, para dois formulários iguais
 * serem iguais.
 */
data class OwnRules(val days: Map<String, Own<String>> = dueEvents.associateWith { Own.Inherit }) {
    fun days(event: String): Own<String> = days[event] ?: Own.Inherit

    fun withDays(event: String, own: Own<String>) = copy(days = days + (event to own))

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

}

/** As regras guardadas de um produto. */
internal fun House.productRules(productId: String): OwnRules {
    val days = dueRules.values.filter { it.productId == productId }.associate { it.event to it.days }
    return OwnRules(dueEvents.associateWith { own(it in days, days[it]?.toString()) })
}

/** O que cada lembrete herdaria, por evento, e de onde. */
data class RuleHints(val days: Map<String, Hint<Int?>> = emptyMap()) {
    fun days(event: String): Hint<Int?> = days[event] ?: Hint(null, null)
}

/** O que uma variedade de [parentId] herdaria; sem pai, nada. */
internal fun House.ruleHints(parentId: String?): RuleHints = RuleHints(dueEvents.associateWith { hint(tree.inheritedDueDays(parentId, it)) })

/** O nome de um tipo de armazenamento. */
internal val storageNames = mapOf(
    Storage.AMBIENT to Res.string.storage_ambient,
    Storage.FRIDGE to Res.string.storage_fridge,
    Storage.FREEZER to Res.string.storage_freezer,
)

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
