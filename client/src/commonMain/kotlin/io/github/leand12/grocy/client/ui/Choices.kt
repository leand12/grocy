package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_check
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import org.jetbrains.compose.resources.painterResource

/**
 * Uma escolha entre opções, em chips: a mesma forma em toda a app (a dimensão, a maneira de contar, a
 * regra de stock, as semanas do ciclo, as categorias e as localizações). O que não couber passa para a
 * linha seguinte, por isso os rótulos longos ("Consumir de preferência antes de …") não se cortam.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipChoices(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> FilterChip(value == selected, { onSelect(value) }, label = { Text(label) }) }
    }
}

/**
 * Um filtro que se escolhe numa lista, como a categoria ou a localização da Despensa: o chip diz o escolhido e tem a
 * seta, que abre o [menu]. Fica marcado quando filtra alguma coisa ([active]). Uma fila de chips, um por opção,
 * crescia com cada categoria ou localização nova e misturava-se com os outros filtros.
 */
@Composable
fun SelectChip(label: String, active: Boolean, menu: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            active,
            onClick = { open = true },
            label = { Text(label) },
            trailingIcon = { Icon(painterResource(if (open) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more), null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
        menu(open) { open = false }
    }
}

/**
 * Um filtro que se liga e desliga ("Também sem stock", "Também arquivados"): ligado, tem o visto à esquerda, como no
 * Material, para não se confundir com um [SelectChip] escolhido. Sem [enabled], o filtro não tem efeito com os outros
 * escolhidos.
 */
@Composable
fun ToggleChip(selected: Boolean, onClick: () -> Unit, label: String, enabled: Boolean = true) {
    FilterChip(
        selected,
        onClick,
        label = { Text(label) },
        enabled = enabled,
        leadingIcon = if (selected) ({ Icon(painterResource(Res.drawable.ic_check), null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
    )
}
