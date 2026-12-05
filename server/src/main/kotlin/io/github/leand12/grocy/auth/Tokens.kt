package io.github.leand12.grocy.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object Tokens {
    private val random = SecureRandom()

    /** 256 bits aleatórios em base64url sem padding: 43 caracteres, seguros em URLs e cookies. */
    fun generate(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))

    /** O que fica na base de dados. Sem sal: o token já é aleatório, e assim pode ser procurado pelo hash. */
    fun hash(token: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.US_ASCII))

    /** Código de configuração inicial, para copiar do log: 16 caracteres Crockford base32 (80 bits) em grupos de 4. */
    fun setupCode(): String =
        (1..16).map { CROCKFORD[random.nextInt(CROCKFORD.length)] }.chunked(4).joinToString("-") { it.joinToString("") }

    private const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
}
