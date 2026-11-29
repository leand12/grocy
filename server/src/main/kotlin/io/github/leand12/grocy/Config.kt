package io.github.leand12.grocy

data class AppConfig(
    val port: Int,
    val database: DatabaseConfig,
    val trustProxyHeaders: Boolean,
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
        )
    }
}

data class DatabaseConfig(
    val jdbcUrl: String,
    val user: String? = null,
    val password: String? = null,
)
