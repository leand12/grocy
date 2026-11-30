package io.github.leand12.grocy.client.ui

import androidx.compose.runtime.Composable
import io.github.leand12.grocy.catalog.UnitDto
import io.github.leand12.grocy.client.data.Amount
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.months_short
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
import kotlinx.datetime.toLocalDateTime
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
@Composable
fun unitLabel(unit: UnitDto): String = when (unit.code) {
    "g" -> stringResource(Res.string.unit_g)
    "kg" -> stringResource(Res.string.unit_kg)
    "ml" -> stringResource(Res.string.unit_ml)
    "cl" -> stringResource(Res.string.unit_cl)
    "dl" -> stringResource(Res.string.unit_dl)
    "l" -> stringResource(Res.string.unit_l)
    "tsp" -> stringResource(Res.string.unit_tsp)
    "tbsp" -> stringResource(Res.string.unit_tbsp)
    "cup" -> stringResource(Res.string.unit_cup)
    "pc" -> stringResource(Res.string.unit_pc)
    "dozen" -> stringResource(Res.string.unit_dozen)
    else -> unit.abbreviation ?: unit.name
}

@Composable
fun Amount.text(): String = "${value.display()} ${unitLabel(unit)}"

/** "28 fev", ou "28 fev 2027" noutro ano, a partir de uma data ISO ("2027-02-28"). */
@OptIn(ExperimentalTime::class)
@Composable
fun dateText(iso: String): String {
    val date = LocalDate.parse(iso)
    val months = stringArrayResource(Res.array.months_short)
    val thisYear = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year
    val day = "${date.day} ${months[date.month.ordinal]}"
    return if (date.year == thisYear) day else "$day ${date.year}"
}
