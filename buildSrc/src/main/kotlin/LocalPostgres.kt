import org.flywaydb.core.Flyway
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.postgresql.ds.PGSimpleDataSource
import java.io.File
import java.io.IOException

/**
 * PostgreSQL local para gerar o código jOOQ, correr os testes e o `run`.
 *
 * Usa o initdb e o pg_ctl do PATH (por exemplo, dentro de `nix develop`). O cluster fica em
 * build/postgres e é mantido entre builds; só arranca quando uma tarefa precisa dele e pára
 * no fim do build.
 */
abstract class LocalPostgres : BuildService<LocalPostgres.Params>, AutoCloseable {
    interface Params : BuildServiceParameters {
        val dataDir: DirectoryProperty
        val port: Property<Int>
    }

    private val dataDir: File get() = parameters.dataDir.get().asFile
    private var checked = false

    // Só pára o PostgreSQL quem o arrancou: com o `:server:run` a correr, um build de testes ao lado usa o
    // mesmo, e não o pode desligar no fim.
    private var startedHere = false

    fun jdbcUrl(database: String) = "jdbc:postgresql://127.0.0.1:${parameters.port.get()}/$database?user=postgres"

    @Synchronized
    fun ensureStarted() {
        if (checked) return
        if (!File(dataDir, "PG_VERSION").exists()) {
            dataDir.deleteRecursively()
            dataDir.mkdirs()
            run("initdb", "-D", dataDir.path, "-U", "postgres", "--auth=trust", "-E", "UTF8", "--locale=C.UTF-8")
        }
        if (!run("pg_ctl", "-D", dataDir.path, "status", allowFailure = true)) {
            run(
                "pg_ctl", "-D", dataDir.path, "-w", "-l", File(dataDir.parentFile, "postgres.log").path,
                "-o", "-c unix_socket_directories='' -c listen_addresses=127.0.0.1 " +
                    "-p ${parameters.port.get()} -c fsync=off",
                "start",
            )
            startedHere = true
        }
        checked = true
    }

    /** Cria a base se ainda não existir; com [recreate], apaga-a primeiro. */
    @Synchronized
    fun createDatabase(name: String, recreate: Boolean = false) {
        ensureStarted()
        dataSource("postgres").connection.use { connection ->
            connection.createStatement().use { statement ->
                if (recreate) statement.execute("""DROP DATABASE IF EXISTS "$name" WITH (FORCE)""")
                val exists = statement.executeQuery("SELECT 1 FROM pg_database WHERE datname = '$name'").use { it.next() }
                if (!exists) statement.execute("""CREATE DATABASE "$name"""")
            }
        }
    }

    fun migrate(database: String, migrations: File) {
        Flyway.configure(javaClass.classLoader)
            .dataSource(dataSource(database))
            .locations("filesystem:${migrations.path}")
            .load()
            .migrate()
    }

    override fun close() {
        if (startedHere) run("pg_ctl", "-D", dataDir.path, "-m", "fast", "-w", "stop", allowFailure = true)
    }

    private fun dataSource(database: String) = PGSimpleDataSource().apply { setUrl(jdbcUrl(database)) }

    private fun run(vararg command: String, allowFailure: Boolean = false): Boolean {
        val process = try {
            ProcessBuilder(*command).redirectErrorStream(true).start()
        } catch (e: IOException) {
            throw IllegalStateException("'${command.first()}' não está no PATH. Corre o build dentro de `nix develop`.", e)
        }
        val output = process.inputStream.bufferedReader().readText()
        val ok = process.waitFor() == 0
        check(ok || allowFailure) { "${command.joinToString(" ")} falhou:\n$output" }
        return ok
    }
}
