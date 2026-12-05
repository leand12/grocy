package io.github.leand12.grocy

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.assertThrows
import org.postgresql.ds.PGSimpleDataSource
import java.sql.SQLException
import java.sql.Statement
import java.util.UUID
import javax.sql.DataSource

/**
 * Bases de teste no PostgreSQL local que o Gradle arranca (ver LocalPostgres no buildSrc).
 * As migrações correm uma vez num template; cada teste recebe uma cópia, que é rápida.
 */
object TestDatabase {
    private const val TEMPLATE = "grocy_template"
    private val port = System.getProperty("test.postgres.port")
        ?: error("Corre os testes com ./gradlew, que arranca o PostgreSQL local.")

    fun dataSource(database: String) =
        PGSimpleDataSource().apply { setUrl("jdbc:postgresql://127.0.0.1:$port/$database?user=postgres") }

    private val template: String by lazy {
        admin { statement ->
            val leftovers = statement.executeQuery("SELECT datname FROM pg_database WHERE datname LIKE 't\\_%'")
                .use { generateSequence { if (it.next()) it.getString(1) else null }.toList() }
            (leftovers + TEMPLATE).forEach { statement.execute("""DROP DATABASE IF EXISTS "$it" WITH (FORCE)""") }
            statement.execute("CREATE DATABASE $TEMPLATE")
        }
        Database.migrate(dataSource(TEMPLATE))
        TEMPLATE
    }

    /** Uma base nova, já com as migrações aplicadas. */
    fun fresh(): DataSource {
        val template = template
        val name = "t_" + UUID.randomUUID().toString().replace("-", "")
        admin { it.execute("CREATE DATABASE $name TEMPLATE $template") }
        return dataSource(name)
    }

    private fun admin(block: (Statement) -> Unit) =
        dataSource("postgres").connection.use { connection -> connection.createStatement().use(block) }
}

/** Executa SQL em autocommit: cada chamada é uma transação. */
fun DataSource.sql(statement: String) {
    connection.use { connection -> connection.createStatement().use { it.execute(statement) } }
}

/** Executa várias instruções numa única transação explícita. */
fun DataSource.transaction(vararg statements: String) {
    connection.use { connection ->
        connection.autoCommit = false
        connection.createStatement().use { statement -> statements.forEach { statement.execute(it) } }
        connection.commit()
    }
}

fun DataSource.value(query: String): Any? = connection.use { connection ->
    connection.createStatement().use { statement ->
        statement.executeQuery(query).use { result ->
            check(result.next()) { "sem linhas: $query" }
            result.getObject(1)
        }
    }
}

fun DataSource.long(query: String) = value(query) as Long

/** A instrução tem de falhar com este SQLSTATE (23503 FK, 23505 unique, 23514 check, 23P01 exclusion). */
fun DataSource.rejects(sqlState: String, statement: String) {
    val error = assertThrows<SQLException> { sql(statement) }
    assertEquals(sqlState, error.sqlState, error.message)
}
