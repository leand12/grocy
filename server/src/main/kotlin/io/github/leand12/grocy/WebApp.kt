package io.github.leand12.grocy

import io.ktor.http.CacheControl
import io.ktor.server.http.content.staticFiles
import io.ktor.server.routing.Route
import java.nio.file.Path

// O webpack põe um hash no nome dos ficheiros .wasm; o client.js e o index.html mantêm o nome.
private val hashedFile = Regex("""^[0-9a-f]{16,}\.wasm$""")

/**
 * A app web, servida pelo próprio servidor: assim fica na mesma origem que a API, que é o que o
 * cookie `SameSite=Strict` exige (docs/clientes.md). Um caminho que não é um ficheiro recebe o
 * index.html, para a navegação da app funcionar ao recarregar a página.
 */
fun Route.webApp(dir: Path) {
    staticFiles("/", dir.toFile()) {
        default("index.html")
        cacheControl { url ->
            // Os ficheiros com hash nunca mudam; os outros têm de ser confirmados a cada visita, senão
            // o browser fica com uma versão antiga da app depois de um deploy.
            if (hashedFile.matches(url.path.substringAfterLast('/'))) {
                listOf(CacheControl.MaxAge(maxAgeSeconds = 31_536_000, visibility = CacheControl.Visibility.Public))
            } else {
                listOf(CacheControl.NoCache(null))
            }
        }
    }
}
