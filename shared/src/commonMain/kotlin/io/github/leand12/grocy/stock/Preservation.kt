package io.github.leand12.grocy.stock

import io.github.leand12.grocy.catalog.Profiles
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** Informação do lote captada à entrada e nos movimentos. As datas são civis na casa, os instantes são UTC. */
@Serializable
data class LotPreservation(
    val profileKey: String? = null,
    val labelDate: String? = null,
    val labelKind: String? = null,
    val labelPrecision: String? = null,
    val labelActive: Boolean = true,
    val legacyOn: String? = null,
    val dateSkipped: Boolean = false,
    val reviewOn: String? = null,
    val dueReason: String? = null,
    val openedAt: String? = null,
    val openingUnknown: Boolean = false,
    val frozenAt: String? = null,
    val thawStartedAt: String? = null,
    val thawedAt: String? = null,
    val instructionUntil: String? = null,
    val issue: String? = null,
    val requiredStorage: String? = null,
    val afterOpenHours: Int? = null,
    val afterThawHours: Int? = null,
    /** O lembrete da casa depois de aberto, em dias, copiado à entrada; um prazo do rótulo depois de aberto substitui-o. */
    val openReviewDays: Int? = null,
    val openingQty: String? = null,
    /** Regime e localização preferida após abrir, guardados à entrada do lote. */
    val openStorage: String? = null,
    val openLocationId: String? = null,
    /** Após este aviso de abertura, a escolha do lote passa a ser manual. */
    val priorityOpenReviewOn: String? = null,
)

data class AttentionDate(val on: String, val reason: String)

/** Primeira data aplicável, com prioridade ao limite em caso de empate. Dias ISO no fuso da casa. */
fun nextAttention(
    label: AttentionDate?,
    instruction: AttentionDate?,
    legacy: String?,
    review: AttentionDate?,
): AttentionDate? = listOfNotNull(
    label?.takeIf { it.reason == "use_by" },
    instruction,
    label?.takeUnless { it.reason == "use_by" },
    legacy?.let { AttentionDate(it, "legacy") },
    review,
).minByOrNull { it.on }

/** Uma data-limite é inclusiva. Uma instrução de 24 h termina à hora de abertura do dia seguinte. */
fun LotDto.isPastLimit(today: String, now: Instant): Boolean {
    val p = preservation ?: return false
    return p.issue == "expired" ||
        (p.labelActive && p.labelKind == "use_by" && p.labelDate != null && p.labelDate < today) ||
        (p.instructionUntil != null && now >= Instant.parse(p.instructionUntil))
}

/**
 * A existência física nunca se perde. Só os limites aplicáveis e os casos por verificar
 * impedem a seleção automática. Uma data de preferência ou frescura ultrapassada é um aviso.
 */
fun LotDto.canUseAutomatically(today: String, now: Instant): Boolean {
    val p = preservation ?: return dueDate == null || dueDate >= today
    if (p.issue != null || isPastLimit(today, now)) return false
    if (p.labelActive && p.labelDate != null && p.labelKind != "best_before" && p.labelDate < today) return false
    if (p.labelActive && p.legacyOn != null && p.legacyOn < today) return false
    if (p.priorityOpenReviewOn != null && p.priorityOpenReviewOn < today) return false
    if (p.profileKey == Profiles.COUNTER && p.frozenAt == null && p.reviewOn != null && p.reviewOn < today) return false
    return true
}
