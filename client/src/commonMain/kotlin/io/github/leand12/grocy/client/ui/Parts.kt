package io.github.leand12.grocy.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.Packs
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.due_in
import io.github.leand12.grocy.client.resources.due_none
import io.github.leand12.grocy.client.resources.due_passed
import io.github.leand12.grocy.client.resources.due_today
import io.github.leand12.grocy.client.resources.due_tone_past
import io.github.leand12.grocy.client.resources.due_tone_soon
import io.github.leand12.grocy.client.resources.due_tomorrow
import io.github.leand12.grocy.client.resources.due_until
import io.github.leand12.grocy.client.resources.place_ambient
import io.github.leand12.grocy.client.resources.place_freezer
import io.github.leand12.grocy.client.resources.place_fridge
import io.github.leand12.grocy.client.resources.due_yesterday
import io.github.leand12.grocy.client.resources.expander_closed
import io.github.leand12.grocy.client.resources.expander_open
import io.github.leand12.grocy.client.resources.ic_air
import io.github.leand12.grocy.client.resources.ic_expand_less
import io.github.leand12.grocy.client.resources.ic_expand_more
import io.github.leand12.grocy.client.resources.ic_hourglass_empty
import io.github.leand12.grocy.client.resources.ic_hourglass_bottom
import io.github.leand12.grocy.client.resources.ic_hourglass_top
import io.github.leand12.grocy.client.resources.ic_lock_open
import io.github.leand12.grocy.client.resources.ic_mode_cool
import io.github.leand12.grocy.client.resources.ic_nest_eco_leaf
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
import org.jetbrains.compose.resources.StringResource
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

/**
 * Uma validade numa etiqueta, a vermelho se passou e a amarelo se está a acabar. O [label] é curto ("23 mar",
 * "termina amanhã"): o que a data quer dizer lê-se no lote. A cor e a ampulheta não chegam a um leitor de ecrã, por
 * isso o ícone diz o tom ("passou o prazo, 21 dez"), a não ser que [describeTone] seja false, quando o texto já o diz.
 */
@Composable
fun DueTag(label: String, tone: DueTone?, icon: DrawableResource = dueIcon(tone), describeTone: Boolean = true) {
    val (background, content) = when (tone) {
        DueTone.Past -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        DueTone.Soon -> MaterialTheme.extraColors.warnContainer to MaterialTheme.extraColors.onWarnContainer
        null -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val description = when (tone) {
        DueTone.Past -> stringResource(Res.string.due_tone_past)
        DueTone.Soon -> stringResource(Res.string.due_tone_soon)
        null -> null
    }
    Tag(label, background, content, icon, description.takeIf { describeTone })
}

/**
 * O ícone de uma validade, uma ampulheta que se vai esvaziando: cheia em cima, a esvaziar quando está
 * a acabar, e vazia quando passou.
 */
fun dueIcon(tone: DueTone?): DrawableResource = when (tone) {
    DueTone.Past -> Res.drawable.ic_hourglass_empty
    DueTone.Soon -> Res.drawable.ic_hourglass_bottom
    null -> Res.drawable.ic_hourglass_top
}

/** A cor de uma validade fora de uma etiqueta: vermelha se passou, amarela se está a acabar. */
@Composable
fun dueColor(tone: DueTone?): Color = when (tone) {
    DueTone.Past -> MaterialTheme.colorScheme.error
    DueTone.Soon -> MaterialTheme.extraColors.onWarnContainer
    null -> Color.Unspecified
}

/**
 * Um detalhe de uma linha: o texto e, se o tiver, o ícone do que é (o frio de um sítio, a marca).
 * Com [color], o ícone e o texto destacam-se, como uma validade a acabar. Com [iconDescription], o ícone diz a um
 * leitor de ecrã o que o texto não diz, como o tipo de um sítio ("Arca" é congelado).
 */
class Detail(val text: String, val icon: DrawableResource? = null, val color: Color = Color.Unspecified, val iconDescription: String? = null)

/**
 * Os detalhes de uma linha lado a lado, separados pelo espaço e não por "·", e cada um com o seu
 * ícone; os que não cabem passam para baixo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Details(details: List<Detail>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        details.forEach { detail ->
            val color = detail.color.takeOrElse { LocalContentColor.current }
            Row(verticalAlignment = Alignment.CenterVertically) {
                detail.icon?.let {
                    Icon(painterResource(it), detail.iconDescription, Modifier.size(16.dp), tint = color)
                    Spacer(Modifier.size(4.dp))
                }
                Text(detail.text, color = color)
            }
        }
    }
}

/**
 * As embalagens de um produto (docs/fluxos.md, Em embalagens), uma linha por tamanho, em colunas alinhadas:
 * o número de fechadas à direita, o conteúdo e, com o cadeado e a cinzento, o que há aberto. Uma
 * coluna vazia em todas as linhas não ocupa espaço. Cada célula é uma linha de texto com o mesmo estilo, por
 * isso as colunas ficam com as linhas à mesma altura.
 */
@Composable
fun PackLines(packs: Packs, style: TextStyle = LocalTextStyle.current) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val lock = mapOf(
        LOCK to InlineTextContent(Placeholder(1.em, 1.em, PlaceholderVerticalAlign.TextCenter)) {
            Icon(painterResource(Res.drawable.ic_lock_open), null, Modifier.fillMaxSize(), tint = muted)
        },
    )
    val counts = packs.lines.map { line -> line.count?.takeIf { it > 0 }?.let { AnnotatedString("$it ×") } }
    // Um tamanho só com abertas não diz o conteúdo: a linha é só o aberto.
    val sizes = packs.lines.map { line -> line.size?.text()?.takeIf { line.count != 0 }?.let(::AnnotatedString) }
    val opened = packs.lines.map { line ->
        line.opened?.text()?.let { buildAnnotatedString { appendInlineContent(LOCK, "🔓"); append(" "); append(it) } }
    }
    @Composable
    fun Cells(cells: List<AnnotatedString?>, alignment: Alignment.Horizontal = Alignment.Start, color: Color = Color.Unspecified) {
        if (cells.all { it == null }) return
        Column(horizontalAlignment = alignment) {
            cells.forEach { Text(it ?: AnnotatedString(""), style = style, color = color, maxLines = 1, softWrap = false, inlineContent = lock) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Cells(counts, Alignment.End)
        Cells(sizes)
        Cells(opened, color = muted)
    }
}

private const val LOCK = "lock"

/**
 * O ícone de um tipo de armazenamento frio (docs/fluxos.md, Regras comuns): o congelador e o frigorífico têm, o
 * ambiente não; com a folha do ambiente, é o [placeIcon].
 */
fun storageIcon(storage: String?): DrawableResource? = when (storage) {
    Storage.FREEZER -> Res.drawable.ic_mode_cool
    Storage.FRIDGE -> Res.drawable.ic_air
    else -> null
}

/**
 * O ícone do sítio de um lote: o floco de neve do Congelador, o ar frio do Frigorífico e a folha da Despensa (um
 * armário, a fruteira).
 */
fun placeIcon(storage: String?): DrawableResource = storageIcon(storage) ?: Res.drawable.ic_nest_eco_leaf

/** O nome do sítio de um lote (docs/fluxos.md, O sítio diz o frio): a Despensa, o Frigorífico ou o Congelador. */
fun placeNameRes(storage: String?): StringResource = when (storage) {
    Storage.FREEZER -> Res.string.place_freezer
    Storage.FRIDGE -> Res.string.place_fridge
    else -> Res.string.place_ambient
}

@Composable
fun placeName(storage: String?): String = stringResource(placeNameRes(storage))

@Composable
fun Tag(text: String, background: Color, content: Color, icon: DrawableResource? = null, iconDescription: String? = null) {
    Row(
        Modifier.background(background, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), iconDescription, Modifier.size(14.dp), tint = content)
            Spacer(Modifier.size(4.dp))
        }
        // Uma etiqueta não se parte: num sítio apertado, quem a mostra passa-a para baixo.
        Text(text, style = MaterialTheme.typography.labelSmall, color = content, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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

/**
 * Um clique numa forma arredondada, recortada, com o anel do foco do teclado nessa forma (ver o GrocyTheme). O anel por
 * omissão é um retângulo: dentro de um recorte arredondado, perdia os cantos. [shape] tem de ser sempre a mesma
 * instância, como pede o ripple: uma constante.
 */
fun Modifier.shapedClickable(shape: Shape, enabled: Boolean = true, onClickLabel: String? = null, onClick: () -> Unit): Modifier =
    clip(shape).clickable(interactionSource = null, indication = ripple(focusRingShape = shape), enabled = enabled, onClickLabel = onClickLabel, onClick = onClick)

/** O título de uma secção, a verde, com um texto opcional à direita. [inset] é a margem dos lados, para alinhar com o que vem por baixo. */
@Composable
fun SectionHeader(title: String, trailing: String? = null, inset: Dp = 16.dp) {
    Row(Modifier.fillMaxWidth().padding(start = inset, end = inset, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Uma nota cinzenta, num cartão, com um ícone opcional: um aviso, ou o que diz uma parte de um ecrã sem nada ("Nada
 * planeado para hoje."). Com [action] (um "Tentar outra vez"), o botão fica à direita do texto.
 */
@Composable
fun InfoNote(
    text: String,
    icon: DrawableResource? = null,
    modifier: Modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = if (action == null) Alignment.Top else Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(10.dp))
        }
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) {
            Spacer(Modifier.size(8.dp))
            action()
        }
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

/**
 * Opções que ficam escondidas até se pedirem (docs/clientes.md, Formulários): o [title] a verde, com a seta, e por baixo
 * o [content]. É a única forma de esconder campos, nos formulários e nos painéis. Com [forceOpen] (um campo com erro lá
 * dentro), não se fecha.
 */
@Composable
fun Expander(title: String, forceOpen: Boolean = false, initiallyOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    val shown = expanded || forceOpen
    // Um leitor de ecrã diz se as opções estão à vista, como diria de um menu.
    val state = stringResource(if (shown) Res.string.expander_open else Res.string.expander_closed)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { expanded = !shown }.semantics { stateDescription = state },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Icon(painterResource(if (shown) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more), null)
    }
    if (shown) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** Um sim ou não numa linha: a caixa e o texto, e o toque conta em toda a linha. Um chip lia-se como um filtro. */
@Composable
fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
