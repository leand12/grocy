package io.github.leand12.grocy

import java.nio.file.Path
import java.time.ZoneId

data class AppConfig(
    val port: Int,
    val database: DatabaseConfig,
    val trustProxyHeaders: Boolean,
    /** O fuso da casa: decide o que é "hoje" nas validades e nas datas de compra e de abertura. */
    val timeZone: ZoneId,
    /** A pasta das imagens; no Kubernetes, um volume. */
    val imagesDir: Path,
) {
    companion object {
        /**
         * Lê a configuração das variáveis de ambiente.
         * No Kubernetes, DATABASE_JDBC_URL vem da chave `jdbc-uri` do secret do CloudNativePG,
         * que já inclui o utilizador e a password.
         */
        fun fromEnv(env: Map<String, String> = System.getenv()) = AppConfig(
            port = env["PORT"]?.toInt() ?: 8080,
            database = DatabaseConfig(
                jdbcUrl = env["DATABASE_JDBC_URL"] ?: error("Falta a variável DATABASE_JDBC_URL"),
                user = env["DATABASE_USER"],
                password = env["DATABASE_PASSWORD"],
            ),
            trustProxyHeaders = env["TRUST_PROXY_HEADERS"]?.toBooleanStrict() ?: false,
            timeZone = env["TIME_ZONE"]?.let(ZoneId::of) ?: DEFAULT_TIME_ZONE,
            imagesDir = Path.of(env["IMAGES_DIR"] ?: "images"),
        )
    }
}

val DEFAULT_TIME_ZONE: ZoneId = ZoneId.of("Europe/Lisbon")

data class DatabaseConfig(
    val jdbcUrl: String,
    val user: String? = null,
    val password: String? = null,
)
