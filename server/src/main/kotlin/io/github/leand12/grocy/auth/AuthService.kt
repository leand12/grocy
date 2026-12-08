package io.github.leand12.grocy.auth

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.enums.AuthTokenKind
import io.github.leand12.grocy.db.tables.references.APP_USER
import io.github.leand12.grocy.db.tables.references.AUTH_TOKEN
import io.github.leand12.grocy.db.tables.references.USER_PASSWORD
import io.github.leand12.grocy.io
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import java.util.UUID

data class UserPrincipal(val userId: UUID, val tokenId: UUID, val kind: AuthTokenKind)

class IssuedToken(val id: UUID, val userId: UUID, val token: String)

/**
 * Tokens de dispositivo (Android) e sessões web. Os dois vivem em auth_token, guardados só como SHA-256:
 * - `device`: não expira; revoga-se (dispositivo perdido, logout).
 * - `web`: expira [SESSION_DAYS] dias depois do último uso.
 */
class AuthService(private val db: DSLContext, private val passwords: PasswordHasher) {

    // Hash de uma password que ninguém tem, para o login de um utilizador inexistente demorar o mesmo.
    private val dummyHash by lazy { passwords.hash(Tokens.generate()) }

    suspend fun login(username: String, password: String, kind: AuthTokenKind, tokenName: String): IssuedToken {
        val row = db.io {
            it.select(APP_USER.ID, APP_USER.DISABLED_AT, USER_PASSWORD.HASH)
                .from(APP_USER)
                .leftJoin(USER_PASSWORD).on(USER_PASSWORD.USER_ID.eq(APP_USER.ID))
                .where(APP_USER.USERNAME.eq(normalizeUsername(username)))
                .fetchOne()
        }
        val storedHash = row?.value3()
        val passwordOk = withContext(Dispatchers.Default) { passwords.verify(password, storedHash ?: dummyHash) }
        if (row == null || storedHash == null || !passwordOk || row.value2() != null) {
            throw ApiException(HttpStatusCode.Unauthorized, "invalid_credentials", "Nome de utilizador ou password errados")
        }
        val userId = row.value1()!!

        if (passwords.needsRehash(storedHash)) {
            val newHash = withContext(Dispatchers.Default) { passwords.hash(password) }
            db.io {
                it.update(USER_PASSWORD)
                    .set(USER_PASSWORD.HASH, newHash)
                    .set(USER_PASSWORD.CHANGED_AT, DSL.currentOffsetDateTime())
                    .where(USER_PASSWORD.USER_ID.eq(userId))
                    .execute()
            }
        }
        return issue(userId, kind, tokenName)
    }

    /** Devolve quem é o dono do token, ou null se não existir, estiver revogado, expirado ou o utilizador desativado. */
    suspend fun authenticate(token: String): UserPrincipal? {
        if (token.length > MAX_TOKEN_LENGTH) return null
        return db.io { ctx ->
            val row = ctx.select(AUTH_TOKEN.ID, AUTH_TOKEN.USER_ID, AUTH_TOKEN.KIND)
                .from(AUTH_TOKEN)
                .join(APP_USER).on(APP_USER.ID.eq(AUTH_TOKEN.USER_ID))
                .where(
                    AUTH_TOKEN.TOKEN_HASH.eq(Tokens.hash(token)),
                    AUTH_TOKEN.REVOKED_AT.isNull,
                    AUTH_TOKEN.EXPIRES_AT.isNull.or(AUTH_TOKEN.EXPIRES_AT.gt(DSL.currentOffsetDateTime())),
                    APP_USER.DISABLED_AT.isNull,
                )
                .fetchOne() ?: return@io null

            // No máximo uma escrita a cada 5 minutos por token; numa sessão web, também prolonga a validade.
            ctx.update(AUTH_TOKEN)
                .set(AUTH_TOKEN.LAST_USED_AT, DSL.currentOffsetDateTime())
                .set(
                    AUTH_TOKEN.EXPIRES_AT,
                    DSL.`when`(AUTH_TOKEN.KIND.eq(AuthTokenKind.web), sessionExpiry).otherwise(AUTH_TOKEN.EXPIRES_AT),
                )
                .where(
                    AUTH_TOKEN.ID.eq(row.value1()),
                    AUTH_TOKEN.LAST_USED_AT.isNull.or(AUTH_TOKEN.LAST_USED_AT.lt(fiveMinutesAgo)),
                )
                .execute()
            UserPrincipal(userId = row.value2()!!, tokenId = row.value1()!!, kind = row.value3()!!)
        }
    }

    suspend fun logout(principal: UserPrincipal) = revoke(principal.userId, principal.tokenId)

    suspend fun tokens(principal: UserPrincipal): List<TokenDto> = db.io {
        it.selectFrom(AUTH_TOKEN)
            .where(
                AUTH_TOKEN.USER_ID.eq(principal.userId),
                AUTH_TOKEN.REVOKED_AT.isNull,
                AUTH_TOKEN.EXPIRES_AT.isNull.or(AUTH_TOKEN.EXPIRES_AT.gt(DSL.currentOffsetDateTime())),
            )
            .orderBy(AUTH_TOKEN.CREATED_AT)
            .fetch { record -> record.toDto(principal.tokenId) }
    }

    /** Só o próprio utilizador revoga os seus tokens; um token de outro dá 404. */
    suspend fun revoke(userId: UUID, tokenId: UUID) {
        val updated = db.io {
            it.update(AUTH_TOKEN)
                .set(AUTH_TOKEN.REVOKED_AT, DSL.currentOffsetDateTime())
                .where(AUTH_TOKEN.ID.eq(tokenId), AUTH_TOKEN.USER_ID.eq(userId), AUTH_TOKEN.REVOKED_AT.isNull)
                .execute()
        }
        if (updated == 0) throw ApiException(HttpStatusCode.NotFound, "token_not_found", "Token não encontrado")
    }

    /** Muda a password e revoga todos os outros tokens do utilizador; o atual continua válido. */
    suspend fun changePassword(principal: UserPrincipal, currentPassword: String, newPassword: String) {
        val storedHash = db.io {
            it.select(USER_PASSWORD.HASH).from(USER_PASSWORD).where(USER_PASSWORD.USER_ID.eq(principal.userId)).fetchOne()?.value1()
        }
        val ok = storedHash != null && withContext(Dispatchers.Default) { passwords.verify(currentPassword, storedHash) }
        if (!ok) throw ApiException(HttpStatusCode.Forbidden, "wrong_password", "A password atual está errada")
        validatePassword(newPassword)
        val newHash = withContext(Dispatchers.Default) { passwords.hash(newPassword) }

        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                tx.update(USER_PASSWORD)
                    .set(USER_PASSWORD.HASH, newHash)
                    .set(USER_PASSWORD.CHANGED_AT, DSL.currentOffsetDateTime())
                    .where(USER_PASSWORD.USER_ID.eq(principal.userId))
                    .execute()
                tx.update(AUTH_TOKEN)
                    .set(AUTH_TOKEN.REVOKED_AT, DSL.currentOffsetDateTime())
                    .where(
                        AUTH_TOKEN.USER_ID.eq(principal.userId),
                        AUTH_TOKEN.ID.ne(principal.tokenId),
                        AUTH_TOKEN.REVOKED_AT.isNull,
                    )
                    .execute()
            }
        }
    }

    private suspend fun issue(userId: UUID, kind: AuthTokenKind, name: String): IssuedToken {
        val token = Tokens.generate()
        val id = db.io {
            it.insertInto(AUTH_TOKEN)
                .set(AUTH_TOKEN.USER_ID, userId)
                .set(AUTH_TOKEN.KIND, kind)
                .set(AUTH_TOKEN.NAME, name.trim().take(if (kind == AuthTokenKind.web) MAX_USER_AGENT_LENGTH else MAX_DEVICE_NAME_LENGTH).ifEmpty { kind.literal })
                .set(AUTH_TOKEN.TOKEN_HASH, Tokens.hash(token))
                .set(AUTH_TOKEN.EXPIRES_AT, if (kind == AuthTokenKind.web) sessionExpiry else DSL.castNull(SQLDataType.TIMESTAMPWITHTIMEZONE))
                .returningResult(AUTH_TOKEN.ID)
                .fetchSingle()
                .value1()!!
        }
        return IssuedToken(id, userId, token)
    }

    companion object {
        const val SESSION_DAYS = 30
        private const val MAX_TOKEN_LENGTH = 100
        private const val MAX_DEVICE_NAME_LENGTH = 100

        /** O User-Agent vai inteiro: o browser vem no fim ("… Safari/537.36 Edg/131.0"), e é dele que as apps tiram o nome. */
        private const val MAX_USER_AGENT_LENGTH = 512

        private val sessionExpiry = DSL.field("now() + interval '$SESSION_DAYS days'", SQLDataType.TIMESTAMPWITHTIMEZONE)
        private val fiveMinutesAgo = DSL.field("now() - interval '5 minutes'", SQLDataType.TIMESTAMPWITHTIMEZONE)
    }
}
