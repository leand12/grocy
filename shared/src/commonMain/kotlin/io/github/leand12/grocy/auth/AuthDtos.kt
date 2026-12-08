package io.github.leand12.grocy.auth

import kotlinx.serialization.Serializable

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
