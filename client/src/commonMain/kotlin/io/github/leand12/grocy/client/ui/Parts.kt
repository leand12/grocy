package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.due_in
import io.github.leand12.grocy.client.resources.due_none
import io.github.leand12.grocy.client.resources.due_passed
import io.github.leand12.grocy.client.resources.due_today
import io.github.leand12.grocy.client.resources.due_tomorrow
import io.github.leand12.grocy.client.resources.due_until
import io.github.leand12.grocy.client.resources.due_yesterday
import io.github.leand12.grocy.client.resources.when_date
import io.github.leand12.grocy.client.resources.when_today
import io.github.leand12.grocy.client.resources.weekdays
import io.github.leand12.grocy.client.resources.when_yesterday
import io.github.leand12.grocy.client.ui.theme.extraColors
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** O dia de hoje no fuso do telemóvel, que está na casa. */
@OptIn(ExperimentalTime::class)
fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

/** Como uma validade se destaca: passou a data, está dentro dos dias de aviso, ou nada. */
enum class DueTone { Past, Soon }

fun dueTone(due: String?, today: LocalDate, soonDays: Int): DueTone? {
    val days = today.daysUntil(LocalDate.parse(due ?: return null))
    return when {
        days < 0 -> DueTone.Past
        days <= soonDays -> DueTone.Soon
        else -> null
    }
}

/** "passou há 2 dias", "termina amanhã", "até 28 fev". */
@Composable
fun dueText(due: String?, today: LocalDate): String {
    if (due == null) return stringResource(Res.string.due_none)
    val days = today.daysUntil(LocalDate.parse(due))
    return when {
        days < -1 -> pluralStringResource(Res.plurals.due_passed, -days, -days)
        days == -1 -> stringResource(Res.string.due_yesterday)
        days == 0 -> stringResource(Res.string.due_today)
        days == 1 -> stringResource(Res.string.due_tomorrow)
        days <= 7 -> pluralStringResource(Res.plurals.due_in, days, days)
        else -> stringResource(Res.string.due_until, dateText(due))
    }
}

/** A data de uma validade, a vermelho se passou e a amarelo se está a acabar. */
@Composable
fun DueTag(due: String, tone: DueTone?) {
    val (background, content) = when (tone) {
        DueTone.Past -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        DueTone.Soon -> MaterialTheme.extraColors.warnContainer to MaterialTheme.extraColors.onWarnContainer
        null -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Tag(dateText(due), background, content)
}

@Composable
fun Tag(text: String, background: Color, content: Color, icon: DrawableResource? = null) {
    Row(
        Modifier.background(background, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(14.dp), tint = content)
            Spacer(Modifier.size(4.dp))
        }
        Text(text, style = MaterialTheme.typography.labelSmall, color = content, fontWeight = FontWeight.Medium)
    }
}

/** "Segunda, 30 nov": o dia da semana e a data. */
@Composable
fun longDateText(date: LocalDate): String {
    // Como os meses, os nomes dos dias chegam depois do primeiro desenho na web.
    val day = stringArrayResource(Res.array.weekdays).getOrNull(date.dayOfWeek.isoDayNumber - 1)
    val short = dateText(date.toString())
    return if (day != null) "$day, $short" else short
}

/** Quando foi: "hoje, 08:05", "ontem, 19:10" ou "28 nov, 19:10". */
@OptIn(ExperimentalTime::class)
@Composable
fun whenText(instant: String): String {
    val at = Instant.parse(instant)
    val date = at.toLocalDateTime(TimeZone.currentSystemDefault()).date
    val time = timeText(at.toEpochMilliseconds())
    val today = today()
    return when (date) {
        today -> stringResource(Res.string.when_today, time)
        today.minus(DatePeriod(days = 1)) -> stringResource(Res.string.when_yesterday, time)
        else -> stringResource(Res.string.when_date, dateText(date.toString()), time)
    }
}

/** O título de uma secção, a verde, com um texto opcional à direita. */
@Composable
fun SectionHeader(title: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Uma nota cinzenta, com um ícone opcional. */
@Composable
fun InfoNote(text: String, icon: DrawableResource? = null, modifier: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(10.dp))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Uma linha de lista: o ListItem do Material3 com as medidas de antes do Compose 1.13. O da 1.13
 * arredonda os cantos, tem mais margem em cima e em baixo e aperta o espaço à volta do texto; nas
 * linhas com fundo e nas miniaturas, isso notava-se.
 */
@Composable
fun ListRow(
    modifier: Modifier = Modifier,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    colors: ListItemColors = ListItemDefaults.colors(),
    content: @Composable () -> Unit,
) {
    val touchSize = LocalMinimumInteractiveComponentSize.current
    ListItem(
        modifier = modifier,
        leadingContent = leadingContent?.let { { RowSide(PaddingValues(end = 4.dp), touchSize, it) } },
        trailingContent = trailingContent?.let { { RowSide(PaddingValues(start = 4.dp), touchSize, it) } },
        supportingContent = supportingContent,
        shapes = ListItemDefaults.shapes(shape = RectangleShape),
        colors = colors,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        content = content,
    )
}

/**
 * O que fica de um lado do texto numa [ListRow]. O ListItem deixa 12dp até ao texto, e antes eram 16; e
 * desconta a margem à área de toque dos botões, que assim encolhiam, por isso repõe-se a de fora.
 */
@Composable
private fun RowSide(gap: PaddingValues, touchSize: Dp, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides touchSize) {
        Box(Modifier.padding(gap)) { content() }
    }
}

/** Um ecrã vazio, ou sem rede: o ícone, o título, o texto e uma ação opcional. */
@Composable
fun EmptyState(icon: DrawableResource, title: String, text: String? = null, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (text != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        action()
    }
}
