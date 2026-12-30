package skyhannibuildsystem

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

abstract class KotlinAotCache @Inject constructor(private val execOperations: ExecOperations) : DefaultTask() {

    @get:Classpath
    abstract val daemonClasspath: ConfigurableFileCollection

    @get:Input
    abstract val daemonArguments: ListProperty<String>

    @get:Input
    abstract val javaVersion: Property<String>

    @get:Internal
    abstract val javaHome: Property<String>

    @get:Internal
    abstract val compilerArguments: ListProperty<String>

    @get:Internal
    abstract val libraries: ConfigurableFileCollection

    @get:Internal
    abstract val sources: ConfigurableFileCollection

    @get:OutputFile
    abstract val cacheFile: RegularFileProperty

    @TaskAction
    fun record() {
        val cache = cacheFile.get().asFile
        check(!cache.exists() || cache.delete()) { "$cache is in use. Stop the Kotlin daemon and try again." }

        val classes = temporaryDir.resolve("classes")
        val arguments = compilerArguments.get() + listOf("-d", classes.path, "-classpath", libraries.asPath) + sources.map(File::getPath)
        val argumentFile = temporaryDir.resolve("compiler.args")
        argumentFile.writeText(arguments.joinToString("\n") { "\"${it.replace("\\", "\\\\")}\"" })

        execOperations.exec {
            executable = File(javaHome.get()).resolve("bin/java").path
            args(daemonArguments.get())
            args("-XX:AOTCacheOutput=${cache.path}", "-cp", daemonClasspath.asPath)
            args("org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "@${argumentFile.path}")
        }
        check(cache.isFile) { "Java did not write $cache" }
        classes.deleteRecursively()
    }
}
