package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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
