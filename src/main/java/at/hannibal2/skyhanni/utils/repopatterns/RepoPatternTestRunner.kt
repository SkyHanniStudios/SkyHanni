package at.hannibal2.skyhanni.utils.repopatterns

import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.json.fromJson
import java.util.regex.Pattern

object RepoPatternTestRunner {

    private const val RESOURCE_PATH = "assets/skyhanni/regextests.json"
    private const val LOCAL = "local"
    private const val REMOTE = "remote"

    @KSerializable
    data class Record(
        val loadClass: String = "",
        val ownerClass: String = "",
        val property: String = "",
        val entry: String = "",
        val matches: List<String> = emptyList(),
        val fails: List<String> = emptyList(),
    )

    fun run(includeRemote: Boolean): List<String> {
        val records = loadRecords() ?: return listOf("Regex test index $RESOURCE_PATH is missing")
        val failures = mutableListOf<String>()

        for (className in records.map { it.loadClass }.distinct()) {
            runCatching { Class.forName(className, true, javaClass.classLoader) }
                .onFailure { failures.add("Could not load $className: $it") }
        }

        val byLocation = RepoPatternManager.patternsByOwner()
        for (record in records) {
            val patterns = byLocation[record.ownerClass to record.property].orEmpty()
                .filter { record.entry.isEmpty() || it.owner?.entry == record.entry }
            if (patterns.isEmpty()) {
                failures.add("${record.describe()}: no repo pattern is delegated there")
                continue
            }
            failures.addAll(test(record, patterns, includeRemote))
        }
        return failures
    }

    private fun loadRecords(): List<Record>? {
        val stream = javaClass.classLoader.getResourceAsStream(RESOURCE_PATH) ?: return null
        return stream.reader(Charsets.UTF_8).use { ConfigManager.gson.fromJson<List<Record>>(it) }
    }

    private fun test(record: Record, patterns: List<CommonPatternInfo<*, *>>, includeRemote: Boolean): List<String> {
        val variants = buildList {
            add(LOCAL to patterns.flatMap { it.localPatterns() })
            if (includeRemote && patterns.any { it.wasOverridden }) add(REMOTE to patterns.flatMap { it.livePatterns() })
        }
        return variants.flatMap { (label, compiled) ->
            val shown = compiled.joinToString(" | ") { "`${it.pattern()}`" }
            val missed = record.matches.filter { test -> compiled.none { it.matcher(test).find() } }
                .map { "${record.describe()}: $label pattern $shown did not find `$it`" }
            val unwanted = record.fails.filter { test -> compiled.any { it.matcher(test).find() } }
                .map { "${record.describe()}: $label pattern $shown found `$it`, which is set to fail" }
            missed + unwanted
        }
    }

    private fun CommonPatternInfo<*, *>.localPatterns(): List<Pattern> = when (this) {
        is RepoPattern -> listOf(Pattern.compile(defaultPattern))
        is RepoPatternList -> defaultPattern.map(Pattern::compile)
    }

    private fun CommonPatternInfo<*, *>.livePatterns(): List<Pattern> = when (this) {
        is RepoPattern -> listOf(value)
        is RepoPatternList -> value
    }

    private fun Record.describe(): String = buildString {
        append(ownerClass.substringAfterLast('.'))
        append('.')
        append(property)
        if (entry.isNotEmpty()) append(" [").append(entry).append(']')
    }
}
