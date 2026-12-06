package at.hannibal2.skyhanni.data.repo.filesystem

import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.data.repo.ChatProgressUpdates
import at.hannibal2.skyhanni.data.repo.RepoLogger
import at.hannibal2.skyhanni.utils.StringUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.coroutines.CoroutineUtils
import at.hannibal2.skyhanni.utils.coroutines.CoroutineUtils.readBytesAsync
import com.google.gson.JsonElement
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap
import kotlin.text.endsWith
import kotlin.text.isEmpty

private const val MAX_EMPTY_TGZ_ENTRIES = 10

/**
 * In-memory repo file store, filled from a tar.gz by [loadFromTgz], which clears existing entries first and aborts when
 * more than [MAX_EMPTY_TGZ_ENTRIES] entries are empty. The archive read suspends on an asynchronous file channel.
 * [readJson] failures include path diagnostics.
 */
class RepoFileSystem(private val logger: RepoLogger) {
    private val storage = ConcurrentHashMap<String, ByteArray>()

    fun exists(path: String) = storage.containsKey(path)

    private fun pathDiagnostics(path: String) =
        "path='$path', inMemory=${storage.containsKey(path)}, totalEntries=${storage.size}"

    fun listFiles(path: String, extension: String): List<String> = buildList {
        val prefix = if (path.isEmpty() || path.endsWith("/")) path else "$path/"
        val fileType = ".$extension"
        storage.keys.filter {
            it.startsWith(prefix) && it.endsWith(fileType)
        }.map { key ->
            key.substring(prefix.length)
        }.filterNot { it.contains("/") }.let(::addAll)
    }

    fun readJson(path: String): JsonElement {
        val bytes = storage[path] ?: throw FileNotFoundException(path)
        check(bytes.isNotEmpty()) {
            "Repo file '$path' is empty (0 bytes)\n${pathDiagnostics(path)}"
        }
        val content = String(bytes, Charsets.UTF_8)
        return ConfigManager.gson.fromJson(content, JsonElement::class.java) ?: throw IllegalStateException(
            "Repo file '$path' parsed as JSON null. File may contain only the literal 'null' or be malformed " +
                "(${content.length} chars)\n${pathDiagnostics(path)}",
        )
    }

    internal suspend fun File.loadFromTgz(progress: ChatProgressUpdates): Boolean = CoroutineUtils.runCoroutineCatching {
        progress.update("repo memory file system loadFromTgz")
        progress.update("loadFromTgz: clearing repo")
        storage.clear()
        progress.update("loadFromTgz")

        ByteArrayInputStream(readBytesAsync()).use { rawInput ->
            GzipCompressorInputStream(rawInput).use { gzipInput ->
                TarArchiveInputStream(gzipInput).use { tgzInput ->
                    progress.update("tar.gz entries stream")
                    val emptySkipped = tgzInput.writeToStorage()
                    if (emptySkipped >= MAX_EMPTY_TGZ_ENTRIES) throw IllegalStateException(
                        "Aborted: $emptySkipped empty tar.gz entries in '$name'. tar.gz is likely corrupt"
                    )
                    progress.update("done writing ${storage.size} tar.gz entries ($emptySkipped empty entries skipped)")
                }
            }
        }
        true
    }.getOrElse { e ->
        val message = "Failed to load repo from tar.gz '$name': ${e.message}"
        progress.update(message)
        logger.error(message)
        false
    }.also {
        progress.update("loadFromTgz end")
    }

    private fun TarArchiveInputStream.writeToStorage(): Int {
        val fileEntries = generateSequence { nextEntry }.filterNot { it.isDirectory }
        val (empty, filled) = fileEntries.mapNotNull { entry ->
            entry.name.substringAfter('/').takeIfNotEmpty()?.let { it to readBytes() }
        }.partition { (_, data) -> data.isEmpty() }

        empty.forEach { (relativePath, _) -> logger.error("Empty tar.gz entry: $relativePath") }
        storage.putAll(filled)
        return empty.size
    }
}
