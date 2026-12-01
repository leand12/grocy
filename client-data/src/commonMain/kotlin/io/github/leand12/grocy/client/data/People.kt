package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.auth.ChangePasswordRequest
import io.github.leand12.grocy.auth.NewUserRequest
import io.github.leand12.grocy.auth.UserDto

/**
 * As pessoas da casa (docs/autenticacao.md): quem tem conta cria a de outra pessoa, com uma password
 * inicial, e pode desativá-la. Não ficam no telemóvel, por isso precisam de rede.
 */
class People(private val account: Account) {

    /** Pelo nome, com as desativadas no fim. */
    suspend fun list(): List<UserDto> = account.api().users().sortedWith(compareBy({ it.disabled }, { it.displayName.lowercase() }))

    /** O servidor passa o nome de utilizador a minúsculas; aqui só se tiram os espaços das pontas. */
    suspend fun create(username: String, displayName: String, password: String): UserDto =
        account.api().createUser(NewUserRequest(username.trim(), displayName.trim(), password))

    /** Desativar termina as sessões da pessoa em todos os dispositivos; reativar não as devolve. */
    suspend fun setDisabled(id: String, disabled: Boolean): UserDto = account.api().setUserDisabled(id, disabled)

    /** As outras sessões de quem a muda terminam; esta continua. */
    suspend fun changePassword(current: String, new: String) = account.api().changePassword(ChangePasswordRequest(current, new))
}
