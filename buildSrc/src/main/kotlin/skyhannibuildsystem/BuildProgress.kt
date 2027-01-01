package skyhannibuildsystem

import org.gradle.api.Task
import org.gradle.api.logging.Logger
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Provider
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.Internal
import org.gradle.internal.logging.progress.ProgressLogger
import org.gradle.internal.logging.progress.ProgressLoggerFactory
import org.gradle.process.CommandLineArgumentProvider
import org.gradle.tooling.events.FinishEvent
import org.gradle.tooling.events.OperationCompletionListener
import org.gradle.tooling.events.task.TaskFinishEvent
import skyhannibuildsystem.progress.JavacProgressPlugin
import skyhannibuildsystem.progress.KotlinProgressOptions
import skyhannibuildsystem.progress.PhaseTimer
import skyhannibuildsystem.progress.ProgressReport
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.milliseconds

interface ProgressLoggerFactoryAccessor {
    @get:Inject
    val factory: ProgressLoggerFactory
}

class BuildProgressWatcher(
    private val taskPath: String,
    private val reportFile: File,
    private val progressLogger: ProgressLogger,
    private val timingLogger: Logger?,
    private val fileProperty: String?,
    private val showMemory: Boolean,
) : AutoCloseable {

    private val lock = Any()
    private val timer = PhaseTimer()

    @Volatile
    private var open = true

    private val poller = thread(start = false, isDaemon = true, name = "build-progress ${reportFile.nameWithoutExtension}") {
        var status = ""
        var shown = ""
        while (open) {
            val reported = runCatching { reportFile.takeIf(File::isFile)?.readText() }.getOrNull().orEmpty()
            synchronized(lock) {
                if (!open) return@thread
                if (reported.isNotBlank() && reported != status) {
                    status = reported
                    timer.observe(status)
                }
                val line = "[${timer.describePhase(withMemory = showMemory)}] $status"
                if (line != shown) {
                    shown = line
                    progressLogger.progress(line)
                }
            }
            runCatching { Thread.sleep(POLL_INTERVAL.inWholeMilliseconds) }.onFailure { return@thread }
        }
    }

    fun start() = apply {
        reportFile.delete()
        reportFile.parentFile.mkdirs()
        fileProperty?.let { System.setProperty(it, reportFile.absolutePath) }
        progressLogger.description = reportFile.nameWithoutExtension
        progressLogger.started()
        poller.start()
    }

    override fun close() {
        synchronized(lock) {
            if (!open) return
            open = false
            fileProperty?.let(System::clearProperty)
            progressLogger.completed()
            timingLogger?.lifecycle("$taskPath  ${timer.stop()}")
        }
        poller.interrupt()
    }

    private companion object {
        val POLL_INTERVAL = 200.milliseconds
    }
}

abstract class BuildProgressService : BuildService<BuildServiceParameters.None>, OperationCompletionListener, AutoCloseable {

    private val watchers = ConcurrentHashMap<String, BuildProgressWatcher>()

    fun start(taskPath: String, watcher: BuildProgressWatcher) {
        watchers.put(taskPath, watcher.start())?.close()
    }

    fun finish(taskPath: String) {
        watchers.remove(taskPath)?.close()
    }

    override fun onFinish(event: FinishEvent) {
        (event as? TaskFinishEvent)?.descriptor?.taskPath?.let(::finish)
    }

    override fun close() = watchers.keys.toList().forEach(::finish)
}

class JavacProgressArgument(@get:Internal val reportFile: File) : CommandLineArgumentProvider {
    override fun asArguments() = listOf("-Xplugin:${JavacProgressPlugin.NAME} ${reportFile.absolutePath}")
}

object BuildProgress {
    const val DIRECTORY = ProgressReport.DIRECTORY
    const val KOTLIN_PLUGIN_ID = KotlinProgressOptions.PLUGIN_ID
    const val KOTLIN_REPORT_FILE_OPTION = KotlinProgressOptions.REPORT_FILE_OPTION
    const val DETEKT_REPORT_FILE_NAME = "detekt.txt"
    const val DETEKT_FILE_PROPERTY = "detekt.progressFile"
    const val TIMING_PROPERTY = "build.progress.log"

    fun watch(
        task: Task,
        reportFile: File,
        service: Provider<BuildProgressService>,
        objects: ObjectFactory,
        logTimings: Boolean,
        fileProperty: String? = null,
        showMemory: Boolean = false,
    ) {
        val taskPath = task.path
        task.usesService(service)
        task.doFirst {
            val factory = objects.newInstance(ProgressLoggerFactoryAccessor::class.java).factory
            val progressLogger = factory.newOperation(BuildProgressWatcher::class.java)
            val timingLogger = logger.takeIf { logTimings }
            val watcher = BuildProgressWatcher(taskPath, reportFile, progressLogger, timingLogger, fileProperty, showMemory)
            service.get().start(taskPath, watcher)
        }
        task.doLast { service.get().finish(taskPath) }
    }
}
