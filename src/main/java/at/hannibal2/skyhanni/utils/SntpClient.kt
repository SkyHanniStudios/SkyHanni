package at.hannibal2.skyhanni.utils

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Minimal SNTP client (RFC 4330) that queries an NTP server for the offset between its clock and the local one.
 */
object SntpClient {
    private const val NTP_PORT = 123
    private const val PACKET_SIZE = 48
    private const val NTP_VERSION = 3
    private const val MODE_CLIENT = 3
    private const val MODE_SERVER = 4
    private const val MODE_MASK = 0x7
    private const val KISS_OF_DEATH_STRATUM = 0

    /** Seconds between the NTP epoch (1900-01-01) and the unix epoch (1970-01-01). */
    private const val EPOCH_OFFSET_SECONDS = 2_208_988_800L
    private const val MILLIS_PER_SECOND = 1000
    private const val FRACTIONS_PER_SECOND = 1L shl 32

    private const val REFERENCE_IDENTIFIER_INDEX = 12
    private const val KISS_CODE_LENGTH = 4
    private const val TIMESTAMP_SIZE = 8
    private const val ORIGINATE_TIMESTAMP_INDEX = 24
    private const val RECEIVE_TIMESTAMP_INDEX = 32
    private const val TRANSMIT_TIMESTAMP_INDEX = 40

    private val TIMEOUT = 10.seconds

    /**
     * Thrown when the server answers with a kiss-of-death packet, asking the client to stop querying or to back off.
     *
     * @param code the kiss code sent by the server, e.g. `RATE`, `DENY` or `RSTR`
     */
    class KissOfDeathException(val code: String) : IOException("NTP server sent a kiss-of-death ($code)")

    /**
     * Queries [server] and returns how far the local clock is behind the server clock.
     *
     * @throws java.net.UnknownHostException if [server] can not be resolved
     * @throws java.net.SocketTimeoutException if the server does not respond in time
     * @throws KissOfDeathException if the server asks the client to stop or slow down
     * @throws IOException if the response is not a valid NTP server reply
     */
    fun getOffset(server: String): Duration = query(InetAddress.getByName(server))

    private fun query(address: InetAddress): Duration = DatagramSocket().use { socket ->
        socket.soTimeout = TIMEOUT.inWholeMilliseconds.toInt()
        val buffer = ByteArray(PACKET_SIZE).apply { this[0] = ((NTP_VERSION shl 3) or MODE_CLIENT).toByte() }

        val originateTime = getCurrentTimeMillis()
        buffer.writeTimestamp(TRANSMIT_TIMESTAMP_INDEX, originateTime)
        val request = buffer.timestampBytes(TRANSMIT_TIMESTAMP_INDEX)
        socket.send(DatagramPacket(buffer, buffer.size, address, NTP_PORT))

        val response = DatagramPacket(buffer, buffer.size).also(socket::receive)
        val destinationTime = getCurrentTimeMillis()

        buffer.checkReply(response.length, request)
        val receiveTime = buffer.readTimestamp(RECEIVE_TIMESTAMP_INDEX)
        val transmitTime = buffer.readTimestamp(TRANSMIT_TIMESTAMP_INDEX)
        (((receiveTime - originateTime) + (transmitTime - destinationTime)) / 2).milliseconds
    }

    private fun ByteArray.checkReply(length: Int, request: ByteArray) {
        val mode = this[0].toInt() and MODE_MASK
        val stratum = this[1].toUByte().toInt()
        when {
            length < PACKET_SIZE -> "NTP response is too short ($length bytes)"
            mode != MODE_SERVER -> "NTP response has unexpected mode $mode"
            stratum == KISS_OF_DEATH_STRATUM -> throw KissOfDeathException(readKissCode())
            !timestampBytes(ORIGINATE_TIMESTAMP_INDEX).contentEquals(request) -> "NTP response does not match the request"
            else -> null
        }?.let { throw IOException(it) }
    }

    private fun ByteArray.readKissCode(): String =
        String(this, REFERENCE_IDENTIFIER_INDEX, KISS_CODE_LENGTH, Charsets.US_ASCII)
            .filter(Char::isLetterOrDigit)
            .ifEmpty { "unknown" }

    private fun ByteArray.timestampBytes(index: Int) = copyOfRange(index, index + TIMESTAMP_SIZE)

    private fun ByteArray.writeTimestamp(index: Int, millis: Long) {
        writeUInt(index, millis / MILLIS_PER_SECOND + EPOCH_OFFSET_SECONDS)
        writeUInt(index + Int.SIZE_BYTES, (millis % MILLIS_PER_SECOND) * FRACTIONS_PER_SECOND / MILLIS_PER_SECOND)
    }

    private fun ByteArray.readTimestamp(index: Int): Long =
        (readUInt(index) - EPOCH_OFFSET_SECONDS) * MILLIS_PER_SECOND +
            readUInt(index + Int.SIZE_BYTES) * MILLIS_PER_SECOND / FRACTIONS_PER_SECOND

    private fun ByteArray.writeUInt(index: Int, value: Long) = repeat(Int.SIZE_BYTES) {
        this[index + it] = (value shr (Byte.SIZE_BITS * (Int.SIZE_BYTES - 1 - it))).toByte()
    }

    private fun ByteArray.readUInt(index: Int): Long =
        (index..<index + Int.SIZE_BYTES).fold(0L) { value, i -> (value shl Byte.SIZE_BITS) or this[i].toUByte().toLong() }

    private fun getCurrentTimeMillis(): Long = SimpleTimeMark.now().toMillis()
}
