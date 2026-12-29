package io.github.leand12.grocy.client.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.catalog.profileName
import io.github.leand12.grocy.client.data.LabelDate
import io.github.leand12.grocy.client.data.parseLabelDate
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.lot_quality_review
import io.github.leand12.grocy.client.resources.lot_until
import io.github.leand12.grocy.client.resources.stock_label_before_thaw
import io.github.leand12.grocy.client.resources.days_count
import io.github.leand12.grocy.client.resources.lot_after_open
import io.github.leand12.grocy.client.resources.lot_after_thaw
import io.github.leand12.grocy.client.resources.lot_house_reminder
import io.github.leand12.grocy.client.resources.lot_house_reminder_same_day
import io.github.leand12.grocy.client.resources.lot_label
import io.github.leand12.grocy.client.resources.lot_profile
import io.github.leand12.grocy.client.resources.cancel
import io.github.leand12.grocy.client.resources.choose
import io.github.leand12.grocy.client.resources.clear_date
import io.github.leand12.grocy.client.resources.days
import io.github.leand12.grocy.client.resources.days_count
import io.github.leand12.grocy.client.resources.ic_error
import io.github.leand12.grocy.client.resources.ic_event
import io.github.leand12.grocy.client.resources.ic_event_upcoming
import io.github.leand12.grocy.client.resources.ic_hourglass_top
import io.github.leand12.grocy.client.resources.ic_lock_open
import io.github.leand12.grocy.client.resources.months_short
import io.github.leand12.grocy.client.resources.profile_hours
import io.github.leand12.grocy.client.resources.stock_check
import io.github.leand12.grocy.client.resources.stock_check_storage
import io.github.leand12.grocy.client.resources.stock_hours_invalid
import io.github.leand12.grocy.client.resources.stock_days_in_hours
import io.github.leand12.grocy.client.resources.stock_hours_count
import io.github.leand12.grocy.client.resources.stock_label_before
import io.github.leand12.grocy.client.resources.stock_label_best
import io.github.leand12.grocy.client.resources.stock_label_calendar
import io.github.leand12.grocy.client.resources.stock_label_date
import io.github.leand12.grocy.client.resources.stock_label_day
import io.github.leand12.grocy.client.resources.stock_label_field
import io.github.leand12.grocy.client.resources.stock_label_format
import io.github.leand12.grocy.client.resources.stock_label_frozen
import io.github.leand12.grocy.client.resources.stock_label_instructions_help
import io.github.leand12.grocy.client.resources.stock_label_instructions_reminder
import io.github.leand12.grocy.client.resources.stock_label_instructions_reminder_zero
import io.github.leand12.grocy.client.resources.stock_label_invalid
import io.github.leand12.grocy.client.resources.stock_label_none
import io.github.leand12.grocy.client.resources.stock_label_open
import io.github.leand12.grocy.client.resources.stock_label_original
import io.github.leand12.grocy.client.resources.stock_label_precision
import io.github.leand12.grocy.client.resources.stock_label_quality
import io.github.leand12.grocy.client.resources.stock_label_quality_end
import io.github.leand12.grocy.client.resources.stock_label_review
import io.github.leand12.grocy.client.resources.stock_label_skip
import io.github.leand12.grocy.client.resources.stock_label_skip_hint
import io.github.leand12.grocy.client.resources.stock_label_suggested
import io.github.leand12.grocy.client.resources.stock_label_thaw
import io.github.leand12.grocy.client.resources.stock_label_unknown
import io.github.leand12.grocy.client.resources.stock_label_unverified
import io.github.leand12.grocy.client.resources.stock_label_use
import io.github.leand12.grocy.client.resources.stock_limit_passed
import io.github.leand12.grocy.client.resources.stock_open_unknown
import io.github.leand12.grocy.client.resources.stock_open_day
import io.github.leand12.grocy.client.resources.stock_open_day_invalid
import io.github.leand12.grocy.client.resources.stock_open_day_pick
import io.github.leand12.grocy.client.resources.stock_open_day_reason
import io.github.leand12.grocy.client.resources.stock_open_day_reason_zero
import io.github.leand12.grocy.client.resources.stock_open_time
import io.github.leand12.grocy.client.resources.stock_open_time_invalid
import io.github.leand12.grocy.client.resources.stock_open_time_pick
import io.github.leand12.grocy.client.resources.stock_reminder
import io.github.leand12.grocy.client.resources.stock_refreeze
import io.github.leand12.grocy.client.resources.stock_storage_ambient
import io.github.leand12.grocy.client.resources.stock_storage_freezer
import io.github.leand12.grocy.client.resources.stock_storage_fridge
import io.github.leand12.grocy.client.resources.stock_verify
import io.github.leand12.grocy.client.resources.today_use_by
import io.github.leand12.grocy.client.ui.DueTag
import io.github.leand12.grocy.client.ui.DueTone
import io.github.leand12.grocy.client.ui.ListRow
import io.github.leand12.grocy.client.ui.dateText
import io.github.leand12.grocy.client.ui.dueText
import io.github.leand12.grocy.client.ui.dueTone
import io.github.leand12.grocy.client.ui.longDateText
import io.github.leand12.grocy.client.ui.today
import io.github.leand12.grocy.client.ui.whenText
import io.github.leand12.grocy.stock.LotDto
import io.github.leand12.grocy.stock.LotPreservation
import io.github.leand12.grocy.stock.isPastLimit
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** Atualiza os prazos em horas mesmo que a casa não tenha recebido alterações. */
internal fun stockClock() = flow {
    while (true) {
        emit(Unit)
        delay(30_000)
    }
}

internal fun LotDto.stockTone(day: LocalDate, days: Int, now: Instant = Clock.System.now()): DueTone? {
    if (isPastLimit(day.toString(), now)) return DueTone.Past
    if (preservation.issue != null) return DueTone.Soon
    val onlyOnDay = preservation.dueReason in listOf("review", "frozen")
    return dueTone(dueDate, day, if (onlyOnDay) 0 else days)?.let { DueTone.Soon }
}

@Composable
internal fun storageHint(storage: String?): String? = when (storage) {
    Storage.FRIDGE -> Res.string.stock_storage_fridge
    Storage.FREEZER -> Res.string.stock_storage_freezer
    Storage.AMBIENT -> Res.string.stock_storage_ambient
    else -> null
}?.let { stringResource(it) }

@Composable
private fun LabelDate.description(): String {
    val day = date ?: return stringResource(Res.string.stock_label_none)
    val wholePeriod = precision == "month" || precision == "year"
    val formatted = if (wholePeriod) shortText() else dateText(day)
    return stringResource(when (kind) {
        "use_by" -> Res.string.today_use_by
        // Como vem impresso: "antes de 25 dez", mas "antes do fim de abr 2027".
        "best_before" -> if (wholePeriod) Res.string.stock_label_quality_end else Res.string.stock_label_quality
        else -> Res.string.stock_label_unverified
    }, formatted)
}

internal fun LotPreservation?.printedLabel(): LabelDate? =
    this?.labelDate?.let { LabelDate(it, labelKind, labelPrecision) }

@Composable
private fun issueText(p: LotPreservation?): String? = when (p?.issue) {
    null -> null
    "storage" -> storageHint(p.requiredStorage) ?: stringResource(Res.string.stock_check_storage)
    "unknown_open" -> stringResource(Res.string.stock_open_unknown)
    "refreeze" -> stringResource(Res.string.stock_refreeze)
    "expired" -> stringResource(Res.string.stock_limit_passed)
    else -> stringResource(Res.string.stock_verify)
}

@Composable
private fun instructionText(p: LotPreservation): String? = p.instructionUntil?.let {
    stringResource(if (p.dueReason == "thaw") Res.string.stock_label_thaw else Res.string.stock_label_open, whenText(it))
}

/** Não dá um prazo de consumo a uma revisão nem a um lote sem rótulo. */
@Composable
internal fun stockDateText(due: String?, p: LotPreservation?, expired: Boolean = false): String? {
    if (expired) {
        if (p?.labelActive == true && p.labelKind == "use_by" && p.labelDate?.let { it < today().toString() } == true) {
            return p.printedLabel()?.description()
        }
        return p?.let { instructionText(it) } ?: stringResource(Res.string.stock_limit_passed)
    }
    issueText(p)?.let { return it }
    val date = due?.let { dateText(it) } ?: return null
    return when (p?.dueReason) {
        "use_by", "best_before", "unknown" -> p.printedLabel()?.description()
        "open", "thaw" -> instructionText(p) ?: stringResource(Res.string.stock_label_before, date)
        "review" -> stringResource(Res.string.stock_label_review, date)
        "frozen" -> stringResource(Res.string.stock_label_frozen, date)
        else -> stringResource(Res.string.stock_label_unverified, date)
    }
}

/**
 * Em Hoje, uma revisão anterior não pode esconder uma instrução nem o limite impresso. Cada uma vai na sua linha: juntas
 * com "·" liam-se como uma frase só (docs/fluxos.md, Os detalhes de uma linha).
 */
@Composable
internal fun attentionText(due: String?, p: LotPreservation?, expired: Boolean): String? {
    val status = stockDateText(due, p, expired)
    if (expired || p == null) return status
    val limit = p.takeIf { it.labelActive && it.labelKind == "use_by" }?.printedLabel()?.description()
    return listOfNotNull(status, limit, instructionText(p)).distinct().joinToString("\n").ifBlank { null }
}

/**
 * A validade de um lote numa etiqueta (docs/fluxos.md, Os detalhes de uma linha): a data curta, com a ampulheta e a cor
 * do tom, e com [relativeTo] como no "Hoje" ("passou há 3 dias"). O que a data quer dizer (rótulo, lembrete, instrução)
 * lê-se no lote. Uma instrução em horas mostra a hora, e um rótulo ao mês ou ao ano não inventa o dia. Um lote com
 * uma condição por confirmar não tem uma data que conte, por isso diz "Verificar", com o ícone do aviso.
 */
@Composable
internal fun StockDueTag(due: String?, p: LotPreservation?, tone: DueTone?, relativeTo: LocalDate? = null) {
    if (p?.issue != null && tone != DueTone.Past) {
        DueTag(stringResource(Res.string.stock_check), DueTone.Soon, Res.drawable.ic_error, describeTone = false)
        return
    }
    val instruction = p?.instructionUntil?.takeIf { p.dueReason == "open" || p.dueReason == "thaw" }
    val label = p.printedLabel()?.takeIf { p?.dueReason == "best_before" && it.precision != "day" }
    val text = when {
        instruction != null -> whenText(instruction)
        label != null -> label.shortText()
        due == null -> if (tone == DueTone.Past) stringResource(Res.string.stock_limit_passed) else return
        relativeTo != null -> dueText(due, relativeTo)
        else -> dateText(due)
    }
    DueTag(text, tone)
}

/** Um rótulo ao mês ou ao ano, como vem impresso: "abr 2027", "2027". */
@Composable
private fun LabelDate.shortText(): String {
    val day = date?.let(LocalDate::parse) ?: return text()
    if (precision == "year") return day.year.toString()
    // Na web, os meses chegam depois do primeiro desenho.
    val month = stringArrayResource(Res.array.months_short).getOrNull(day.month.ordinal) ?: return text()
    return "$month ${day.year}"
}

/** Uma linha da conservação de um lote: o que é ("Perfil", "Rótulo") e o valor. [current] é o prazo que conta agora. */
internal class LotFact(val label: String, val value: String, val current: Boolean = false)

/**
 * A conservação de um lote, cada coisa com o nome e o seu prazo (docs/clientes.md, O painel do lote): o perfil, o
 * rótulo, o que vale depois de aberto e de descongelado, e os lembretes. O prazo que conta agora vem marcado, e não se
 * repete noutro sítio do painel.
 */
@Composable
internal fun lotConservation(lot: LotLine): List<LotFact> {
    val p = lot.preservation ?: return emptyList()
    // Uma condição por confirmar não tem um prazo que conte; um limite ultrapassado conta sempre.
    val reason = p.dueReason.takeIf { p.issue == null || lot.tone == DueTone.Past }
    // Um rótulo que deixou de contar diz quando: ao congelar em casa, ou ao sair do Congelador, se já veio congelado.
    val label = p.printedLabel()?.description()?.let { text ->
        val inside = text.replaceFirstChar { it.lowercase() }
        when {
            p.labelActive -> text
            p.frozenAt != null -> stringResource(Res.string.stock_label_original, inside)
            else -> stringResource(Res.string.stock_label_before_thaw, inside)
        }
    }
    val until = p.instructionUntil?.let { whenText(it) }
    @Composable
    fun hours(count: Int, current: Boolean): String {
        val text = stringResource(Res.string.stock_hours_count, count)
        return if (current && until != null) stringResource(Res.string.lot_until, until, text) else text
    }
    val due = lot.dueDate?.let { dateText(it) }
    @Composable
    fun reminder(days: Int, current: Boolean): String {
        val text = if (days == 0) stringResource(Res.string.lot_house_reminder_same_day)
        else stringResource(Res.string.lot_house_reminder, pluralStringResource(Res.plurals.days_count, days, days))
        return if (current && due != null) stringResource(Res.string.lot_until, due, text.replaceFirstChar { it.lowercase() }) else text
    }
    // Um prazo do rótulo substitui o lembrete da casa, depois de aberto e depois de descongelado.
    val afterOpen = p.afterOpenHours?.let { hours(it, reason == "open") } ?: p.openReviewDays?.let { reminder(it, current = false) }
    // Depois de sair do Congelador, sem prazo do rótulo, o lembrete que conta é o do Frigorífico.
    val thawReview = reason == "review" && p.thawStartedAt != null && p.afterThawHours == null
    val afterThaw = p.afterThawHours?.let { hours(it, reason == "thaw") }
        ?: p.thawReviewDays?.takeIf { lot.storage == Storage.FREEZER || p.thawStartedAt != null }?.let { reminder(it, thawReview) }
    return listOfNotNull(
        p.profileKey?.let { LotFact(stringResource(Res.string.lot_profile), profileName(it)) },
        label?.let { LotFact(stringResource(Res.string.lot_label), it, reason in listOf("use_by", "best_before", "unknown")) },
        afterOpen?.let { LotFact(stringResource(Res.string.lot_after_open), it, reason == "open") },
        afterThaw?.let { LotFact(stringResource(Res.string.lot_after_thaw), it, reason == "thaw" || thawReview) },
        due?.takeIf { reason == "review" && !thawReview }?.let { LotFact(stringResource(Res.string.stock_reminder), it, current = true) },
        due?.takeIf { reason == "frozen" }?.let { LotFact(stringResource(Res.string.lot_quality_review), it, current = true) },
    )
}

/**
 * O título do aviso de um lote, no painel: o que se passa, sem a data, que está na linha dela da conservação. Null
 * quando não há aviso, ou quando é só um lembrete da casa que chegou.
 */
@Composable
internal fun lotAlertText(lot: LotLine): String? = when {
    lot.tone == DueTone.Past -> stringResource(Res.string.stock_limit_passed)
    else -> issueText(lot.preservation)
}

private val labelSaver = listSaver<LabelDate?, String>(
    save = { label -> if (label == null) emptyList() else listOf(label.date.orEmpty(), label.kind.orEmpty(), label.precision.orEmpty()) },
    restore = { parts -> if (parts.isEmpty()) null else LabelDate(parts[0].ifEmpty { null }, parts[1].ifEmpty { null }, parts[2].ifEmpty { null }) },
)

@Composable
internal fun rememberLabel(key: String? = null) =
    rememberSaveable(key, stateSaver = labelSaver) { mutableStateOf<LabelDate?>(null) }

/**
 * A data do rótulo de um lote, e só ela: um lembrete da casa não vem impresso, por isso tem a linha dele
 * ([ReminderRow]).
 */
@Composable
internal fun LabelRow(label: LabelDate?, ask: Boolean, onClick: () -> Unit) {
    ListRow(
        supportingContent = {
            Text(when {
                label != null -> label.description()
                ask -> stringResource(Res.string.stock_label_suggested)
                else -> stringResource(Res.string.stock_label_none)
            })
        },
        leadingContent = { Icon(painterResource(Res.drawable.ic_hourglass_top), null) },
        colors = SheetItemColors,
        modifier = Modifier.clickable(onClick = onClick),
    ) { Text(stringResource(Res.string.stock_label_date)) }
}

/** O lembrete da casa de um lote, à parte da data do rótulo. Só se lê: conta a partir da compra (docs/conservacao.md). */
@Composable
internal fun ReminderRow(on: LocalDate) {
    ListRow(
        supportingContent = { Text(longDateText(on)) },
        leadingContent = { Icon(painterResource(Res.drawable.ic_event_upcoming), null) },
        colors = SheetItemColors,
    ) { Text(stringResource(Res.string.stock_reminder)) }
}

/**
 * A data do rótulo: o que ele diz, nas frases como vêm impressas, e a data, escrita ou escolhida no calendário. "Sem
 * data" fica junto ao "Cancelar", como o "Sem validade" do calendário, e dispensa também o lembrete da casa. Os três
 * tipos num chip cada partiam-se em duas linhas num telemóvel, e "Não registar data" era um botão solto a meio.
 */
@Composable
internal fun LabelDialog(initial: LabelDate?, onDismiss: () -> Unit, onPick: (LabelDate) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(initial?.kind ?: "unknown") }
    var text by rememberSaveable { mutableStateOf(initial?.text().orEmpty()) }
    var calendar by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    val selected = parseLabelDate(text, kind)
    val title = stringResource(Res.string.stock_label_date)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(Modifier.selectableGroup()) {
                    listOf("use_by" to Res.string.stock_label_use, "best_before" to Res.string.stock_label_best, "unknown" to Res.string.stock_label_unknown).forEach { (id, name) ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(kind == id, role = Role.RadioButton) { kind = id },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(kind == id, onClick = null)
                            Text(stringResource(name), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                val error = invalid && selected == null
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text(stringResource(Res.string.stock_label_field)) },
                    placeholder = { Text(stringResource(Res.string.stock_label_day)) },
                    // O formato fica sempre à vista: o exemplo dentro do campo desaparece ao escrever.
                    supportingText = {
                        Text(stringResource(when {
                            error -> Res.string.stock_label_invalid
                            kind == "best_before" -> Res.string.stock_label_precision
                            else -> Res.string.stock_label_format
                        }))
                    },
                    singleLine = true,
                    isError = error,
                    trailingIcon = {
                        IconButton({ calendar = true }) {
                            Icon(painterResource(Res.drawable.ic_event), stringResource(Res.string.stock_label_calendar))
                        }
                    },
                )
                Text(stringResource(Res.string.stock_label_skip_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton({
                if (selected == null) invalid = true else {
                    onPick(selected)
                    onDismiss()
                }
            }) { Text(stringResource(Res.string.choose)) }
        },
        dismissButton = {
            Row {
                TextButton({
                    onPick(LabelDate())
                    onDismiss()
                }) { Text(stringResource(Res.string.stock_label_skip)) }
                TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) }
            }
        },
    )
    if (calendar) DateDialog(selected?.date, title, stringResource(Res.string.clear_date), onDismiss = { calendar = false }) {
        text = LabelDate(it).text()
    }
}

/** A hora de abertura no fuso da casa; null se for depois de agora. O ajuste de stock não a inventa: indica-se. */
internal fun openingInstant(day: LocalDate, hour: Int, minute: Int): Instant? =
    LocalDateTime(day, LocalTime(hour, minute)).toInstant(TimeZone.currentSystemDefault()).takeIf { it <= Clock.System.now() }

/**
 * Quando foi aberto um lote aberto sem hora: o dia no calendário e, a seguir, a hora. Escrever "DD/MM/AAAA HH:MM" à
 * mão pedia um formato que ninguém sabe de cor. [at] é o instante escolhido; [invalid], se passava de agora.
 */
@Composable
internal fun OpenedAtRow(at: String?, invalid: Boolean, onPick: (day: LocalDate, hour: Int, minute: Int) -> Unit) {
    var pickingDay by remember { mutableStateOf(false) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    ListRow(
        supportingContent = {
            Text(
                when {
                    invalid -> stringResource(Res.string.stock_open_time_invalid)
                    at != null -> whenText(at)
                    else -> stringResource(Res.string.stock_open_time_pick)
                },
                color = if (invalid) MaterialTheme.colorScheme.error else Color.Unspecified,
            )
        },
        leadingContent = { Icon(painterResource(Res.drawable.ic_lock_open), null) },
        colors = SheetItemColors,
        modifier = Modifier.clickable { pickingDay = true },
    ) { Text(stringResource(Res.string.stock_open_time)) }
    val title = stringResource(Res.string.stock_open_time)
    val initial = at?.let { Instant.parse(it).toLocalDateTime(TimeZone.currentSystemDefault()).date.toString() }
    if (pickingDay) DateDialog(initial, title, stringResource(Res.string.clear_date), onDismiss = { pickingDay = false }) { picked ->
        day = picked?.let(LocalDate::parse)
    }
    day?.let { picked -> TimeDialog(title, onDismiss = { day = null }) { hour, minute -> onPick(picked, hour, minute) } }
}

/** A hora, escrita em horas e minutos, como o relógio da casa (24 h). Começa na hora atual. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, onDismiss: () -> Unit, onPick: (hour: Int, minute: Int) -> Unit) {
    val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    val state = rememberTimePickerState(initialHour = now.hour, initialMinute = now.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state) },
        confirmButton = {
            TextButton({
                onPick(state.hour, state.minute)
                onDismiss()
            }) { Text(stringResource(Res.string.choose)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/**
 * Um prazo do rótulo (docs/conservacao.md), escrito em horas ou em dias, como vier impresso: "consumir em 24 horas",
 * "em 3 dias". Guarda-se sempre em horas ([text], vazio sem prazo), e um prazo guardado que dê dias certos abre em
 * dias. Com dias escolhidos, diz por baixo quanto dá ("3 dias = 72 h"), para 24 não passar por 24 horas.
 */
@Composable
internal fun InstructionHours(label: String, text: String, onChange: (String) -> Unit) {
    val saved = text.toIntOrNull()?.takeIf { it > 0 }
    var days by rememberSaveable { mutableStateOf(saved != null && saved % 24 == 0) }
    var number by rememberSaveable { mutableStateOf(if (days && saved != null) (saved / 24).toString() else text) }
    val value = number.trim().toIntOrNull()?.takeIf { it > 0 }
    val invalid = number.isNotBlank() && value == null
    // Um número que não serve vai como foi escrito, para quem valida o recusar.
    fun hours(typed: String, inDays: Boolean): String =
        typed.trim().toIntOrNull()?.takeIf { it > 0 }?.let { (if (inDays) it * 24 else it).toString() } ?: typed.trim()
    // Como na quantidade de Gastar outra: o campo com a largura toda e a unidade como sufixo; ao lado do número, os
    // chips apertavam o nome do prazo em duas linhas.
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            number,
            {
                number = it
                onChange(hours(it, days))
            },
            Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(label) },
            suffix = { Text(stringResource(if (days) Res.string.days else Res.string.profile_hours)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = invalid,
            supportingText = when {
                invalid -> ({ Text(stringResource(Res.string.stock_hours_invalid)) })
                days && value != null -> ({ Text(pluralStringResource(Res.plurals.stock_days_in_hours, value, value, value * 24)) })
                else -> null
            },
        )
        // Mudar de unidade lê o mesmo número na outra, como se se tivesse escrito assim.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to Res.string.profile_hours, true to Res.string.days).forEach { (inDays, name) ->
                FilterChip(days == inDays, {
                    days = inDays
                    onChange(hours(number, inDays))
                }, label = { Text(stringResource(name)) })
            }
        }
    }
}

/**
 * O que são as instruções do rótulo do lote, por cima dos prazos: o que a embalagem diz. Com [reminderDays], diz também
 * o lembrete da casa que vale sem prazo, para os dias do produto não se procurarem no campo, que fica vazio: um herdado
 * ali tornava uma estimativa da casa num limite.
 */
@Composable
internal fun LabelInstructionsHelp(reminderDays: Int?) {
    val text = when (reminderDays) {
        null -> stringResource(Res.string.stock_label_instructions_help)
        0 -> stringResource(Res.string.stock_label_instructions_reminder_zero)
        else -> stringResource(Res.string.stock_label_instructions_reminder, pluralStringResource(Res.plurals.days_count, reminderDays, reminderDays))
    }
    Text(text, style = MaterialTheme.typography.bodySmall)
}

/** Um prazo em horas como se diz: "3 dias" quando dá dias certos, senão "36 h". */
@Composable
internal fun durationText(hours: Int): String =
    if (hours % 24 == 0) pluralStringResource(Res.plurals.days_count, hours / 24, hours / 24) else stringResource(Res.string.stock_hours_count, hours)

/**
 * O dia em que foi aberto, num lote aberto sem data que só tem um lembrete em dias depois de aberto (o fiambre): a hora
 * não muda nada, por isso só se pede o dia. Por baixo, para que serve, com os [reminderDays] do lote: sem isso, pedir o
 * dia parecia um capricho. [invalid] se passava de hoje.
 */
@Composable
internal fun OpenedOnRow(day: String?, invalid: Boolean, reminderDays: Int?, onPick: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    ListRow(
        supportingContent = {
            Column {
                Text(
                    when {
                        invalid -> stringResource(Res.string.stock_open_day_invalid)
                        day != null -> longDateText(LocalDate.parse(day))
                        else -> stringResource(Res.string.stock_open_day_pick)
                    },
                    color = if (invalid) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
                when (reminderDays) {
                    null -> {}
                    0 -> Text(stringResource(Res.string.stock_open_day_reason_zero))
                    else -> Text(stringResource(Res.string.stock_open_day_reason, pluralStringResource(Res.plurals.days_count, reminderDays, reminderDays)))
                }
            }
        },
        leadingContent = { Icon(painterResource(Res.drawable.ic_lock_open), null) },
        colors = SheetItemColors,
        modifier = Modifier.clickable { picking = true },
    ) { Text(stringResource(Res.string.stock_open_day)) }
    if (picking) DateDialog(day, stringResource(Res.string.stock_open_day), stringResource(Res.string.clear_date), onDismiss = { picking = false }) { picked ->
        picked?.let { onPick(LocalDate.parse(it)) }
    }
}
