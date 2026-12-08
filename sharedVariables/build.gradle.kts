import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    `kotlin-dsl`
    `java-gradle-plugin`
}

repositories {
    mavenCentral()
    mavenLocal()
}

dependencies {
    implementation(libs.gson)
    implementation(libs.guava)
}

sourceSets.main {
    kotlin.srcDir(file("src"))
}

class SourceStamps(private val sources: FileCollection) {
    private var before: Map<File, Pair<Long, Long>> = emptyMap()

    private fun snapshot() = sources.asFileTree.files.associateWith { it.length() to it.lastModified() }

    fun record() {
        before = snapshot()
    }

    fun changed(): List<File> {
        val after = snapshot()
        return (before.keys + after.keys).filter { before[it] != after[it] }
    }
}

tasks.withType<KotlinCompile> {
    val stamps = SourceStamps(sources)
    doFirst { stamps.record() }
    doLast {
        val changed = stamps.changed()
        if (changed.isEmpty()) return@doLast
        val listed = changed.take(10).joinToString("\n") { "  $it" }
        throw GradleException("$path: ${changed.size} source file(s) changed while the task was running. Run the build again.\n$listed")
    }
}

gradlePlugin {
    plugins {
        create("simplePlugin") {
            id = "at.skyhanni.shared-variables"
            implementationClass = "at.skyhanni.sharedvariables.NoOp"
        }
    }
}
