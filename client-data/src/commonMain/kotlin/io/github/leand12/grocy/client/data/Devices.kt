package io.github.leand12.grocy.client.data

import io.github.leand12.grocy.auth.TokenDto
import kotlin.time.Instant

/**
 * Os dispositivos e as sessões web de quem entrou (docs/autenticacao.md, Tokens): onde a conta está
 * aberta, e terminar a sessão noutro sítio. Não ficam no telemóvel, por isso precisam de rede.
 */
class Devices(private val account: Account) {

    /** Este primeiro; os outros do usado há menos tempo para o usado há mais. */
    suspend fun list(): List<TokenDto> = account.api().tokens().sortedWith(compareBy<TokenDto> { !it.current }.thenByDescending { it.lastUsed() })

    /** Quem estiver nesse dispositivo volta à entrada; a casa guardada lá não se apaga. */
    suspend fun revoke(id: String) = account.api().revokeToken(id)
}

/** O último uso, ou a entrada se o token ainda não foi usado depois do login. */
fun TokenDto.lastUsed(): Instant = Instant.parse(lastUsedAt ?: createdAt)

/** O browser e o sistema de uma sessão web, tirados do User-Agent que o servidor guardou como nome. */
data class Browser(val name: String?, val system: String?)

/**
 * "Mozilla/5.0 (X11; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0" dá Firefox em Linux. A ordem
 * conta: o Edge e o Opera também dizem Chrome, o Chrome diz Safari e o Android diz Linux.
 */
fun browserOf(userAgent: String): Browser {
    val name = listOf(
        "Edg/" to "Edge", "EdgA/" to "Edge", "OPR/" to "Opera", "SamsungBrowser/" to "Samsung Internet",
        "FxiOS/" to "Firefox", "Firefox/" to "Firefox", "CriOS/" to "Chrome", "Chrome/" to "Chrome", "Safari/" to "Safari",
    ).firstOrNull { (marker, _) -> marker in userAgent }?.second
    val system = listOf(
        "Android" to "Android", "iPhone" to "iOS", "iPad" to "iPadOS", "CrOS" to "ChromeOS",
        "Windows" to "Windows", "Mac OS X" to "macOS", "Linux" to "Linux",
    ).firstOrNull { (marker, _) -> marker in userAgent }?.second
    return Browser(name, system)
}
