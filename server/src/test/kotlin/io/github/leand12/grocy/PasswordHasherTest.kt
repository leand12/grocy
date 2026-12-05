package io.github.leand12.grocy

import io.github.leand12.grocy.auth.PasswordHasher
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PasswordHasherTest {
    private val hasher = PasswordHasher()

    @Test
    fun `lê hashes criados pela libargon2`() {
        // echo -n "cavalo correto bateria agrafo" | argon2 "sal-de-teste-16b" -id -t 2 -k 19456 -p 1 -l 32 -e
        val reference = "\$argon2id\$v=19\$m=19456,t=2,p=1\$c2FsLWRlLXRlc3RlLTE2Yg\$3Gw4rKF4BvlIO+DpvOawnzy6ju6/SWXXTZ6w9AjOPzQ"
        assertTrue(hasher.verify(PASSWORD, reference))
        assertFalse(hasher.verify("$PASSWORD!", reference))
        assertFalse(hasher.needsRehash(reference))
    }

    @Test
    fun `cada hash tem o seu sal e os parâmetros atuais`() {
        val first = hasher.hash(PASSWORD)
        val second = hasher.hash(PASSWORD)
        assertNotEquals(first, second)
        assertTrue(first.startsWith("\$argon2id\$v=19\$m=19456,t=2,p=1\$"), first)
        assertTrue(hasher.verify(PASSWORD, first) && hasher.verify(PASSWORD, second))
    }

    @Test
    fun `a mesma password escrita com acentos combinantes é igual`() {
        val composed = "café com leite"   // "é" num só carácter
        val decomposed = "café com leite" // "e" + acento agudo combinante
        assertTrue(hasher.verify(decomposed, hasher.hash(composed)))
    }

    @Test
    fun `hashes inválidos ou com outros parâmetros`() {
        assertTrue(PasswordHasher(memoryKiB = 65_536).needsRehash(hasher.hash(PASSWORD)))
        assertTrue(hasher.needsRehash("não é um hash"))
        assertFalse(hasher.verify(PASSWORD, "não é um hash"))
    }
}
