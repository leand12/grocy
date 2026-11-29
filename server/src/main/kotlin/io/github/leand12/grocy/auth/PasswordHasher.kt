package io.github.leand12.grocy.auth

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64

/**
 * Argon2id no formato PHC (`$argon2id$v=19$m=…,t=…,p=…$sal$hash`), o mesmo da libargon2.
 *
 * Os parâmetros por omissão são o mínimo recomendado pela OWASP: 19 MiB, 2 iterações, 1 via.
 * Ficam guardados em cada hash, por isso podem subir mais tarde: [needsRehash] diz quando
 * refazer o hash no login seguinte.
 */
class PasswordHasher(
    private val memoryKiB: Int = 19_456,
    private val iterations: Int = 2,
    private val parallelism: Int = 1,
) {
    private val random = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val hash = derive(password, Phc(memoryKiB, iterations, parallelism, salt, ByteArray(HASH_BYTES)))
        return Phc(memoryKiB, iterations, parallelism, salt, hash).encode()
    }

    fun verify(password: String, encoded: String): Boolean {
        val phc = Phc.parse(encoded) ?: return false
        return MessageDigest.isEqual(derive(password, phc), phc.hash)
    }

    fun needsRehash(encoded: String): Boolean {
        val phc = Phc.parse(encoded) ?: return true
        return phc.memoryKiB != memoryKiB || phc.iterations != iterations || phc.parallelism != parallelism
    }

    // NFKC: "café" escrito com "é" ou com "e" + acento combinante dá a mesma password.
    private fun derive(password: String, phc: Phc): ByteArray {
        val parameters = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withMemoryAsKB(phc.memoryKiB)
            .withIterations(phc.iterations)
            .withParallelism(phc.parallelism)
            .withSalt(phc.salt)
            .build()
        val bytes = Normalizer.normalize(password, Normalizer.Form.NFKC).toByteArray(Charsets.UTF_8)
        return ByteArray(phc.hash.size).also { Argon2BytesGenerator().apply { init(parameters) }.generateBytes(bytes, it) }
    }

    private class Phc(
        val memoryKiB: Int,
        val iterations: Int,
        val parallelism: Int,
        val salt: ByteArray,
        val hash: ByteArray,
    ) {
        fun encode() = "\$argon2id\$v=19\$m=$memoryKiB,t=$iterations,p=$parallelism\$${b64(salt)}\$${b64(hash)}"

        companion object {
            private val pattern =
                Regex("""^\${'$'}argon2id\${'$'}v=19\${'$'}m=(\d+),t=(\d+),p=(\d+)\${'$'}([A-Za-z0-9+/]+)\${'$'}([A-Za-z0-9+/]+)$""")

            fun parse(encoded: String): Phc? {
                val (m, t, p, salt, hash) = pattern.matchEntire(encoded)?.destructured ?: return null
                return runCatching {
                    Phc(m.toInt(), t.toInt(), p.toInt(), Base64.getDecoder().decode(salt), Base64.getDecoder().decode(hash))
                }.getOrNull()
            }
        }
    }

    private companion object {
        const val SALT_BYTES = 16
        const val HASH_BYTES = 32

        // A libargon2 usa base64 normal sem "=" no fim.
        fun b64(bytes: ByteArray): String = Base64.getEncoder().withoutPadding().encodeToString(bytes)
    }
}
