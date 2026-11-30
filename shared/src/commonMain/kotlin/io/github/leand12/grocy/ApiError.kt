package io.github.leand12.grocy

import kotlinx.serialization.Serializable

/** O corpo de todos os erros da API. O cliente traduz pelo `code`; a `message` é para quem está a depurar. */
@Serializable
data class ApiError(val code: String, val message: String)
