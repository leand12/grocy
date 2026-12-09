package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.data.Packs
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.months_short
import io.github.leand12.grocy.client.resources.unit_automatic
import io.github.leand12.grocy.client.resources.unit_cl
import io.github.leand12.grocy.client.resources.unit_cup
import io.github.leand12.grocy.client.resources.unit_dl
import io.github.leand12.grocy.client.resources.unit_dozen
import io.github.leand12.grocy.client.resources.unit_g
import io.github.leand12.grocy.client.resources.unit_kg
import io.github.leand12.grocy.client.resources.unit_l
import io.github.leand12.grocy.client.resources.unit_ml
import io.github.leand12.grocy.client.resources.unit_pc
import io.github.leand12.grocy.client.resources.unit_tbsp
import io.github.leand12.grocy.client.resources.unit_tsp
import io.github.leand12.grocy.money.Money
import io.github.leand12.grocy.units.Quantity
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// Os números mostram-se em pt-PT, com vírgula. Nunca passam por vírgula flutuante: são Quantity e Money.

fun Quantity.display(): String = toString().replace('.', ',')

/** "1,29 €", a partir do texto decimal da API. */
fun moneyText(price: String): String = Money.parse(price).toString().replace('.', ',') + " €"

/** A hora local ("18:42"). */
@OptIn(ExperimentalTime::class)
fun timeText(millis: Long): String {
    val time = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault())
    return "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
}

/** As unidades do sistema traduzem-se pelo código; as da casa já vêm escritas por quem as criou. */
private fun systemUnit(unit: UnitDto): StringResource? = when (unit.code) {
    "g" -> Res.string.unit_g
    "kg" -> Res.string.unit_kg
    "ml" -> Res.string.unit_ml
    "cl" -> Res.string.unit_cl
    "dl" -> Res.string.unit_dl
    "l" -> Res.string.unit_l
    "tsp" -> Res.string.unit_tsp
    "tbsp" -> Res.string.unit_tbsp
    "cup" -> Res.string.unit_cup
    "pc" -> Res.string.unit_pc
    "dozen" -> Res.string.unit_dozen
    else -> null
}

@Composable
fun unitLabel(unit: UnitDto): String = systemUnit(unit)?.let { stringResource(it) } ?: unit.abbreviation ?: unit.name

/**
 * Uma unidade de visualização, para a escolher: a base da massa e do volume é automática, e passa a kg
 * ou a L quando chega a 1 deles ("Automático (g, kg)").
 */
@Composable
fun displayUnitLabel(unit: UnitDto): String = when (unit.code.takeIf { unit.isBase }) {
    "g" -> stringResource(Res.string.unit_automatic, stringResource(Res.string.unit_g), stringResource(Res.string.unit_kg))
    "ml" -> stringResource(Res.string.unit_automatic, stringResource(Res.string.unit_ml), stringResource(Res.string.unit_l))
    else -> unitLabel(unit)
}

@Composable
fun Amount.text(): String = "${value.display()} ${unitLabel(unit)}"

/** "8 × 330 ml + 6 × 200 ml", e o resto no fim ("2 × 1 kg + 500 g"). */
@Composable
fun Packs.text(): String = (packs.map { (count, pack) -> "$count × ${pack.text()}" } + listOfNotNull(rest?.text())).joinToString(" + ")

// As mesmas, fora da composição: para os avisos, que se montam numa corrotina.
suspend fun unitLabelText(unit: UnitDto): String = systemUnit(unit)?.let { getString(it) } ?: unit.abbreviation ?: unit.name

suspend fun Amount.label(): String = "${value.display()} ${unitLabelText(unit)}"

/** "28 fev", ou "28 fev 2027" noutro ano, a partir de uma data ISO ("2027-02-28"). */
@OptIn(ExperimentalTime::class)
@Composable
fun dateText(iso: String): String {
    val date = LocalDate.parse(iso)
    // Na web, os resources carregam-se depois: no primeiro desenho a lista ainda vem vazia.
    val months = stringArrayResource(Res.array.months_short)
    val thisYear = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year
    val month = months.getOrNull(date.month.ordinal)
    val day = if (month != null) "${date.day} $month" else "${date.day}/${date.month.number}"
    return if (date.year == thisYear) day else "$day ${date.year}"
}
