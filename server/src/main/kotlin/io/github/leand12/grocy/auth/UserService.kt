package io.github.leand12.grocy.auth

import io.github.leand12.grocy.ApiException
import io.github.leand12.grocy.db.tables.references.APP_USER
import io.github.leand12.grocy.db.tables.references.AUTH_TOKEN
import io.github.leand12.grocy.db.tables.references.USER_PASSWORD
import io.github.leand12.grocy.io
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import org.jooq.exception.DataAccessException
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import java.text.Normalizer
import java.util.UUID

/** Todos os utilizadores têm as mesmas permissões: qualquer um gere os outros. */
class UserService(private val db: DSLContext, private val passwords: PasswordHasher) {

    suspend fun count(): Int = db.io { it.fetchCount(APP_USER) }

    suspend fun get(id: UUID): UserDto = db.io { it.fetchOne(APP_USER, APP_USER.ID.eq(id)) }?.toDto()
        ?: throw ApiException(HttpStatusCode.NotFound, "user_not_found", "Utilizador não encontrado")

    suspend fun list(): List<UserDto> = db.io { it.selectFrom(APP_USER).orderBy(APP_USER.DISPLAY_NAME).fetch { r -> r.toDto() } }

    suspend fun create(request: NewUserRequest): UserDto = create(request, first = false)

    /** Cria o primeiro utilizador; falha se já houver algum, mesmo com pedidos em simultâneo. */
    suspend fun createFirst(request: NewUserRequest): UserDto = create(request, first = true)

    suspend fun setDisabled(actorId: UUID, targetId: UUID, disabled: Boolean): UserDto {
        if (disabled && actorId == targetId) {
            throw ApiException(HttpStatusCode.BadRequest, "cannot_disable_self", "Não te podes desativar a ti próprio")
        }
        db.io { ctx ->
            ctx.transaction { cfg ->
                val tx = DSL.using(cfg)
                val updated = tx.update(APP_USER)
                    .set(APP_USER.DISABLED_AT, if (disabled) DSL.currentOffsetDateTime() else DSL.castNull(SQLDataType.TIMESTAMPWITHTIMEZONE))
                    .where(APP_USER.ID.eq(targetId))
                    .execute()
                if (updated == 0) throw ApiException(HttpStatusCode.NotFound, "user_not_found", "Utilizador não encontrado")
                if (disabled) {
                    tx.update(AUTH_TOKEN)
                        .set(AUTH_TOKEN.REVOKED_AT, DSL.currentOffsetDateTime())
                        .where(AUTH_TOKEN.USER_ID.eq(targetId), AUTH_TOKEN.REVOKED_AT.isNull)
                        .execute()
                }
            }
        }
        return get(targetId)
    }

    private suspend fun create(request: NewUserRequest, first: Boolean): UserDto {
        val username = normalizeUsername(request.username)
        val displayName = request.displayName.trim()
        validateUsername(username)
        if (displayName.isEmpty() || displayName.length > 100) {
            throw ApiException(HttpStatusCode.BadRequest, "invalid_display_name", "O nome tem de ter entre 1 e 100 caracteres")
        }
        validatePassword(request.password)
        val hash = withContext(Dispatchers.Default) { passwords.hash(request.password) }

        val id = try {
            db.io { ctx ->
                ctx.transactionResult { cfg ->
                    val tx = DSL.using(cfg)
                    if (first) {
                        tx.execute("LOCK TABLE app_user IN SHARE ROW EXCLUSIVE MODE")
                        if (tx.fetchExists(APP_USER)) {
                            throw ApiException(HttpStatusCode.Conflict, "setup_done", "A configuração inicial já foi feita")
                        }
                    }
                    val id = tx.insertInto(APP_USER)
                        .set(APP_USER.USERNAME, username)
                        .set(APP_USER.DISPLAY_NAME, displayName)
                        .returningResult(APP_USER.ID)
                        .fetchSingle()
                        .value1()!!
                    tx.insertInto(USER_PASSWORD).set(USER_PASSWORD.USER_ID, id).set(USER_PASSWORD.HASH, hash).execute()
                    id
                }
            }
        } catch (e: DataAccessException) {
            if (e.sqlState() == "23505") {
                throw ApiException(HttpStatusCode.Conflict, "username_taken", "Esse nome de utilizador já existe")
            }
            throw e
        }
        return get(id)
    }
}

fun normalizeUsername(username: String) = username.trim().lowercase()

private val usernamePattern = Regex("^[a-z0-9._-]{2,32}$")

private fun validateUsername(username: String) {
    if (!usernamePattern.matches(username)) {
        throw ApiException(
            HttpStatusCode.BadRequest,
            "invalid_username",
            "O nome de utilizador tem de ter 2 a 32 caracteres: letras, números, '.', '_' ou '-'",
        )
    }
}

/** Como recomenda o NIST: só o comprimento conta (em caracteres, depois de NFKC), sem regras de composição. */
fun validatePassword(password: String) {
    val normalized = Normalizer.normalize(password, Normalizer.Form.NFKC)
    if (normalized.isBlank() || normalized.codePointCount(0, normalized.length) !in 8..256) {
        throw ApiException(HttpStatusCode.BadRequest, "weak_password", "A password tem de ter entre 8 e 256 caracteres")
    }
}
