package io.github.leand12.grocy.stock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class PreservationTest {
    private val day = "2026-03-10"
    private val noon = Instant.parse("2026-03-10T12:00:00Z")
    private val yesterday = "2026-03-09"
    private val lot = LotDto("1", "2", null, "100", yesterday, null, null, null, null, null, null, null, null)

    @Test
    fun dataInclusivaEHorasExatas() {
        val printed = LotPreservation(labelKind = "use_by", labelDate = day)
        assertTrue(lot.copy(preservation = printed).canUseAutomatically(day, noon))
        val opened = lot.copy(preservation = printed.copy(instructionUntil = noon.toString()))
        assertTrue(opened.canUseAutomatically(day, Instant.parse("2026-03-10T11:59:59Z")))
        assertFalse(opened.canUseAutomatically(day, noon))
        assertTrue(opened.isPastLimit(day, noon))
    }

    @Test
    fun lembreteAnteriorNaoOcultaLimite() {
        val label = AttentionDate(day, "use_by")
        val review = AttentionDate(yesterday, "review")
        assertEquals(review, nextAttention(label, null, null, review))
        assertEquals(label, nextAttention(label, null, null, review.copy(on = day)))
        val printed = LotPreservation(labelKind = label.reason, labelDate = label.on, reviewOn = yesterday)
        assertTrue(lot.copy(preservation = printed).isPastLimit("2026-03-11", noon))
        assertFalse(lot.copy(preservation = printed.copy(labelActive = false)).isPastLimit("2026-03-11", noon))
    }

    @Test
    fun qualidadeAvisaEIncertezaPedeRevisao() {
        val printed = LotPreservation(labelKind = "best_before", labelDate = yesterday)
        assertTrue(lot.copy(preservation = printed).canUseAutomatically(day, noon))
        for (p in listOf(null, printed.copy(labelKind = "unknown"), printed.copy(issue = "storage"), LotPreservation(legacyOn = yesterday))) {
            val check = lot.copy(preservation = p)
            assertFalse(check.canUseAutomatically(day, noon))
            assertFalse(check.isPastLimit(day, noon))
        }
    }
}
