#!/usr/bin/env kotlin

// Execution context: PR branch, called via gradle-retry action

import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

// How many times to retry - override with MAX_RETRIES env var
val maxAttempts = System.getenv("MAX_RETRIES")?.toIntOrNull() ?: 3

// Grab everything after the script name as our gradlew args
val gradleArgs = args.toList()
if (gradleArgs.isEmpty()) {
    println("Usage: gradlew-retry.kts <gradlew-args...>")
    exitProcess(1)
}

val transientBackoffs = listOf(20.seconds, 60.seconds)

val transientNetworkRegex = Regex(
    "(?:status code|HTTP response code:|unsuccessful status ?\\(?) ?(?:408|429|5\\d\\d)\\b|" +
        "SocketTimeoutException|HttpTimeoutException|Connect(?:ion)? timed out|Read timed out|Connection reset|" +
        "UnknownHostException|ConnectException|SSL\\w*Exception|NoHttpResponseException|Premature end of Content-Length",
)

val missingDependencyRegex = Regex(
    "was not found in any of the following sources|Could not find [\\w.-]+:[\\w.-]+:[\\w.+-]+|Could not find [\\w.+-]+\\.pom",
)

val transientNetworkMatches = listOf(
    "Caused by: org.gradle.internal.resource.HttpErrorStatusCodeException: Received status code 429 from server: Too Many Requests",
    "Could not GET 'https://maven.minecraftforge.net/org/apache/logging/log4j/log4j-core/'. " +
        "Received status code 502 from server: Bad Gateway",
    "Caused by: java.io.IOException: Server returned HTTP response code: 502 for URL: " +
        "https://github.com/NotEnoughUpdates/NotEnoughUpdates-Repo/archive/refs/heads/master.zip",
    "HTTP request to (https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) returned unsuccessful status(503)",
    "HTTP request returned unsuccessful status (504)",
    "Received status code 408 from server: Request Timeout",
    "Caused by: java.net.SocketTimeoutException: Read timed out",
    "Caused by: java.net.http.HttpTimeoutException: request timed out",
    "Caused by: java.net.SocketException: Connection reset",
    "Caused by: java.net.ConnectException: Connection refused",
    "Caused by: java.net.UnknownHostException: repo.maven.apache.org",
    "Caused by: javax.net.ssl.SSLHandshakeException: Remote host terminated the handshake",
    "Caused by: org.apache.http.NoHttpResponseException: maven.fabricmc.net:443 failed to respond",
)

val transientNetworkNonMatches = listOf(
    "Caused by: org.jetbrains.kotlin.gradle.tasks.CompilationErrorException: Unresolved reference 'ChatFormatting'.",
    "Caused by: java.lang.Exception: KSP failed with exit code: PROCESSING_ERROR",
    "Caused by: java.io.FileNotFoundException: https://github.com/SkyHanniStudios/SkyHanni-REPO/archive/refs/heads/main.tar.gz",
    "Caused by: dev.detekt.tooling.api.IssuesFound: Analysis failed with 1 issues.",
    "Caused by: org.gradle.internal.resource.HttpErrorStatusCodeException: Received status code 404 from server: Not Found",
    "Received status code 403 from server: Forbidden",
    "org.gradle.api.tasks.TaskExecutionException: Execution failed for task ':1.21.10:detektMain'.",
    "at org.gradle.api.internal.tasks.execution.SkipTaskWithNoActionsExecuter.execute(SkipTaskWithNoActionsExecuter.java:57)",
    "e: file:///home/runner/work/SkyHanni/SkyHanni/src/main/java/at/hannibal2/skyhanni/features/event/stockexchange/" +
        "StonksAuctionTimer.kt:80:1 Syntax error: Expecting member declaration.",
    "Configuration cache entry discarded due to serialization error.",
)

val missingDependencyMatches = listOf(
    "org.gradle.api.plugins.UnknownPluginException: Plugin [id: 'org.jetbrains.kotlin.jvm', version: '2.4.21', apply: false] " +
        "was not found in any of the following sources:",
    "Plugin [id: 'net.fabricmc.fabric-loom-remap', version: '1.19.5', apply: false] was not found in any of the following sources:",
    "              > Could not find junit-bom-5.10.0.pom (org.junit:junit-bom:5.10.0).",
    "Caused by: org.gradle.internal.resolve.ModuleVersionNotFoundException: " +
        "Could not find org.notenoughupdates.moulconfig:modern-26.3:4.7.2.",
    "     > Could not find net.fabricmc:fabric-loader-junit:0.20.1.",
)

val missingDependencyNonMatches = listOf(
    "Could not resolve all files for configuration ':26.2:compileClasspath'.",
    "Could not GET 'https://repo.maven.apache.org/maven2/net/minecraft/minecraft-merged-35883a9d0b/26.1.2/" +
        "minecraft-merged-35883a9d0b-26.1.2.pom'.",
    "e: file:///home/runner/work/SkyHanni/SkyHanni/src/main/java/at/hannibal2/skyhanni/utils/StringUtils.kt:444:71 " +
        "Unresolved reference 'ChatFormatting'.",
    "Caused by: java.io.FileNotFoundException: https://github.com/SkyHanniStudios/SkyHanni-REPO/archive/refs/heads/main.tar.gz",
    "Caused by: dev.detekt.tooling.api.IssuesFound: Analysis failed with 1 issues.",
    "Caused by: java.lang.Exception: KSP failed with exit code: PROCESSING_ERROR",
)

fun Regex.verifyExamples(name: String, matches: List<String>, nonMatches: List<String>) {
    val failures = matches.filterNot { containsMatchIn(it) }.map { "  missed: $it" } +
        nonMatches.filter { containsMatchIn(it) }.map { "  wrongly matched: $it" }
    check(failures.isEmpty()) { "$name regex failed its stored examples:\n${failures.joinToString("\n")}" }
}

transientNetworkRegex.verifyExamples("transientNetwork", transientNetworkMatches, transientNetworkNonMatches)
missingDependencyRegex.verifyExamples("missingDependency", missingDependencyMatches, missingDependencyNonMatches)

var refreshed = false
for (attempt in 1..maxAttempts) {
    val cmd = buildList {
        addAll(listOf("./gradlew"))
        addAll(gradleArgs)
        addAll(listOfNotNull("--refresh-dependencies".takeIf { refreshed }))
    }
    println("Gradle attempt #$attempt/$maxAttempts: ${cmd.joinToString(" ")}")

    val proc = ProcessBuilder(cmd)
        .redirectErrorStream(true)
        .start()

    val outputLines = mutableListOf<String>()
    proc.inputStream.bufferedReader().forEachLine { line ->
        println(line)
        outputLines.add(line)
    }
    proc.waitFor()

    val output = outputLines.joinToString("\n")

    when {
        proc.exitValue() == 0 -> {
            println("✅ Build succeeded on attempt #$attempt")
            exitProcess(0)
        }

        attempt == maxAttempts -> Unit

        transientNetworkRegex.containsMatchIn(output) -> {
            val backoff = transientBackoffs.getOrElse(attempt - 1) { transientBackoffs.last() }
            println("   transient network error; retrying in ${backoff.inWholeSeconds} seconds...")
            Thread.sleep(backoff.toJavaDuration())
        }

        !refreshed && missingDependencyRegex.containsMatchIn(output) -> {
            println("   dependency reported missing; retrying with --refresh-dependencies...")
            refreshed = true
        }

        else -> {
            println("   non-retryable failure; aborting.")
            exitProcess(proc.exitValue())
        }
    }
}

println("❌ failed after $maxAttempts attempts")
exitProcess(1)
