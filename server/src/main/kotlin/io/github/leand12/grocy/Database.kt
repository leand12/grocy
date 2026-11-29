package io.github.leand12.grocy

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import javax.sql.DataSource

object Database {
    fun connect(config: DatabaseConfig): HikariDataSource = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = config.jdbcUrl
            config.user?.let { username = it }
            config.password?.let { password = it }
            maximumPoolSize = 5
        },
    )

    /** Aplica as migrações em classpath:db/migration. */
    fun migrate(dataSource: DataSource) {
        Flyway.configure().dataSource(dataSource).load().migrate()
    }

    fun dsl(dataSource: DataSource): DSLContext = DSL.using(dataSource, SQLDialect.POSTGRES)
}

/** O JDBC bloqueia: as consultas correm no dispatcher de I/O, fora das threads do Ktor. */
suspend fun <T> DSLContext.io(block: (DSLContext) -> T): T = withContext(Dispatchers.IO) { block(this@io) }

/**
 * Entra já na fila de escrita (o bloqueio de sync_state, ver sync_txn_version), antes de bloquear
 * outras linhas. Todas as transações que bloqueiam itens da lista de compras o fazem; assim, duas
 * delas nunca ficam à espera uma da outra por ordens diferentes, o que daria um deadlock.
 */
fun DSLContext.joinWriteQueue() {
    fetchValue(DSL.function("sync_txn_version", SQLDataType.BIGINT))
}
