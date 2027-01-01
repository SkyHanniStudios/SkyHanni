package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.utils.TimeUtils.formatCurrentTime
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.text.SimpleDateFormat
import java.util.logging.FileHandler
import java.util.logging.Formatter
import java.util.logging.Level
import java.util.logging.LogRecord
import kotlin.io.path.createParentDirectories
import kotlin.io.path.pathString
import kotlin.time.Duration.Companion.days
import java.util.logging.Logger as FileLogger

open class SkyHanniLogger(private val filePath: String) {

    private val logFilePath: Path by lazy {
        SkyHanniMod.logsDir
            .toPath()
            .resolve(startTimeFormatted)
            .resolve("$filePath.log")
    }

    private val format = SimpleDateFormat("HH:mm:ss")

    companion object {
        val logger: Logger = LoggerFactory.getLogger("SkyHanni")

        private var deletedExpired = false

        private val startTimeFormatted by lazy {
            SimpleDateFormat("yyyy_MM_dd/HH_mm_ss").formatCurrentTime()
        }
    }

    private val fileLogger: FileLogger by lazy {
        FileLogger.getLogger("SkyHanni-Logger-" + System.nanoTime()).apply {
            try {
                logFilePath.createParentDirectories()
                FileHandler(logFilePath.pathString).apply {
                    encoding = Charsets.UTF_8.name()
                    formatter = object : Formatter() {
                        override fun format(logRecord: LogRecord) = buildString {
                            append("${format.formatCurrentTime()} ${logRecord.message}\n")
                            logRecord.thrown?.let {
                                append(it.stackTraceToString())
                                append('\n')
                            }
                        }
                    }
                }.let(::addHandler)
                useParentHandlers = false
            } catch (e: Exception) {
                logger.error("Could not create file logger", e)
            }

            if (!deletedExpired && SkyBlockUtils.onHypixel) {
                deletedExpired = true
                OSUtils.deleteExpiredFiles(SkyHanniMod.logsDir, SkyHanniMod.feature.dev.logExpiryTime.days)
            }
        }
    }

    fun log(message: String?) = fileLogger.info(message)

    /**
     * Logs [message] and the stack trace of [error] to the log file.
     * In a development environment the same text also goes to the console,
     * so a failure is visible without opening the log file first.
     */
    fun logError(message: String, error: Throwable) {
        fileLogger.log(Level.SEVERE, message, error)
        if (PlatformUtils.isDevEnvironment) {
            logger.error("SkyHanni logger '$filePath': $message", error)
        }
    }
}
