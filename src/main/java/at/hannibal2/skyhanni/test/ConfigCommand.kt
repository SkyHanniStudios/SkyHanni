package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator.at
import at.hannibal2.skyhanni.config.SkyHanniConfig
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatIntOrNull
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.ReflectionUtils.getPrivateFieldValue
import at.hannibal2.skyhanni.utils.ReflectionUtils.makeAccessible
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.json.Shimmy
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.observer.Property
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.net.URI
import java.nio.file.Path
import java.time.temporal.TemporalAccessor
import java.time.temporal.TemporalAmount
import java.util.Date
import java.util.UUID

// TODO in the future change something here
//  ^ Convert the command functions to suspend funs, use coroutines
//  ^ Separate the command logic from the config finding logic, so that the config finding logic can be used in other places
//  ^ Use Brigadier
@SkyHanniModule
object ConfigCommand {

    private var lastCommand = emptyArray<String>()

    // offered as tab completion and listed in the usage line, keep in sync with runCommand
    private val subcommands = listOf("search", "reset", "set", "toggle", "save", "autosave", "raw", "version", "rebuildgui", "migrate")

    private fun runCommand(args: Array<String>): String = if (args.isEmpty()) {
        "§cThis is a powerful config-edit command, only use it if you know what you are doing!"
    } else when (args[0].lowercase()) {
        "reset" -> resetCommand(args)
        "search" -> searchCommand(args)
        "set" -> setCommand(args)
        "toggle" -> toggleCommand(args)
        "save" -> saveCommand()
        "autosave" -> autoSaveCommand()
        "raw" -> rawCommand(args)
        "version" -> versionCommand(args)
        "rebuildgui" -> rebuildGuiCommand()
        "migrate" -> migrateCommand(args)
        else -> "§cUsage: §e/shconfig <${subcommands.joinToString("|")}>"
    }

    private fun resetCommand(args: Array<String>): String {
        if (args.size != 2) return "§cUsage: §e/shconfig reset <config element>"
        val term = args[1]
        if (term.startsWith("playerSpecific")) return "§cCannot reset §bplayerSpecific§c! Use §e/shconfig set §cinstead."
        if (term.startsWith("profileSpecific")) return "§cCannot reset §bprofileSpecific§c! Use §e/shconfig set §cinstead."

        try {
            val target = resolveReset(term, SkyHanniConfig())
            val affectedElements = findConfigElements({ it.startsWith("$term.") }, { true }).size
            if (affectedElements > 3 && !args.contentEquals(lastCommand)) {
                return "§cThis will change §f$affectedElements §cconfig elements! Use the command again to confirm."
            }
            target.assign()
            return "§7Reset §b$term §7to its default value."
        } catch (e: Throwable) {
            ErrorManager.logErrorWithData(
                e, "Could not reset config element '$term'",
                "term" to term,
                "args" to args.joinToString(" "),
            )
            return "§cCould not reset §b$term§c."
        }
    }

    private class ResetTarget(private val field: Field, private val defaultValue: Any, private val parent: Any) {
        fun assign() = field.set(parent, defaultValue)
    }

    // defaultRoot must not outlive the command, its objects end up in the live config
    private fun resolveReset(term: String, defaultRoot: SkyHanniConfig): ResetTarget {
        val (field, defaultValue, _) = getComplexField(term, defaultRoot)
        val (_, _, parent) = getComplexField(term, SkyHanniMod.feature)
        return ResetTarget(field, defaultValue, parent)
    }

    private fun searchCommand(args: Array<String>): String {
        if (args.size == 1) return "§cUsage: §e/shconfig search <config name> [class name]"

        return try {
            startSearch(args)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Error while trying to search config",
                "args" to args.joinToString(" "),
            )
            "§cError while trying to search the config."
        }
    }

    private fun setCommand(args: Array<String>): String {
        if (args.size < 3) return "§cUsage: §e/shconfig set <config name> <json element>"
        val term = args[1]
        val rawJson = readValue(args) ?: return "§cThe clipboard has no text!"

        val shimmy = findShimmy(term) { return it }

        val affectedElements = findConfigElements({ it.startsWith("$term.") }, { true }).size
        if (affectedElements > 3 && !args.contentEquals(lastCommand)) {
            return "§cThis will change §f$affectedElements §cconfig elements! Use the command again to confirm."
        }

        val element = ConfigManager.gson.fromJson(rawJson, JsonElement::class.java)
        return try {
            // features read the config on the main thread, so it is changed there as well
            RenderUtils.scheduleOnRenderThread { shimmy.setJson(element) }.join()
            "§7Changed §b$term §7to §f${shortValue(rawJson)}§7."
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Could not change config element",
                "old" to shimmy.getJson(),
                "term" to term,
                "rawJson" to rawJson,
                "args" to args.joinToString(" "),
            )
            "§cCould not change §b$term §cto §f${shortValue(rawJson)}§c."
        }
    }

    private fun toggleCommand(args: Array<String>): String {
        if (args.size == 1 || args.size == 3) return "§cUsage: §e/shconfig toggle <config name> [value 1] [value 2]"

        val path = args[1]
        val rawJson1 = if (args.size > 2) args[2] else "true"
        val rawJson2 = if (args.size > 2) args[3] else "false"

        return try {
            // reads exactly this path, a contains search would also match longer paths that start the same
            val currentValue = findShimmy(path) { return it }.getJson()
            val firstValue = ConfigManager.gson.fromJson(rawJson1, JsonElement::class.java)
            val newValue = if (currentValue == firstValue) rawJson2 else rawJson1

            setCommand(arrayOf("set", path, newValue))
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Error while trying to toggle config element",
                "path" to path,
                "rawJson1" to rawJson1,
                "rawJson2" to rawJson2,
            )
            "§cError while trying to toggle §b$path§c."
        }
    }

    /** Resolves a /shconfig path. Calls [onError] with the message for the player when the path does not resolve. */
    private inline fun findShimmy(term: String, onError: (String) -> Nothing): Shimmy {
        val root: Any = when {
            term.startsWith("config") -> SkyHanniMod.feature
            term.startsWith("playerSpecific") -> ProfileStorageData.playerSpecific ?: onError("§bplayerSpecific §cis not loaded!")
            term.startsWith("profileSpecific") -> ProfileStorageData.profileSpecific ?: onError("§bprofileSpecific §cis not loaded!")
            else -> onError("§cUnknown config location §b$term§c!")
        }
        return Shimmy(root, term.split(".").drop(1)) ?: onError("§cConfig element §b$term §cnot found!")
    }

    private fun saveCommand(): String {
        val failed = SkyHanniMod.configManager.saveAll("manual-command")
        if (failed.isEmpty()) return "§7Saved all config files."
        return "§cCould not save ${failed.joinToString("§c, ") { "§b${it.fileName}.json" }}§c."
    }

    private fun autoSaveCommand(): String {
        val configManager = SkyHanniMod.configManager
        configManager.autoSave = !configManager.autoSave
        if (configManager.autoSave) return "§7Auto save is on again."
        val writers = "§e/shconfig save§7, §eraw §7and §eversion"
        return "§7Auto save is off until the next restart. Only $writers §7can still write the config files."
    }

    private fun rebuildGuiCommand(): String {
        // the main thread reads the editor and processor when it opens the config GUI, so they are replaced there
        DelayedRun.runOrNextTick { SkyHanniMod.configManager.recreateConfig() }
        return "§7Rebuilding the config GUI. Open §e/sh §7to see the changes."
    }

    /**
     * The value argument of set and raw: every argument after the config path joined with spaces, or the clipboard
     * text when that argument is "clipboard". Null when the clipboard is blank or cannot be read.
     */
    private fun readValue(args: Array<String>): String? {
        val value = args.drop(2).joinToString(" ")
        return if (value == "clipboard") OSUtils.readFromClipboard()?.takeIf { it.isNotBlank() } else value
    }

    /** Shortens a value for a chat message, a value from the clipboard can be very long. */
    private fun shortValue(rawJson: String): String =
        if (rawJson.length <= 80) rawJson else "${rawJson.take(50)}... (${rawJson.length} characters)"

    private fun rawCommand(args: Array<String>): String {
        if (args.size < 2) return "§cUsage: §e/shconfig raw <file>.<path> [json element|clipboard]"
        val term = args[1]
        val fileName = term.substringBefore(".")
        val fileType = ConfigFileType.entries.find { it.fileName == fileName }
            ?: return "§cUnknown config file §b$fileName§c! Known: ${ConfigFileType.entries.joinToString("§c, ") { "§b${it.fileName}" }}"
        if (!fileType.file.exists()) return "§b$fileName.json §cdoes not exist yet."
        val path = term.split(".").drop(1)
        if (path.any { it.isEmpty() }) return "§cThe path §b$term §chas an empty part."
        val json = SkyHanniMod.configManager.readFileJson(fileType)
        return when {
            args.size == 2 -> readRaw(term, fileType, path, json)
            SkyHanniMod.configManager.autoSave ->
                "§cTurn auto save off first with §e/shconfig autosave§c, otherwise the next save overwrites §b$fileName.json§c."

            path.isEmpty() -> "§e/shconfig raw §cneeds a path inside the file to write to."
            else -> writeRaw(args, term, fileType, path, json)
        }
    }

    private fun readRaw(term: String, fileType: ConfigFileType, path: List<String>, json: JsonObject): String {
        val element = json.at(path, init = false) ?: return "§cNothing at §b$term §cin §b${fileType.fileName}.json§c."
        OSUtils.copyToClipboard(ConfigManager.gson.toJson(element))
        return "§7Copied §b$term §7from §b${fileType.fileName}.json §7to the clipboard."
    }

    private fun writeRaw(args: Array<String>, term: String, fileType: ConfigFileType, path: List<String>, json: JsonObject): String {
        val file = "${fileType.fileName}.json"
        val rawJson = readValue(args) ?: return "§cThe clipboard has no text!"
        val element = ConfigManager.gson.fromJson(rawJson, JsonElement::class.java)
        // gson leaves out null values when it writes the file
        if (element.isJsonNull) return "§cCannot write §fnull§c, that would remove §b$term §cfrom §b$file§c."
        val parent = json.at(path.dropLast(1), init = true) as? JsonObject
            ?: return "§cCannot write into §b$term§c, a part of the path is not an object."
        parent.add(path.last(), element)
        SkyHanniMod.configManager.writeFileJson(fileType, json)
        val hint = "Restart with auto save still off to load it. §e/shconfig save §7would overwrite it."
        return "§7Wrote §f${shortValue(rawJson)} §7to §b$term §7in §b$file§7. $hint"
    }

    private fun versionCommand(args: Array<String>): String {
        if (args.size > 1) {
            val version = args[1].formatIntOrNull() ?: return "§cUsage: §e/shconfig version [number]"
            return rawCommand(arrayOf("raw", "config.lastVersion", version.toString()))
        }
        if (!ConfigFileType.FEATURES.file.exists()) return "§bconfig.json §cdoes not exist yet."
        val fileVersion = SkyHanniMod.configManager.readFileJson(ConfigFileType.FEATURES)["lastVersion"]
        return "§bconfig.json §7has lastVersion §f$fileVersion§7, the code is at §f${ConfigUpdaterMigrator.CONFIG_VERSION}§7."
    }

    /**
     * Runs the config migrations on a copy of config.json read from disk and puts the part before and after into the
     * clipboard. Neither the loaded config nor config.json changes, but a migration that writes a file of its own does so.
     */
    private fun migrateCommand(args: Array<String>): String {
        val fromVersion = args.getOrNull(1)?.formatIntOrNull()?.takeIf { args.size <= 3 }
            ?: return "§cUsage: §e/shconfig migrate <from version> [path inside config.json]"
        val codeVersion = ConfigUpdaterMigrator.CONFIG_VERSION
        if (fromVersion !in 0 until codeVersion) return "§cThe version has to be between §f0 §cand §f${codeVersion - 1}§c."
        if (!ConfigFileType.FEATURES.file.exists()) return "§bconfig.json §cdoes not exist yet."
        val path = args.getOrNull(2)?.split(".").orEmpty()
        if (path.any { it.isEmpty() }) return "§cThe path §b${args[2]} §chas an empty part."

        val before = SkyHanniMod.configManager.readFileJson(ConfigFileType.FEATURES)
        before.addProperty("lastVersion", fromVersion)
        val after = ConfigUpdaterMigrator.fixConfig(before.deepCopy())
        val beforePart = before.at(path, init = false)
        val afterPart = after.at(path, init = false)
        OSUtils.copyToClipboard(migrationReport(fromVersion, codeVersion, path, beforePart, afterPart))

        // fixConfig always raises lastVersion, which would make every whole-file run count as changed
        val changed = if (path.isEmpty()) {
            before.deepCopy().apply { remove("lastVersion") } != after.deepCopy().apply { remove("lastVersion") }
        } else {
            beforePart != afterPart
        }
        val target = if (path.isEmpty()) "§bconfig.json" else "§b${path.joinToString(".")}"
        val result = when {
            beforePart == null && afterPart == null -> "§7is not present before or after the migration"
            changed -> "§7changed"
            else -> "§7did not change"
        }
        return "§7Migrated a copy of §bconfig.json §7from §f$fromVersion §7to §f$codeVersion§7: $target $result. " +
            "Before and after are in the clipboard, the file itself did not change."
    }

    private fun migrationReport(from: Int, to: Int, path: List<String>, before: JsonElement?, after: JsonElement?): String {
        val location = if (path.isEmpty()) "the whole file" else path.joinToString(".")
        return buildString {
            appendLine("Migration of a copy of config.json from lastVersion $from to $to, showing $location")
            appendLine()
            appendLine("Before:")
            appendLine(before?.let { ConfigManager.gson.toJson(it) } ?: "<not present>")
            appendLine()
            appendLine("After:")
            append(after?.let { ConfigManager.gson.toJson(it) } ?: "<not present>")
        }
    }

    private fun createFilter(condition: Boolean, searchTerm: () -> String): Pair<(String) -> Boolean, String> {
        return if (condition && searchTerm() != "all") {
            val term = searchTerm()
            Pair({ it.lowercase().contains(term) }, "'$term'")
        } else Pair({ true }, "<all>")
    }

    private fun startSearch(args: Array<String>): String {
        val (configFilter, configSearchTerm) = createFilter(true) { args[1].lowercase() }
        val (classFilter, classSearchTerm) = createFilter(args.size == 3) { args[2].lowercase() }

        val elements = findConfigElements(configFilter, classFilter)
        val builder = StringBuilder()
        builder.append("```\n")
        builder.append("Search config for SkyHanni ${SkyHanniMod.VERSION}\n")
        builder.append("configSearchTerm: $configSearchTerm\n")
        builder.append("classSearchTerm: $classSearchTerm\n")
        builder.append("\n")
        val size = elements.size
        builder.append("Found $size config elements:\n")
        for (entry in elements) {
            builder.append(entry)
            builder.append("\n")
        }
        builder.append("```")
        OSUtils.copyToClipboard(builder.toString())
        return "§7Copied §f$size §7search results to the clipboard."
    }

    // TODO: Use ConfigUtils.traverseConfig instead of reflection to find config elements
    private fun findConfigElements(
        configFilter: (String) -> Boolean,
        classFilter: (String) -> Boolean,
    ): MutableList<String> {
        val list = mutableListOf<String>()

        for ((name, obj) in loadAllRootFields()) {
            if (name == "config.DISCORD") continue
            if (name == "config.GITHUB") continue

            // this is the old, unused storage area
            if (name.startsWith("config.hidden")) continue

            if (name == "config.storage.players") continue
            if (name == "playerSpecific.profiles") continue

            val description = if (obj != null) {
                val className = obj.getClassName()
                if (!classFilter(className)) continue
                describeElement(obj, obj.getObjectName(), className)
            } else "null"

            if (configFilter(name)) {
                list.add("$name $description")
            }
        }
        return list
    }

    private fun describeElement(obj: Any, objectName: String, className: String): String {
        val hasDefaultToString = objectName.startsWith(className)
        val isFeatureConfig = objectName.startsWith("at.hannibal2.skyhanni.config.features.")
        val isStorage = objectName.startsWith("at.hannibal2.skyhanni.config.storage.Storage")
        return if (obj !is Runnable && hasDefaultToString && (isFeatureConfig || isStorage)) {
            "<category>"
        } else "$className = $objectName"
    }

    private fun loadAllRootFields(): Map<String, Any?> = buildMap {
        putAll(loadAllFields("config", SkyHanniMod.feature))

        val playerSpecific = ProfileStorageData.playerSpecific
        if (playerSpecific != null) {
            putAll(loadAllFields("playerSpecific", playerSpecific))
        } else {
            this["playerSpecific"] = null
        }

        val profileSpecific = ProfileStorageData.profileSpecific
        if (profileSpecific != null) {
            putAll(loadAllFields("profileSpecific", profileSpecific))
        } else {
            this["profileSpecific"] = null
        }
    }

    private fun getComplexField(term: String, startObject: Any): Triple<Field, Any, Any> {
        var parentObject = startObject
        var obj = startObject
        val line = term.split(".").drop(1)
        var field: Field? = null
        for (entry in line) {
            field = obj.javaClass.getDeclaredField(entry).makeAccessible()
            parentObject = obj
            obj = field.get(obj)
        }
        if (field == null) {
            throw Error("Could not find field for '$term'")
        }
        return Triple(field, obj, parentObject)
    }

    @Suppress("CyclomaticComplexMethod")
    private fun loadAllFields(parentName: String, obj: Any, depth: Int = 0): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        if (depth == 8) { // this is only a backup for safety, needs increasing someday maybe
            map["$parentName.<end of depth>"] = null
            return map
        }
        if (obj.javaClass.`package`?.name?.startsWith("java.") == true) {
            return map
        }
        for (field in obj.javaClass.declaredFields) {
            if (Modifier.isStatic(field.modifiers)) continue

            val name = field.name
            if (parentName == "playerSpecific" && name == "profiles") continue
            if (parentName == "config.storage" && name == "players") continue
            if (parentName == "config" && name == "storage") continue
            val fieldName = "$parentName.$name"

            try {
                val value = field.makeAccessible().get(obj)
                map[fieldName] = value
                if (!isLeaf(value)) {
                    map.putAll(loadAllFields(fieldName, value, depth + 1))
                }
            } catch (_: Throwable) {
                SkyHanniMod.logger.warn("Could not access field '$fieldName' in class '${obj.javaClass.name}'")
                continue
            }
        }

        return map
    }

    private fun isLeaf(v: Any?): Boolean = v == null ||
        v is Boolean || // true, false
        v is Char || // 'x'
        v is Number || // Int, Long, Double, Float, Byte, Short, BigDecimal
        v is String || // "hello"
        v is InputConstants.Key || // keybinds
        v is Map<*, *> || // any Map<_, _>
        v is Collection<*> || // List, Set, Queue
        v is TemporalAccessor || // LocalDate, Instant, LocalTime
        v is TemporalAmount || // Duration, Period
        v is Date || // java.util.Date
        v is UUID || // java.util.UUID
        v is URI || // java.net.URI
        v is Path || // java.nio.file.Path
        v is File || // java.io.File
        v.javaClass.isArray || // Array<*>, IntArray, String[]
        v.javaClass.isEnum // any enum type

    private fun Any.getClassName(): String {
        if (this is Property<*>) {
            val value = getPrivateFieldValue("value")
            val name = value.getClassName()
            return "moulconfig.Property<$name>"
        }

        if (this is Runnable) return "Runnable"

        // we don't use javaClass.simpleName since we want to catch edge cases
        return when (val name = javaClass.name) {
            "at.hannibal2.skyhanni.config.core.config.Position" -> "Position"
            "java.lang.Boolean" -> "Boolean"
            "java.lang.Integer" -> "Int"
            "java.lang.Long" -> "Long"
            "java.lang.String" -> "String"
            "java.lang.Double" -> "Double"
            "io.github.notenoughupdates.moulconfig.observer.Property" -> "moulconfig.Property"
            "com.google.gson.internal.LinkedTreeMap" -> "LinkedTreeMap"
            "java.util.ArrayList" -> "List"
            "java.util.HashMap" -> "Map"

            else -> name
        }
    }

    private fun Any.getObjectName(): String = when (this) {
        is Position -> {
            val x = getPrivateFieldValue("x")
            val y = getPrivateFieldValue("y")
            val scale = getPrivateFieldValue("scale")
            "($x, $y, $scale)"
        }

        is String if isEmpty() -> "<empty string>"
        is String -> "'$this'"
        is Property<*> -> getPrivateFieldValue("value").getObjectName()
        is Int -> addSeparators()
        is Long -> addSeparators()
        is Runnable -> "<Runnable>"
        else -> toString()
    }

    // paths are relative to the config root, without the "config." prefix
    private val allKeybinds: Set<String> by lazy {
        buildSet {
            ConfigUtils.traverseConfig(SkyHanniConfig()) { _, field, path ->
                if (field.getAnnotation(ConfigEditorKeyMapping::class.java) != null) {
                    add(path)
                }
            }
        }
    }

    private fun resetAllKeybinds() {
        val keybinds = allKeybinds
        if (keybinds.isEmpty()) {
            ErrorManager.logErrorStateWithData(
                "Could not reset SkyHanni keybinds",
                "no keybind paths found in the config",
                ignoreErrorCache = true,
            )
            return
        }

        val defaultRoot = SkyHanniConfig()
        val failures = mutableMapOf<String, Throwable>()
        for (path in keybinds) {
            val term = "config.$path"
            try {
                resolveReset(term, defaultRoot).assign()
            } catch (e: Throwable) {
                failures[term] = e
            }
        }

        val firstFailure = failures.values.firstOrNull()
        if (firstFailure == null) {
            ChatUtils.chat("§aSuccessfully reset all ${keybinds.size} SkyHanni keybinds")
            return
        }
        val resetCount = keybinds.size - failures.size
        if (resetCount > 0) {
            ChatUtils.chat("§eReset $resetCount of ${keybinds.size} SkyHanni keybinds")
        }
        ErrorManager.logErrorWithData(
            firstFailure, "Could not reset ${failures.size} SkyHanni keybinds",
            "failed paths" to failures.keys.joinToString(", "),
            ignoreErrorCache = true,
        )
        // ErrorManager takes one throwable, so the other failures go to the log
        for ((term, e) in failures.entries.drop(1)) {
            SkyHanniMod.logger.warn("Could not reset keybind '$term'", e)
        }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shconfig") {
            description = "Searches, changes and saves the config §c(warning, dangerous!)"
            category = CommandCategory.DEVELOPER_DEBUG
            legacyCallbackArgs(subcommands) {
                SkyHanniMod.launchCoroutine("shconfig command") {
                    ChatUtils.chat(runCommand(it))
                }
                lastCommand = it
            }
        }
        event.registerBrigadier("shresetkeybinds") {
            category = CommandCategory.DEVELOPER_DEBUG
            description = "Resets all of your SkyHanni keybinds"
            aliases = listOf("shkeybindreset")
            simpleCallback {
                CoroutineSettings("Resetting all keybinds").launch {
                    resetAllKeybinds()
                }
            }
        }
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Config Saving")
        if (SkyHanniMod.configManager.autoSave) {
            event.addIrrelevant("auto save is on")
        } else {
            event.addData("auto save is off, only /shconfig save, raw and version can write the config files")
        }
    }
}
