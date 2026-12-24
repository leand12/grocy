package io.github.leand12.grocy.catalog

/**
 * Lembretes de revisão dos básicos, em dias desde o evento indicado (docs/conservacao.md).
 * A chave é persistente e independente do nome traduzido ou escolhido pela casa.
 */
enum class BasicFood(
    val key: String,
    val profileKey: String,
    private val ambient: Int? = null,
    private val fridge: Int? = null,
    private val freezer: Int? = null,
    private val open: Int? = null,
    val optional: Boolean = false,
) {
    LEMON("lemon", Profiles.PRODUCE, fridge = 14),
    APPLE("apple", Profiles.PRODUCE, fridge = 30),
    BANANA("banana", Profiles.WHOLE, ambient = 2),
    ORANGE("orange", Profiles.PRODUCE, fridge = 14),
    TOMATO("tomato", Profiles.WHOLE, ambient = 2),
    POTATO("potato", Profiles.WHOLE, ambient = 14),
    ONION("onion", Profiles.WHOLE, ambient = 14),
    GARLIC("garlic", Profiles.WHOLE, ambient = 30),
    CARROT("carrot", Profiles.PRODUCE, fridge = 14),
    LETTUCE("lettuce", Profiles.PRODUCE, fridge = 7),
    PARSLEY("parsley", Profiles.PRODUCE, fridge = 7),
    CORIANDER("coriander", Profiles.PRODUCE, fridge = 7),
    MUSHROOMS("mushrooms", Profiles.PRODUCE, fridge = 1),
    BREAD("bread", Profiles.PANTRY, ambient = 3, freezer = 90),
    SLICED_BREAD("sliced_bread", Profiles.PANTRY, freezer = 90),
    MINCED_MEAT("minced_meat", Profiles.COUNTER, fridge = 0, freezer = 60),
    SALT_COD("salt_cod", Profiles.MANUAL),
    HAM("ham", Profiles.CHILLED, open = 3),
    EGGS("eggs", Profiles.CHILLED),
    YOGURT("yogurt", Profiles.CHILLED),
    BUTTER("butter", Profiles.CHILLED, fridge = 30, freezer = 180),
    MILK("milk", Profiles.AFTER_OPEN),
    CREAM("cream", Profiles.AFTER_OPEN),
    RICE("rice", Profiles.PANTRY, ambient = 90),
    PASTA("pasta", Profiles.PANTRY, ambient = 365),
    FLOUR("flour", Profiles.PANTRY, ambient = 90),
    CHICKPEAS("chickpeas", Profiles.PANTRY, ambient = 365),
    BEANS("beans", Profiles.PANTRY, ambient = 365),
    OLIVE_OIL("olive_oil", Profiles.PANTRY, ambient = 180, open = 90),
    OIL("oil", Profiles.PANTRY, ambient = 180, open = 90),
    VINEGAR("vinegar", Profiles.PANTRY, open = 365, optional = true),
    SALT("salt", Profiles.QUIET),
    PEPPER("pepper", Profiles.PANTRY, open = 365, optional = true),
    BAY_LEAF("bay_leaf", Profiles.PANTRY, open = 365, optional = true),
    PAPRIKA("paprika", Profiles.PANTRY, open = 365, optional = true),
    SUGAR("sugar", Profiles.QUIET),
    WATER("water", Profiles.PANTRY),
    COFFEE("coffee", Profiles.PANTRY, open = 21, optional = true);

    /** Inclui a sugestão de um aviso opcional, mesmo quando está desligado. */
    fun suggestedDays(event: String): Int? = when (event) {
        Storage.AMBIENT -> ambient
        Storage.FRIDGE -> fridge
        Storage.FREEZER -> freezer
        LotEvent.OPEN -> open
        else -> null
    }

    companion object {
        private val byKey = entries.associateBy { it.key }
        fun find(key: String?): BasicFood? = key?.let { byKey[it] }
    }
}
