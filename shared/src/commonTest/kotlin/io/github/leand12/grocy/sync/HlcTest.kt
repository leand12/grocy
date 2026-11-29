package io.github.leand12.grocy.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class HlcTest {

    @Test
    fun `o texto ordena-se como o carimbo`() {
        val stamps = listOf(
            Hlc(999, 0, "b"),
            Hlc(1000, 0, "a"),
            Hlc(1000, 0, "b"),
            Hlc(1000, 2, "a"),
            Hlc(1764417600000, 0, "a"),
        )
        assertEquals(stamps, stamps.shuffled().sorted())
        assertEquals(stamps.map { it.toString() }, stamps.map { it.toString() }.shuffled().sorted())
        assertEquals("001764417600000:00000:a", Hlc(1764417600000, 0, "a").toString())
        assertEquals(Hlc(1764417600000, 3, "tok"), Hlc.parse("001764417600000:00003:tok"))
    }

    @Test
    fun `recusa texto que não é um carimbo`() {
        for (text in listOf("", "1764417600000:0:a", "001764417600000:00000:", "001764417600000:00000:a:b")) {
            assertFailsWith<IllegalArgumentException>(text) { Hlc.parse(text) }
        }
    }

    @Test
    fun `um relógio atrasado continua a ganhar ao que já viu`() {
        var now = 1000L
        val clock = HlcClock("telemovel") { now }
        assertEquals(Hlc(1000, 0, "telemovel"), clock.tick())
        assertEquals(Hlc(1000, 1, "telemovel"), clock.tick())

        // Outro dispositivo, com o relógio adiantado, mexeu no mesmo item
        val remote = Hlc(5000, 7, "web")
        clock.observe(remote)
        val next = clock.tick()
        assertEquals(Hlc(5000, 8, "telemovel"), next)
        assertTrue(next > remote)

        // Quando a hora real passa a vista, o contador recomeça
        now = 6000
        assertEquals(Hlc(6000, 0, "telemovel"), clock.tick())
        clock.observe(Hlc(10, 0, "antigo"))
        assertEquals(Hlc(6000, 1, "telemovel"), clock.tick())
    }
}
