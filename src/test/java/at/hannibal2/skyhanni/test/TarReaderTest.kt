package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.data.repo.filesystem.TarReader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TarReaderTest {

    @Test
    fun `reads a directory and a file`() {
        val archive = tarEntry("repo/", type = '5') + tarEntry("repo/a.json", type = '0', "{}") + ByteArray(BLOCK_SIZE * 2)
        val reader = TarReader(archive.inputStream())

        val directory = reader.nextEntry()
        assertEquals("repo/", directory?.name)
        assertEquals(true, directory?.isDirectory)

        val file = reader.nextEntry()
        assertEquals("repo/a.json", file?.name)
        assertEquals(false, file?.isDirectory)
        assertEquals("{}", reader.readBytes().decodeToString())

        assertNull(reader.nextEntry())
    }

    private fun tarEntry(name: String, type: Char, content: String = ""): ByteArray {
        val data = content.toByteArray()
        val header = ByteArray(BLOCK_SIZE).also {
            name.toByteArray().copyInto(it)
            "%011o".format(data.size).toByteArray().copyInto(it, SIZE_OFFSET)
            " ".repeat(CHECKSUM_LENGTH).toByteArray().copyInto(it, CHECKSUM_OFFSET)
            it[TYPE_OFFSET] = type.code.toByte()
            "ustar".toByteArray().copyInto(it, MAGIC_OFFSET)
        }
        "%06o".format(header.sumOf { it.toUByte().toInt() }).toByteArray().copyInto(header, CHECKSUM_OFFSET)
        return header + data + ByteArray((-data.size).mod(BLOCK_SIZE))
    }

    private companion object {
        const val BLOCK_SIZE = 512
        const val SIZE_OFFSET = 124
        const val CHECKSUM_OFFSET = 148
        const val CHECKSUM_LENGTH = 8
        const val TYPE_OFFSET = 156
        const val MAGIC_OFFSET = 257
    }
}
