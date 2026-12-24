package io.github.leand12.grocy.catalog

/**
 * Um perfil sugere condições de conservação. A casa escolhe a localização concreta,
 * o alimento pode ter lembretes próprios e a embalagem dá instruções específicas.
 * [afterOpenStorage] a NULL conserva o sítio. Com [cutOnly] só a parte cortada muda.
 */
data class PreservationProfile(
    val key: String,
    val defaultStorage: String?,
    val afterOpenStorage: String?,
    val askForLabel: Boolean,
    val cutOnly: Boolean = false,
)

/** Chaves persistidas pela V9, com as designações nos recursos traduzíveis do cliente. */
object Profiles {
    const val PANTRY = "pantry"
    const val QUIET = "quiet"
    const val WHOLE = "whole"
    const val PRODUCE = "produce"
    const val CHILLED = "chilled"
    const val AFTER_OPEN = "after_open"
    const val COUNTER = "counter"
    const val FROZEN = "frozen"
    const val PREPARED = "prepared"
    const val MANUAL = "manual"

    val all = listOf(
        PreservationProfile(PANTRY, Storage.AMBIENT, null, askForLabel = true),
        PreservationProfile(QUIET, Storage.AMBIENT, null, askForLabel = false),
        PreservationProfile(WHOLE, Storage.AMBIENT, Storage.FRIDGE, askForLabel = false, cutOnly = true),
        PreservationProfile(PRODUCE, Storage.FRIDGE, null, askForLabel = false),
        PreservationProfile(CHILLED, Storage.FRIDGE, null, askForLabel = true),
        PreservationProfile(AFTER_OPEN, Storage.AMBIENT, Storage.FRIDGE, askForLabel = true),
        PreservationProfile(COUNTER, Storage.FRIDGE, null, askForLabel = true),
        PreservationProfile(FROZEN, Storage.FREEZER, null, askForLabel = true),
        PreservationProfile(PREPARED, Storage.FRIDGE, null, askForLabel = false),
        PreservationProfile(MANUAL, null, null, askForLabel = false),
    )

    fun get(key: String?): PreservationProfile? = all.firstOrNull { it.key == key }
}
