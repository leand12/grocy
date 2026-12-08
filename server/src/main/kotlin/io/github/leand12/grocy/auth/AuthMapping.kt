package io.github.leand12.grocy.auth

import io.github.leand12.grocy.db.tables.records.AppUserRecord
import io.github.leand12.grocy.db.tables.records.AuthTokenRecord
import java.util.UUID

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
