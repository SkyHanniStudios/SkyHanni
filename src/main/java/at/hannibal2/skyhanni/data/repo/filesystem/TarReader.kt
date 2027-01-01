package at.hannibal2.skyhanni.data.repo.filesystem

import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * Streaming tar reader for ustar, pax and GNU archives that verifies header checksums. [nextEntry] moves to the next
 * entry, [readBytes] returns the data of the current one.
 */
internal class TarReader(private val input: InputStream) : Closeable by input {
    class Entry(val name: String, val isDirectory: Boolean)

    private val block = ByteArray(BLOCK_SIZE)

    private var unread = 0L
        set(value) {
            if (value < 0) malformed("negative entry size $value")
            field = value
        }

    private val padding get() = (-unread).mod(BLOCK_SIZE)

    private val headerChecksum
        get() = block.foldIndexed(0L) { index, sum, byte ->
            sum + if (index in Field.CHECKSUM.start..<Field.CHECKSUM.end) ' '.code else byte.toUByte().toInt()
        }

    private val headerSize
        get() = if (block[Field.SIZE.start] < 0) ByteBuffer.wrap(block, Field.SIZE.end - Long.SIZE_BYTES, Long.SIZE_BYTES).long
        else octal(Field.SIZE)

    private val headerPath
        get() = text(Field.NAME).let { name ->
            text(Field.PREFIX).takeIf { it.isNotEmpty() && text(Field.MAGIC) == POSIX_MAGIC }?.let { "$it/$name" } ?: name
        }

    fun nextEntry(): Entry? = readEntry(path = null, size = null)

    fun readBytes(): ByteArray = input.readNBytes(Math.toIntExact(unread)).also {
        if (it.size < unread) throw EOFException("Truncated tar entry, got ${it.size} of $unread bytes")
        input.skipNBytes(padding.toLong())
        unread = 0
    }

    private tailrec fun readEntry(path: String?, size: Long?): Entry? {
        if (!readHeader()) return null
        return when (Type.of(block[Field.TYPE.start].toInt().toChar())) {
            PAX_HEADER -> {
                val records = readBytes().paxRecords()
                readEntry(records[PAX_PATH] ?: path, records[PAX_SIZE]?.let { it.toLongOrNull() ?: malformed("pax size '$it'") } ?: size)
            }

            GNU_LONG_NAME -> readEntry(readBytes().decodeToString().substringBefore(NUL), size)
            PAX_GLOBAL_HEADER, GNU_LONG_LINK -> readEntry(path, size)
            DIRECTORY -> entry(path, size, isDirectory = true)
            FILE -> entry(path, size, isDirectory = false)
        }
    }

    private fun readHeader(): Boolean = input.run {
        skipNBytes(unread + padding)
        unread = 0
        when (val read = readNBytes(block, 0, BLOCK_SIZE)) {
            BLOCK_SIZE -> block.any { it != ZERO }
            0 -> false
            else -> throw EOFException("Truncated tar header, got $read of $BLOCK_SIZE bytes")
        }
    }.also { hasHeader ->
        when {
            !hasHeader -> input.transferTo(OutputStream.nullOutputStream())
            headerChecksum != octal(Field.CHECKSUM) -> malformed("header checksum mismatch")
            else -> unread = headerSize
        }
    }

    private fun entry(path: String?, size: Long?, isDirectory: Boolean): Entry = (path ?: headerPath).let { name ->
        size?.let { unread = it }
        Entry(name, isDirectory || name.endsWith('/'))
    }

    private fun text(field: Field) = (field.start..<field.end).firstOrNull { block[it] == ZERO }.let {
        block.decodeToString(field.start, it ?: field.end)
    }

    private fun octal(field: Field) = text(field).trim().toLongOrNull(radix = 8) ?: malformed("${field.name.lowercase()} is not octal")

    private fun ByteArray.paxRecords(): Map<String, String> =
        generateSequence(0) { it + paxRecordLength(it) }.takeWhile { it < size }.associate { start ->
            decodeToString(start, start + paxRecordLength(start) - 1).substringAfter(' ').let {
                it.substringBefore('=') to it.substringAfter('=')
            }
        }

    private fun ByteArray.paxRecordLength(start: Int): Int = (start..<size).firstOrNull { this[it].toInt() == ' '.code }?.let { space ->
        decodeToString(start, space).toIntOrNull()?.takeIf { start + it in space + 2..size }
    } ?: malformed("pax record at offset $start")

    private fun malformed(detail: String): Nothing = throw IOException("Malformed tar archive: $detail")

    private enum class Field(val length: Int) {
        NAME(100),
        MODE(8),
        USER_ID(8),
        GROUP_ID(8),
        SIZE(12),
        MODIFIED(12),
        CHECKSUM(8),
        TYPE(1),
        LINK_NAME(100),
        MAGIC(6),
        VERSION(2),
        USER_NAME(32),
        GROUP_NAME(32),
        DEVICE_MAJOR(8),
        DEVICE_MINOR(8),
        PREFIX(155),
        ;

        val start get() = starts[ordinal]
        val end get() = start + length

        companion object {
            private val starts = entries.runningFold(0) { start, field -> start + field.length }
        }
    }

    private enum class Type(val flag: Char) {
        FILE('0'),
        DIRECTORY('5'),
        PAX_HEADER('x'),
        PAX_GLOBAL_HEADER('g'),
        GNU_LONG_NAME('L'),
        GNU_LONG_LINK('K'),
        ;

        companion object {
            private val byFlag = entries.associateBy { it.flag }

            fun of(flag: Char) = byFlag[flag] ?: FILE
        }
    }

    private companion object {
        const val BLOCK_SIZE = 512
        const val ZERO: Byte = 0
        const val NUL = '\u0000'
        const val POSIX_MAGIC = "ustar"
        const val PAX_PATH = "path"
        const val PAX_SIZE = "size"
    }
}
