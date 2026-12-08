package io.github.leand12.grocy.settings

import kotlinx.serialization.Serializable

/** Os dias de aviso por omissão, como no Grocy: um lote que expira nos próximos 5 dias está "a acabar o prazo". */
const val DEFAULT_DUE_SOON_DAYS = 5

/** Os limites dos dias de aviso: com 0, o "a acabar o prazo" ficava sempre vazio. */
val DUE_SOON_DAYS_RANGE = 1..30

/**
 * As definições da casa, iguais para todas as pessoas. Representação completa: lê-se e grava-se o
 * objeto inteiro, e vai também inteiro em cada pull.
 */
@Serializable
data class SettingsDto(val dueSoonDays: Int)
