package io.github.leand12.grocy.stock

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.catalog.BasicFood
import io.github.leand12.grocy.catalog.CatalogTree
import io.github.leand12.grocy.catalog.catalogTree
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.Profiles
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.db.enums.DueKind
import io.github.leand12.grocy.db.enums.StorageKind
import io.github.leand12.grocy.db.tables.records.ProductBarcodeRecord
import io.github.leand12.grocy.db.tables.records.StockLotRecord
import io.github.leand12.grocy.parseLiteral
import org.jooq.DSLContext
import io.ktor.http.HttpStatusCode
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import kotlin.time.toKotlinInstant

internal val StockLotRecord.isOpen get() = openedOn != null || openingUnknown == true

/** Amanhã e nos dias seguintes não se sabe a hora da refeição. Não contar com um lote que só cobre parte do dia. */
internal fun StockLotRecord.canUse(clock: Clock, date: LocalDate = LocalDate.now(clock)): Boolean {
    val at = if (date == LocalDate.now(clock)) clock.instant() else date.plusDays(1).atStartOfDay(clock.zone).toInstant().minusNanos(1)
    return toDto().canUseAutomatically(date.toString(), at.toKotlinInstant())
}

private fun invalid(message: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, "invalid_preservation", message)

/** Uma data só vem do rótulo (`label`); `auto`, ou NULL, usa o lembrete, e `skip` dispensa-o. */
internal fun StockLotRecord.setDate(mode: String?, date: LocalDate?, kind: String?, precision: String?) {
    if (mode != "label" && (kind != null || precision != null)) invalid("Falta indicar que a data é do rótulo")
    if (mode != "label" && date != null) invalid("Uma data explícita exige o modo de rótulo")
    dateSkipped = mode == "skip"
    labelDate = null
    labelKind = null
    labelPrecision = null
    when (mode) {
        null, "skip", "auto" -> Unit
        "label" -> {
            labelDate = date ?: invalid("Falta a data do rótulo")
            labelKind = kind?.takeUnless { it == "unknown" }?.let { parseLiteral<DueKind>("labelKind", it) }
            labelPrecision = precision ?: "day"
            if (labelPrecision != "day" && labelKind != DueKind.best_before) invalid("Só a data de preferência admite mês ou ano")
            when (labelPrecision) {
                "day" -> Unit
                "month" -> if (date.dayOfMonth != date.lengthOfMonth()) invalid("Usa o último dia do mês indicado")
                "year" -> if (date.dayOfYear != date.lengthOfYear()) invalid("Usa o último dia do ano indicado")
                else -> invalid("Precisão de data desconhecida")
            }
        }
        else -> invalid("Modo de data desconhecido")
    }
}

internal class StoragePlan(tx: DSLContext) {
    /** O catálogo, para as regras dos lotes; só se lê se o batch precisar dele. */
    val tree: CatalogTree by lazy { tx.catalogTree() }
}

/**
 * As condições de um lote novo, lidas do perfil do código ou do produto. O sítio é o [requested] ou, sem ele, o que o
 * perfil pede; num perfil sem sítio, o dos outros lotes ([near]) ou a Despensa.
 */
internal fun StoragePlan.capture(lot: StockLotRecord, barcode: ProductBarcodeRecord?, requested: StorageKind?, near: StorageKind? = null) = with(lot) {
    val food = productId.toString()
    val key = barcode?.profileKey
    profileKey = tree.profileKey(food, key)
    val profile = Profiles.get(profileKey)
    requiredStorage = profile?.defaultStorage?.let(StorageKind::valueOf)
    val required = requiredStorage
    val actual = requested ?: required ?: near ?: StorageKind.ambient
    storage = actual
    purchaseReviewDays = actual.takeUnless { it == StorageKind.freezer }?.let { tree.dueDays(food, it.literal, key).value }
    openReviewDays = tree.dueDays(food, LotEvent.OPEN, key).value
    priorityOpenReview = tree.basicFood(food, key) == BasicFood.HAM
    freezeReviewDays = tree.dueDays(food, StorageKind.freezer.literal, key).value
    thawReviewDays = tree.dueDays(food, StorageKind.fridge.literal, key).value
    openStorage = profile?.afterOpenStorage?.let(StorageKind::valueOf)
    afterOpenHours = barcode?.afterOpenHours
    afterThawHours = barcode?.afterThawHours
    openingQty = barcode?.openingQty ?: barcode?.packQty
    // Mais frio do que o perfil pede não faz mal; mais quente, ou o Congelador sem se ter congelado, fica por verificar.
    if (Storage.unsuitable(actual.literal, required?.literal)) preservationIssue = "storage"
}

/**
 * As instruções são simultâneas. Só se usa a menor das que se aplicam a esta fase.
 * A congelação doméstica confirmada desativa os prazos do fresco sem apagar as datas.
 */
internal fun StockLotRecord.project(zone: ZoneId) {
    val active = labelActive != false
    val label = labelDate?.takeIf { active }?.let { AttentionDate(it.toString(), labelKind?.literal ?: "unknown") }
    val frozen = frozenAt != null && thawStartedAt == null
    val openLimit = openedAt?.takeIf { active || (frozen && it > frozenAt) || (thawStartedAt != null && it >= thawStartedAt) }
        ?.let { at -> afterOpenHours?.let { at.plusHours(it.toLong()) } }
    // A instrução depois de descongelado conta da saída do Congelador: mais cedo do que o rótulo pede, nunca mais tarde.
    val thawLimit = thawStartedAt?.let { at -> afterThawHours?.let { at.plusHours(it.toLong()) } }
    instructionUntil = listOfNotNull(openLimit, thawLimit).minOrNull()
    val instruction = instructionUntil?.let {
        AttentionDate(it.atZoneSameInstant(zone).toLocalDate().toString(), if (it == thawLimit) "thaw" else "open")
    }
    val initial = if (active && label == null) {
        purchaseReviewDays?.let { purchasedOn?.plusDays(it.toLong()) }
    } else null
    val opened = openReviewDate()
    val quality = if (frozen && !active) freezeReviewDays?.let {
        frozenAt!!.atZoneSameInstant(zone).toLocalDate().plusDays(it.toLong())
    } else null
    // Descongelado sem instrução na embalagem: o lembrete da casa do Frigorífico, a contar da saída do Congelador.
    val thawed = if (thawStartedAt != null && afterThawHours == null) thawReviewDays?.let {
        thawStartedAt!!.atZoneSameInstant(zone).toLocalDate().plusDays(it.toLong())
    } else null
    reviewOn = if (dateSkipped == true || preservationIssue != null) null else listOfNotNull(initial, opened, quality, thawed).minOrNull()
    val review = reviewOn?.let { AttentionDate(it.toString(), if (it == quality) "frozen" else "review") }
    val next = nextAttention(label, instruction, review)
    dueDate = next?.on?.let(LocalDate::parse)
    dueReason = next?.reason
}

internal fun StockLotRecord.openReviewDate(): LocalDate? {
    if (labelActive == false || afterOpenHours != null || requiredStorage == StorageKind.freezer) return null
    return openReviewDays?.let { openedOn?.plusDays(it.toLong()) }
}

internal fun Ledger.markOpened(lot: StockLotRecord, known: Boolean, cut: Boolean) = with(lot) {
    openingUnknown = !known
    openedOn = today.takeIf { known }
    openedAt = OffsetDateTime.now(clock).takeIf { known }
    val inFreezer = storage == StorageKind.freezer
    val move = openStorage
    if (!cut && Profiles.get(profileKey)?.cutOnly == true) openReviewDays = null
    if (!inFreezer && move != null && (cut || Profiles.get(profileKey)?.cutOnly != true)) {
        requiredStorage = move
        storage = move
        if (preservationIssue == "storage") preservationIssue = "verify"
    }
    // Só se pede o que é preciso para contar: a hora, para um prazo em horas; o dia, para um lembrete depois de aberto.
    // Ir para o frio, sem prazo nem lembrete, não precisa de nada.
    if (!known && (afterOpenHours != null || openReviewDays != null) && preservationIssue == null) {
        preservationIssue = "unknown_open"
    }
    project(clock.zone)
}

internal fun Ledger.moved(lot: StockLotRecord, original: StockLotRecord, into: StorageKind, confirmed: Boolean) = with(lot) {
    val was = storage
    // Congelar em casa pede sempre a confirmação das condições.
    if (into == StorageKind.freezer && !confirmed) {
        throw ApiException(HttpStatusCode.BadRequest, "freeze_not_confirmed", "Confirma as condições antes de congelar")
    }
    val now = OffsetDateTime.now(clock)
    val expired = original.toDto().isPastLimit(today.toString(), clock.instant().toKotlinInstant())
    when {
        was == into -> Unit
        preservationIssue == "refreeze" || preservationIssue == "expired" -> Unit
        // Saiu de um sítio que não servia: no certo, ou noutro mais frio, ainda fica por verificar, porque esteve fora dele.
        preservationIssue == "storage" && !Storage.unsuitable(into.literal, requiredStorage?.literal) -> preservationIssue = "verify"
        into == StorageKind.freezer -> {
            preservationIssue = when {
                expired -> "expired"
                thawStartedAt != null -> "refreeze"
                !original.canUse(clock) -> "verify"
                else -> null
            }
            if (preservationIssue == null) {
                frozenAt = now
                labelActive = false
                requiredStorage = StorageKind.freezer
            }
        }
        was == StorageKind.freezer -> {
            when {
                expired -> preservationIssue = "expired"
                !original.canUse(clock) -> preservationIssue = "verify"
                else -> {
                    labelActive = false
                    thawStartedAt = now
                    requiredStorage = StorageKind.fridge
                    preservationIssue = if (into == StorageKind.fridge) null else "storage"
                }
            }
        }
        Storage.unsuitable(into.literal, requiredStorage?.literal) -> preservationIssue = "storage"
    }
    storage = into
    project(clock.zone)
}

/** Sem `dateMode`, a correção conserva o rótulo; a data só se corrige com ele (docs/stock.md, Editar um lote). */
internal fun StockLotRecord.correct(input: LotInput, date: LocalDate?, clock: Clock) {
    if (input.dateMode != null || input.labelKind != null || input.labelPrecision != null || date != null) {
        setDate(input.dateMode, date, input.labelKind, input.labelPrecision)
        // Só pode ficar inativo um limite que ainda valia na transição.
        val transition = frozenAt ?: thawStartedAt
        if (transition != null && labelKind == DueKind.use_by &&
            labelDate!! < transition.atZoneSameInstant(clock.zone).toLocalDate()
        ) {
            preservationIssue = "expired"
            labelActive = true
        } else if (input.dateMode == "label" && preservationIssue == "expired") {
            // Uma correção pode justificar rever o lote, nunca inventar uma congelação atempada.
            labelActive = transition == null
            preservationIssue = "verify"
        }
    }
    input.skipReview?.let { dateSkipped = it }
    if (input.updateInstructions || input.afterOpenHours != null) {
        afterOpenHours = input.afterOpenHours?.also { if (it <= 0) invalid("Prazo de abertura inválido") }
    }
    if (input.updateInstructions || input.afterThawHours != null) {
        afterThawHours = input.afterThawHours?.also { if (it <= 0) invalid("Prazo de descongelação inválido") }
    }
    // Só o dia chega a um lembrete em dias; um prazo em horas precisa da hora (openedAt).
    input.openedOn?.let { text ->
        if (!isOpen) invalid("O lote ainda está fechado")
        if (afterOpenHours != null) invalid("Um prazo em horas precisa da hora de abertura")
        val day = try {
            LocalDate.parse(text)
        } catch (_: DateTimeParseException) {
            invalid("Dia de abertura inválido")
        }
        if (day > LocalDate.now(clock)) invalid("A abertura não pode ser futura")
        openedOn = day
        openingUnknown = false
        if (preservationIssue == "unknown_open") preservationIssue = null
    }
    input.openedAt?.let { text ->
        if (!isOpen) invalid("O lote ainda está fechado")
        val at = try {
            Instant.parse(text)
        } catch (_: DateTimeParseException) {
            invalid("Instante de abertura inválido")
        }
        if (at > clock.instant()) invalid("A abertura não pode ser futura")
        openedAt = at.atZone(clock.zone).toOffsetDateTime()
        openedOn = openedAt!!.toLocalDate()
        openingUnknown = false
        if (preservationIssue == "unknown_open") preservationIssue = null
    }
    if (input.verifyConditions && preservationIssue == "verify") {
        preservationIssue = null
    }
    if (isOpen && openedAt == null && afterOpenHours != null && preservationIssue == null) {
        preservationIssue = "unknown_open"
    }
    project(clock.zone)
}
