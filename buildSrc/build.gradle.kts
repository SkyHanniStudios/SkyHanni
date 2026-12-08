import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    `kotlin-dsl`
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    maven("https://jitpack.io") {
        content {
            @Suppress("UnstableApiUsage")
            includeGroupAndSubgroups("com.github")
        }
    }
}

dependencies {
    implementation(libs.gson)
    implementation(libs.kotlin.stdlib)
    implementation(libs.changelog.builder)
    implementation(files("../sharedVariables/build/libs/sharedVariables.jar"))
    implementation(libs.methanol)
    compileOnly(libs.kotlin.compiler.embeddable) {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
    }
    compileOnly(libs.ksp.api)
    compileOnly(libs.detekt.api) {
        exclude(group = "org.jetbrains.kotlin")
    }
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
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget("25"))
        languageVersion.set(KotlinVersion.KOTLIN_2_4)
        apiVersion.set(KotlinVersion.KOTLIN_2_4)
    }
}
