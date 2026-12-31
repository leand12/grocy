package io.github.leand12.grocy.client.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.choose
import io.github.leand12.grocy.client.resources.ic_add
import io.github.leand12.grocy.client.resources.ic_remove
import io.github.leand12.grocy.client.resources.rotation_create
import io.github.leand12.grocy.client.resources.rotation_delete
import io.github.leand12.grocy.client.resources.rotation_edit
import io.github.leand12.grocy.client.resources.rotation_ends
import io.github.leand12.grocy.client.resources.rotation_fewer_weeks
import io.github.leand12.grocy.client.resources.rotation_more_weeks
import io.github.leand12.grocy.client.resources.rotation_name
import io.github.leand12.grocy.client.resources.rotation_name_hint
import io.github.leand12.grocy.client.resources.rotation_new
import io.github.leand12.grocy.client.resources.rotation_new_note
import io.github.leand12.grocy.client.resources.rotation_no_end
import io.github.leand12.grocy.client.resources.rotation_starts
import io.github.leand12.grocy.client.resources.rotation_weeks
import io.github.leand12.grocy.client.resources.rotation_weeks_label
import io.github.leand12.grocy.client.resources.save
import io.github.leand12.grocy.client.stock.rememberFullSheetState
import io.github.leand12.grocy.client.ui.BusyContent
import io.github.leand12.grocy.client.ui.IconAction
import io.github.leand12.grocy.client.ui.SaveButton
import io.github.leand12.grocy.client.ui.longDateText
import io.github.leand12.grocy.client.ui.rememberFormSheetState
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.plan.RotationDto
import io.github.leand12.grocy.plan.RotationInput
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** O ciclo vai de 1 a 8 semanas (docs/plano.md, Rotações). */
private val WEEK_COUNTS = 1..8

/**
 * Criar ([rotation] null) ou editar uma rotação: o nome, as semanas do ciclo, a segunda-feira em que
 * começa e, ao editar, o último dia. A API guarda o fim exclusivo; aqui escolhe-se o último dia.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotationFormSheet(rotation: RotationDto?, busy: Boolean, onSave: (RotationInput) -> Unit, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null) {
    var name by rememberSaveable { mutableStateOf(rotation?.name.orEmpty()) }
    var weeks by rememberSaveable { mutableStateOf(rotation?.weekCount ?: 1) }
    var starts by remember { mutableStateOf(rotation?.startsOn?.let(LocalDate::parse) ?: mondayOf(today())) }
    var lastDay by remember { mutableStateOf(rotation?.endsOn?.let { LocalDate.parse(it).minus(DatePeriod(days = 1)) }) }
    var picking by remember { mutableStateOf<String?>(null) }
    // Apagar ou guardar: a roda fica no botão em que se tocou.
    var deleting by remember { mutableStateOf(false) }
    val initial = remember { listOf(name, weeks, starts, lastDay) }
    val dirty = listOf(name, weeks, starts, lastDay) != initial
    val sheet = rememberFormSheetState(dirty, onDismiss)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet.sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(if (rotation == null) Res.string.rotation_new else Res.string.rotation_edit), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.rotation_name)) },
                placeholder = { Text(stringResource(Res.string.rotation_name_hint)) },
                singleLine = true,
            )
            Text(stringResource(Res.string.rotation_weeks_label), style = MaterialTheme.typography.labelLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(Res.drawable.ic_remove, Res.string.rotation_fewer_weeks, { weeks-- }, enabled = weeks > WEEK_COUNTS.first, outlined = true)
                Text(pluralStringResource(Res.plurals.rotation_weeks, weeks, weeks), Modifier.padding(horizontal = 16.dp))
                IconAction(Res.drawable.ic_add, Res.string.rotation_more_weeks, { weeks++ }, enabled = weeks < WEEK_COUNTS.last, outlined = true)
            }
            Text(stringResource(Res.string.rotation_starts), style = MaterialTheme.typography.labelLarge)
            OutlinedButton({ picking = "starts" }) { Text(longDateText(starts)) }
            if (rotation == null) {
                Text(stringResource(Res.string.rotation_new_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(stringResource(Res.string.rotation_ends), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ picking = "ends" }) { Text(lastDay?.let { longDateText(it) } ?: stringResource(Res.string.rotation_no_end)) }
                    if (lastDay != null) TextButton({ lastDay = null }) { Text(stringResource(Res.string.rotation_no_end)) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton({
                        deleting = true
                        onDelete()
                    }, enabled = !busy) { BusyContent(busy && deleting) { Text(stringResource(Res.string.rotation_delete), color = MaterialTheme.colorScheme.error) } }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(sheet.leave) { Text(stringResource(Res.string.cancel)) }
                    SaveButton(
                        {
                            deleting = false
                            val ends = lastDay?.plus(DatePeriod(days = 1))?.toString()
                            onSave(RotationInput(name.trim(), weeks, starts.toString(), ends))
                        },
                        dirty = dirty,
                        busy = busy && !deleting,
                        enabled = name.isNotBlank() && !busy,
                        label = stringResource(if (rotation == null) Res.string.rotation_create else Res.string.save),
                    )
                }
            }
        }
    }

    when (picking) {
        "starts" -> DateDialog(starts, mondaysOnly = true, onDismiss = { picking = null }) { starts = it }
        "ends" -> DateDialog(lastDay ?: starts, mondaysOnly = false, after = starts, onDismiss = { picking = null }) { lastDay = it }
    }
}

/** O calendário do Material 3, que trabalha em milissegundos UTC à meia-noite. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Composable
private fun DateDialog(initial: LocalDate, mondaysOnly: Boolean, after: LocalDate? = null, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    fun LocalDate.millis() = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
    fun Long.date() = Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.UTC).date
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = initial.millis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val date = utcTimeMillis.date()
                // Uma rotação começa sempre numa segunda-feira, o início da semana A.
                return (!mondaysOnly || date.dayOfWeek == DayOfWeek.MONDAY) && (after == null || date >= after)
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                picker.selectedDateMillis?.let { onPick(it.date()) }
                onDismiss()
            }) { Text(stringResource(Res.string.choose)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    ) {
        // Desliza numa janela baixa, como no calendário do lote.
        DatePicker(picker, modifier = Modifier.verticalScroll(rememberScrollState()))
    }
}
