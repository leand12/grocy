package io.github.leand12.grocy.auth

import io.github.leand12.grocy.db.tables.records.AppUserRecord
import io.github.leand12.grocy.db.tables.records.AuthTokenRecord
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class UserDto(
    val id: String,
    val username: String,
    val displayName: String,
    val locale: String,
    val disabled: Boolean,
)

@Serializable
data class DeviceLoginRequest(val username: String, val password: String, val deviceName: String)

@Serializable
data class WebLoginRequest(val username: String, val password: String)

/** O token só aparece nesta resposta; o servidor guarda apenas o hash. */
@Serializable
data class DeviceLoginResponse(val token: String, val tokenId: String, val user: UserDto)

@Serializable
data class MeResponse(val user: UserDto, val tokenId: String, val kind: String)

@Serializable
data class TokenDto(
    val id: String,
    val kind: String,
    val name: String,
    val createdAt: String,
    val lastUsedAt: String?,
    val expiresAt: String?,
    val current: Boolean,
)

@Serializable
data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)

@Serializable
data class NewUserRequest(val username: String, val displayName: String, val password: String)

@Serializable
data class DisabledRequest(val disabled: Boolean)

@Serializable
data class SetupStatus(val required: Boolean)

@Serializable
data class SetupRequest(val code: String, val username: String, val displayName: String, val password: String)

// O jOOQ marca como anuláveis as colunas NOT NULL com valor por omissão; lidas da base vêm sempre preenchidas.
fun AppUserRecord.toDto() = UserDto(
    id = id!!.toString(),
    username = username,
    displayName = displayName,
    locale = locale!!,
    disabled = disabledAt != null,
)

fun AuthTokenRecord.toDto(currentTokenId: UUID) = TokenDto(
    id = id!!.toString(),
    kind = kind.literal,
    name = name,
    createdAt = createdAt!!.toString(),
    lastUsedAt = lastUsedAt?.toString(),
    expiresAt = expiresAt?.toString(),
    current = id == currentTokenId,
)
