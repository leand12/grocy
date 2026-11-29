package io.github.leand12.grocy.images

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Onde ficam os ficheiros das imagens; a base de dados só tem os metadados (tabela image). Hoje é uma
 * pasta no volume; atrás desta interface, pode passar mais tarde para S3. As operações bloqueiam.
 */
interface ImageStore {
    fun write(id: UUID, bytes: ByteArray)

    /** O ficheiro, ou null se não existir. */
    fun read(id: UUID): ByteArray?

    fun delete(id: UUID)

    /** Os ids de todos os ficheiros, para a limpeza encontrar os que já não têm linha na base. */
    fun ids(): List<UUID>
}

/** Um ficheiro por imagem, com o id como nome, em [dir]. */
class FileImageStore(private val dir: Path) : ImageStore {

    init {
        Files.createDirectories(dir)
    }

    /** Escreve num ficheiro temporário e muda-lhe o nome: quem lê nunca vê um ficheiro a meio. */
    override fun write(id: UUID, bytes: ByteArray) {
        val temporary = Files.createTempFile(dir, ".upload-", ".tmp")
        try {
            Files.write(temporary, bytes)
            Files.move(temporary, path(id), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    override fun read(id: UUID): ByteArray? = path(id).takeIf { Files.exists(it) }?.let(Files::readAllBytes)

    override fun delete(id: UUID) {
        Files.deleteIfExists(path(id))
    }

    override fun ids(): List<UUID> = Files.list(dir).use { files ->
        files.toList().mapNotNull { runCatching { UUID.fromString(it.fileName.toString()) }.getOrNull() }
    }

    private fun path(id: UUID): Path = dir.resolve(id.toString())
}
