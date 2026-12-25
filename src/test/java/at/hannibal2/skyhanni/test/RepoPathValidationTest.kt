package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.data.repo.RepoLogger
import at.hannibal2.skyhanni.data.repo.filesystem.DiskRepoFileSystem
import at.hannibal2.skyhanni.data.repo.filesystem.MemoryRepoFileSystem
import at.hannibal2.skyhanni.data.repo.filesystem.RepoFileSystem
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class RepoPathValidationTest {

    private val invalidPaths = listOf(
        "..\\..\\evil.txt",
        "../evil.txt",
        "constants/../../evil.txt",
        "/evil.txt",
        "//server/share/evil.txt",
        "C:evil.txt",
        "C:\\evil.txt",
        "C:/evil.txt",
        "constants\\Items.json",
        "constants/a:b.json",
        "",
        ".",
        "constants/..",
    )

    private val validPaths = listOf(
        "constants/Items.json",
        "..foo.json",
        "foo..json",
        "constants/Item Name.json",
    )

    @Test
    fun `resolveRepoPath rejects paths that can leave root`(@TempDir tempDir: Path) {
        val root = tempDir.resolve("repo").toFile()
        for (path in invalidPaths) {
            assertRejected(path) { RepoFileSystem.resolveRepoPath(root, path) }
        }
    }

    @Test
    fun `resolveRepoPath accepts nested repo paths`(@TempDir tempDir: Path) {
        val root = tempDir.resolve("repo").toFile()
        val base = root.toPath().toAbsolutePath().normalize()
        for (path in validPaths) {
            assertEquals(base.resolve(path), RepoFileSystem.resolveRepoPath(root, path), path)
        }
    }

    @Test
    fun `memory file system validates paths`(@TempDir tempDir: Path) {
        val root = tempDir.resolve("repo").toFile()
        val fileSystem = MemoryRepoFileSystem(root, mockk(relaxed = true), CoroutineSettings("test"))
        for (path in listOf("..\\evil.txt", "../evil.txt")) {
            assertRejected(path) { fileSystem.validatePath(path) }
        }
    }

    @Test
    fun `disk file system refuses tar gz entries outside root`(@TempDir tempDir: Path) {
        val root = tempDir.resolve("repo").toFile()
        for (entryName in listOf("repo/../evil.txt", "repo/..\\evil.txt", "repo//evil.txt")) {
            val logger = mockk<RepoLogger>(relaxed = true)
            val tgz = writeTgz(tempDir.resolve("test.tar.gz").toFile(), entryName)
            assertFalse(runBlocking { DiskRepoFileSystem(root, logger).loadFromTgz(mockk(relaxed = true), tgz) }, entryName)
            verify { logger.error(match { "invalid tar.gz file" in it }) }
        }
        assertFalse(root.exists())
        assertFalse(tempDir.resolve("evil.txt").toFile().exists())
    }

    @Test
    fun `disk file system extracts valid tar gz entries`(@TempDir tempDir: Path) {
        val root = tempDir.resolve("repo").toFile()
        val fileSystem = DiskRepoFileSystem(root, mockk(relaxed = true))
        val tgz = writeTgz(tempDir.resolve("test.tar.gz").toFile(), "repo/", "repo/constants/", "repo/constants/Items.json")
        assertTrue(runBlocking { fileSystem.loadFromTgz(mockk(relaxed = true), tgz) })
        assertTrue(File(root, "constants/Items.json").isFile)
    }

    private fun assertRejected(path: String, block: () -> Unit) {
        val error = assertThrows<RuntimeException>(path, block)
        assertTrue("invalid tar.gz file" in error.message.orEmpty(), path)
    }

    // Names ending in a slash become directory entries, like in a GitHub tarball
    private fun writeTgz(file: File, vararg entryNames: String): File {
        val data = "{}".toByteArray()
        file.outputStream().use { raw ->
            GzipCompressorOutputStream(raw).use { gzip ->
                TarArchiveOutputStream(gzip).use { tar ->
                    for (name in entryNames) {
                        val isDirectory = name.endsWith("/")
                        tar.putArchiveEntry(TarArchiveEntry(name).apply { if (!isDirectory) size = data.size.toLong() })
                        if (!isDirectory) tar.write(data)
                        tar.closeArchiveEntry()
                    }
                }
            }
        }
        return file
    }
}

