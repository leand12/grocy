package io.github.leand12.grocy.client.data

import kotlin.test.Test
import kotlin.test.assertEquals

class DevicesTest {

    @Test
    fun `o browser e o sistema vêm do User-Agent`() {
        assertEquals(Browser("Firefox", "Linux"), browserOf("Mozilla/5.0 (X11; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0"))
        assertEquals(
            Browser("Chrome", "Android"),
            browserOf("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"),
        )
        assertEquals(
            Browser("Safari", "iOS"),
            browserOf("Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"),
        )
        assertEquals(
            Browser("Safari", "macOS"),
            browserOf("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15"),
        )
    }

    @Test
    fun `o Edge e o Opera também dizem Chrome, e contam primeiro`() {
        val chrome = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        assertEquals(Browser("Chrome", "Windows"), browserOf(chrome))
        assertEquals(Browser("Edge", "Windows"), browserOf("$chrome Edg/131.0.0.0"))
        assertEquals(Browser("Opera", "Windows"), browserOf("$chrome OPR/115.0.0.0"))
    }

    @Test
    fun `um User-Agent desconhecido não dá nem browser nem sistema`() {
        assertEquals(Browser(null, null), browserOf("ktor-client"))
        assertEquals(Browser(null, null), browserOf("Navegador"))
    }
}
