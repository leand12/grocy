package io.github.leand12.grocy

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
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
