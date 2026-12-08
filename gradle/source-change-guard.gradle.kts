class SourceStamps(private val sources: FileCollection) {
    private var before: Map<File, Pair<Long, Long>> = emptyMap()

    private fun snapshot() = sources.files.associateWith { it.length() to it.lastModified() }

    fun record() {
        before = snapshot()
    }

    fun changed(): List<File> {
        val after = snapshot()
        return (before.keys + after.keys).filter { before[it] != after[it] }
    }
}

tasks.configureEach {
    if (!name.startsWith("compile") && !name.startsWith("ksp") && !name.startsWith("stonecutterGenerate")) return@configureEach
    val stamps = SourceStamps(inputs.files.asFileTree.matching { include("**/*.kt", "**/*.java") })
    doFirst { stamps.record() }
    doLast {
        val changed = stamps.changed()
        if (changed.isEmpty()) return@doLast
        val listed = changed.take(10).joinToString("\n") { "  $it" }
        throw GradleException("$path: sources changed while the task was running, run the build again.\n$listed")
    }
}
