package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.parsePrice
import io.github.leand12.grocy.client.data.pricePer
import io.github.leand12.grocy.client.data.unitPriceQty
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.lot_price
import io.github.leand12.grocy.client.resources.price_equals
import io.github.leand12.grocy.client.resources.price_field_kg
import io.github.leand12.grocy.client.resources.price_field_l
import io.github.leand12.grocy.client.resources.price_field_un
import io.github.leand12.grocy.client.resources.price_invalid
import io.github.leand12.grocy.client.resources.price_mode_kg
import io.github.leand12.grocy.client.resources.price_mode_l
import io.github.leand12.grocy.client.resources.price_mode_lot
import io.github.leand12.grocy.client.resources.price_mode_pack
import io.github.leand12.grocy.client.resources.price_mode_un
import io.github.leand12.grocy.client.resources.price_per_kg
import io.github.leand12.grocy.client.resources.price_per_l
import io.github.leand12.grocy.client.resources.price_per_un
import io.github.leand12.grocy.money.Money
import io.github.leand12.grocy.units.Quantity
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A base de um preço: o que tem a embalagem ([isPack]) ou o lote, na unidade base e como se mostra ("750 g"). */
class PriceBasis(val qty: Quantity, val amount: Amount?, val isPack: Boolean)

/** "2,65 €/kg": um preço por kg, litro ou unidade, conforme a dimensão do produto. */
@Composable
fun unitPriceText(money: Money, dimension: String): String = perUnitText(money.text(), dimension)

@Composable
private fun perUnitText(text: String, dimension: String): String = stringResource(byDimension(dimension, Res.string.price_per_kg, Res.string.price_per_l, Res.string.price_per_un), text)

private fun byDimension(dimension: String, mass: StringResource, volume: StringResource, count: StringResource) = when (dimension) {
    "mass" -> mass
    "volume" -> volume
    else -> count
}

/**
 * O campo do preço (docs/fluxos.md, Regras comuns): pela [basis], a embalagem ou o lote, ou por kg, litro ou unidade,
 * como vier na etiqueta. O nome, o sufixo e os chips dizem qual se escreve, e mudar de chip lê o mesmo número no outro,
 * como se se tivesse escrito assim. Por baixo, o campo diz quanto dá no outro ("1,99 € por 750 g = 2,65 €/kg"). Sem
 * base (por presença), ou com uma base de 1 kg, 1 L ou 1 un, não há que escolher. [help] vai por baixo, menos com erro.
 */
@Composable
fun PriceField(
    text: String,
    onText: (String) -> Unit,
    perUnit: Boolean,
    onPerUnit: (Boolean) -> Unit,
    basis: PriceBasis?,
    dimension: String,
    label: String,
    invalid: Boolean,
    help: String? = null,
    imeAction: ImeAction = ImeAction.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val unitQty = unitPriceQty(dimension)
    val choice = basis?.takeIf { it.qty != unitQty }
    val byUnit = perUnit && choice != null
    val money = parsePrice(text)
    val equals = if (choice != null && money != null) {
        val (whole, unit) = if (byUnit) {
            pricePer(money.toString(), unitQty.toString(), choice.qty) to money
        } else {
            money to pricePer(money.toString(), choice.qty.toString(), unitQty)
        }
        val wholeText = choice.amount?.let { stringResource(Res.string.lot_price, whole.text(), it.text()) } ?: whole.text()
        val unitText = unitPriceText(unit, dimension)
        if (byUnit) stringResource(Res.string.price_equals, unitText, wholeText) else stringResource(Res.string.price_equals, wholeText, unitText)
    } else {
        null
    }
    // Como o prazo em horas ou dias: o campo com a largura toda, a unidade como sufixo e os chips por baixo.
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (byUnit) stringResource(byDimension(dimension, Res.string.price_field_kg, Res.string.price_field_l, Res.string.price_field_un)) else label) },
            suffix = { Text(if (byUnit) perUnitText("€", dimension) else "€") },
            supportingText = when {
                invalid -> ({ Text(stringResource(Res.string.price_invalid)) })
                equals != null || help != null -> ({ Column { listOfNotNull(equals, help).forEach { Text(it) } } })
                else -> null
            },
            isError = invalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction),
            keyboardActions = keyboardActions,
        )
        if (choice != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val whole = if (choice.isPack) Res.string.price_mode_pack else Res.string.price_mode_lot
                FilterChip(!byUnit, { onPerUnit(false) }, label = { Text(stringResource(whole)) })
                val unit = byDimension(dimension, Res.string.price_mode_kg, Res.string.price_mode_l, Res.string.price_mode_un)
                FilterChip(byUnit, { onPerUnit(true) }, label = { Text(stringResource(unit)) })
            }
        }
    }
}
