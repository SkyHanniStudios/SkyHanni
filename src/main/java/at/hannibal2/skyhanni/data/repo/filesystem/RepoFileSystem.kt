package at.hannibal2.skyhanni.data.repo.filesystem

import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.data.repo.ChatProgressUpdates
import at.hannibal2.skyhanni.data.repo.RepoLogger
import at.hannibal2.skyhanni.utils.OSUtils.deleteRecursivelySafe
import at.hannibal2.skyhanni.utils.StringUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.coroutines.CoroutineUtils
import com.google.gson.JsonElement
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.ConcurrentHashMap

private const val MAX_EMPTY_TGZ_ENTRIES = 10

/**
 * In-memory repo file store. [loadFromTgz] and [loadFromDirectory] clear and refill it, [dispose] empties it after a reload.
 * [loadFromTgz] aborts at [MAX_EMPTY_TGZ_ENTRIES] empty entries. [readJsonFromSource] reads one file without the store.
 * [extractTgzTo] is the one exception that writes to disk, only for the `loadRepoFromDisk` dev option.
 */
class RepoFileSystem(private val logger: RepoLogger) {
    private val storage = ConcurrentHashMap<String, ByteArray>()

    fun exists(path: String) = storage.containsKey(path)

    fun dispose() = storage.clear()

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

    fun readJson(path: String): JsonElement = parseJson(path, storage[path] ?: throw FileNotFoundException(path))

    internal fun File.readJsonFromSource(path: String): JsonElement? {
        val bytes = if (isFile) readTgzEntry(path) else resolve(path).takeIf { it.isFile }?.readBytes()
        return bytes?.let { parseJson(path, it) }
    }

    private fun parseJson(path: String, bytes: ByteArray): JsonElement {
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
        CoroutineUtils.checkIOContext()
        progress.update("loadFromTgz: clearing repo")
        storage.clear()

        useTgz { tgzInput ->
            progress.update("tar.gz entries stream")
            val emptySkipped = tgzInput.writeToStorage()
            if (emptySkipped >= MAX_EMPTY_TGZ_ENTRIES) throw IllegalStateException(
                "Aborted: $emptySkipped empty tar.gz entries in '$name'. tar.gz is likely corrupt"
            )
            progress.update("done writing ${storage.size} tar.gz entries ($emptySkipped empty entries skipped)")
        }
        true
    }.getOrElse { e ->
        loadFailed(progress, "Failed to load repo from tar.gz '$name': ${e.message}")
    }.also {
        progress.update("loadFromTgz end")
    }

    /**
     * Dev only (`loadRepoFromDisk`): unpacks this tar.gz into [directory] for local editing, replacing everything but `.git`.
     * A partly written [directory] is removed again, so that the next load retries.
     */
    internal suspend fun File.extractTgzTo(directory: File, progress: ChatProgressUpdates): Boolean {
        if (!loadFromTgz(progress)) return false
        return CoroutineUtils.runCoroutineCatching {
            progress.update("extracting ${storage.size} files to '${directory.name}'")
            // Resolve every entry first, so one invalid path fails before anything is written
            val targets = storage.map { [path, bytes] -> resolveRepoPath(directory, path) to bytes }
            directory.deleteRepoFiles()
            for ([target, bytes] in targets) {
                Files.createDirectories(target.parent)
                Files.write(target, bytes)
            }
            true
        }.getOrElse { e ->
            directory.deleteRepoFiles()
            directory.delete()
            loadFailed(progress, "Failed to extract '$name' to '${directory.name}': ${e.message}")
        }
    }

    private fun File.deleteRepoFiles() = listFiles { file -> file.name != ".git" }?.forEach { it.deleteRecursivelySafe() }

    internal suspend fun File.loadFromDirectory(progress: ChatProgressUpdates): Boolean = CoroutineUtils.runCoroutineCatching {
        CoroutineUtils.checkIOContext()
        progress.update("loadFromDirectory: clearing repo")
        storage.clear()
        val files = walkTopDown().onEnter { !it.name.startsWith(".") }.filter { it.isFile }.associate { file ->
            file.relativeTo(this).invariantSeparatorsPath to file.readBytes()
        }
        check(files.isNotEmpty()) { "No files found in '$absolutePath'" }
        storage.putAll(files)
        progress.update("done reading ${storage.size} files from '$name'")
        true
    }.getOrElse { e ->
        loadFailed(progress, "Failed to load repo from folder '$name': ${e.message}")
    }

    private fun loadFailed(progress: ChatProgressUpdates, message: String): Boolean {
        storage.clear()
        progress.update(message)
        logger.error(message)
        return false
    }

    private inline fun <T> File.useTgz(block: (TarArchiveInputStream) -> T): T = inputStream().buffered().use { rawInput ->
        GzipCompressorInputStream(rawInput).use { gzipInput ->
            TarArchiveInputStream(gzipInput).use(block)
        }
    }

    private fun File.readTgzEntry(path: String): ByteArray? = useTgz { tgzInput ->
        generateSequence { tgzInput.nextEntry }.firstOrNull { entry ->
            !entry.isDirectory && entry.name.substringAfter('/') == path
        }?.let { tgzInput.readBytes() }
    }

    private fun TarArchiveInputStream.writeToStorage(): Int {
        val fileEntries = generateSequence { nextEntry }.filterNot { it.isDirectory }
        val [empty, filled] = fileEntries.mapNotNull { entry ->
            entry.name.substringAfter('/').takeIfNotEmpty()?.let { it to readBytes() }
        }.partition { [_, data] -> data.isEmpty() }

        empty.forEach { [relativePath, _] -> logger.error("Empty tar.gz entry: $relativePath") }
        storage.putAll(filled)
        return empty.size
    }

    companion object {
        /**
         * Resolves the `/`-separated [relativePath] against [root] and returns the absolute, normalized result.
         * Throws unless that result lies strictly inside [root]. Backslashes and colons are rejected so separators
         * and drive letters behave the same on every OS.
         */
        internal fun resolveRepoPath(root: File, relativePath: String): Path {
            val base = root.toPath().toAbsolutePath().normalize()
            val target = relativePath.takeUnless { '\\' in it || ':' in it }
                ?.let { Paths.get(it) }
                ?.takeIf { it.root == null }
                ?.let { base.resolve(it).normalize() }
                ?.takeIf { it != base && it.startsWith(base) }
            return target ?: throw RuntimeException(
                "SkyHanni detected an invalid tar.gz file. This is a potential security risk, " +
                    "please report this on the SkyHanni discord.",
            )
        }
    }
}
