import org.gradle.api.HasImplicitReceiver
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.samWithReceiver)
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

samWithReceiver {
    annotation(HasImplicitReceiver::class.java.name)
}

dependencies {
    compileOnly(gradleApi())
    implementation(libs.gson)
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
    testImplementation(libs.kotlin.compiler.embeddable)
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    manifest.attributes("Kotlin-Compiler-Plugin-Since-Build" to "263")
}

tasks.named<KotlinCompile>("compileKotlin") {
    // Workaround to needing this annotation in both scopes
    source(layout.projectDirectory.file("../src/main/java/at/hannibal2/skyhanni/skyhannimodule/RegexTest.kt"))
}

tasks.withType<KotlinCompile> {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget("25"))
        languageVersion.set(KotlinVersion.KOTLIN_2_5)
        apiVersion.set(KotlinVersion.KOTLIN_2_4)
        // TODO: When Kotlin 2.5.10+ releases, update and set this back to 0
        //  https://youtrack.jetbrains.com/issue/KT-83578 was meant to be fixed in 2.5.0,
        //  but the fix didn't get merged in time (sound familiar? 🥺)
        freeCompilerArgs.add("-Xbackend-threads=1")
    }
}
