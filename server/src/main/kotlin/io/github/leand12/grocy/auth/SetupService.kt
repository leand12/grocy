package io.github.leand12.grocy.auth

import io.github.leand12.grocy.ApiException
import io.ktor.http.HttpStatusCode
import java.security.MessageDigest

/**
 * Criação do primeiro utilizador. Enquanto não houver nenhum, o servidor escreve no log um código
 * gerado no arranque, e só quem tem acesso aos logs o pode usar. Depois do primeiro utilizador,
 * o código deixa de servir: [UserService.createFirst] recusa se já existir algum.
 */
class SetupService(private val users: UserService, val code: String = Tokens.setupCode()) {

    suspend fun required(): Boolean = users.count() == 0

    suspend fun complete(request: SetupRequest): UserDto {
        if (!required()) throw ApiException(HttpStatusCode.Conflict, "setup_done", "A configuração inicial já foi feita")
        if (!MessageDigest.isEqual(normalize(request.code).toByteArray(), normalize(code).toByteArray())) {
            throw ApiException(HttpStatusCode.Forbidden, "invalid_setup_code", "Código de configuração errado")
        }
        return users.createFirst(NewUserRequest(request.username, request.displayName, request.password))
    }

    // Aceita o código com ou sem hífenes, em maiúsculas ou minúsculas.
    private fun normalize(code: String) = code.uppercase().filter { it.isLetterOrDigit() }
}
