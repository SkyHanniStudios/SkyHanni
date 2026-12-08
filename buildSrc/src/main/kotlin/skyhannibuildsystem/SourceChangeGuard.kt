package skyhannibuildsystem

import org.gradle.api.GradleException
import org.gradle.api.Task
import org.gradle.api.file.FileCollection
import java.io.File

class SourceStamps(private val sources: FileCollection) {

    private data class Stamp(val length: Long, val lastModified: Long)

    private var before: Map<File, Stamp> = emptyMap()

    private fun snapshot() = sources.asFileTree.files.associateWith { Stamp(it.length(), it.lastModified()) }

    fun record() {
        before = snapshot()
    }

    fun changed(): List<File> {
        val after = snapshot()
        return (before.keys + after.keys).filter { before[it] != after[it] }
    }
}

object SourceChangeGuard {
    private const val MAX_LISTED = 10

    fun watch(task: Task, sources: FileCollection) {
        val taskPath = task.path
        val stamps = SourceStamps(sources)
        task.doFirst { stamps.record() }
        task.doLast {
            val changed = stamps.changed()
            if (changed.isEmpty()) return@doLast
            val listed = changed.take(MAX_LISTED).joinToString("\n") { "  $it" }
            throw GradleException("$taskPath: ${changed.size} source file(s) changed while the task was running. Run the build again.\n$listed")
        }
    }
}
