package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launchCoroutine
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.SkyHanniConfig
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.ReflectionUtils.getPrivateFieldValue
import at.hannibal2.skyhanni.utils.ReflectionUtils.makeAccessible
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.json.Shimmy
import com.google.gson.JsonElement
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
import kotlin.time.Duration.Companion.seconds

// TODO in the future change something here
//  ^ Convert the command functions to suspend funs, use coroutines
//  ^ Separate the command logic from the config finding logic, so that the config finding logic can be used in other places
//  ^ Use Brigadier
@SkyHanniModule
object SkyHanniConfigSearchResetCommand {

    private var lastCommand = emptyArray<String>()

    private fun runCommand(args: Array<String>): String = if (args.isEmpty()) {
        "§cThis is a powerful config-edit command, only use it if you know what you are doing!"
    } else when (args[0].lowercase()) {
        "reset" -> resetCommand(args)
        "search" -> searchCommand(args)
        "set" -> setCommand(args)
        "toggle" -> toggleCommand(args)
        else -> "§c/shconfig <search;reset;set;toggle>"
    }

    private fun resetCommand(args: Array<String>): String {
        if (args.size != 2) return "§c/shconfig reset <config element>"
        val term = args[1]
        if (term.startsWith("playerSpecific")) return "§cCannot reset playerSpecific! Use §e/shconfig set §cinstead."
        if (term.startsWith("profileSpecific")) return "§cCannot reset profileSpecific! Use §e/shconfig set §cinstead."

        try {
            val target = resolveReset(term, SkyHanniConfig())
            val affectedElements = findConfigElements({ it.startsWith("$term.") }, { true }).size
            if (affectedElements > 3 && !args.contentEquals(lastCommand)) {
                return "§cThis will change $affectedElements config elements! Use the command again to confirm."
            }
            target.assign()
            return "§eSuccessfully reset config element '$term'"
        } catch (e: Throwable) {
            ErrorManager.logErrorWithData(
                e, "Could not reset config element '$term'",
                "term" to term,
                "args" to args.joinToString(" "),
            )
            return "§cCould not reset config element '$term'"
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
        if (args.size == 1) return "§c/shconfig search <config name> [class name]"

        return try {
            startSearch(args)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Error while trying to search config",
                "args" to args.joinToString(" "),
            )
            "§cError while trying to search config"
        }
    }

    private fun setCommand(args: Array<String>): String {
        if (args.size < 3) return "§c/shconfig set <config name> <json element>"
        val term = args[1]
        var rawJson = args.drop(2).joinToString(" ")
        if (rawJson == "clipboard") {
            val readFromClipboard = OSUtils.readFromClipboard() ?: return "§cClipboard has no string!"
            rawJson = readFromClipboard
        }

        val root: Any = when {
            term.startsWith("config") -> SkyHanniMod.feature

            term.startsWith("playerSpecific") -> {
                ProfileStorageData.playerSpecific ?: return "§cplayerSpecific is null!"
            }

            term.startsWith("profileSpecific") -> {
                ProfileStorageData.profileSpecific ?: return "§cprofileSpecific is null!"
            }

            else -> return "§cUnknown config location!"
        }

        val affectedElements = findConfigElements({ it.startsWith("$term.") }, { true }).size
        if (affectedElements > 3 && !args.contentEquals(lastCommand)) {
            return "§cThis will change $affectedElements config elements! Use the command again to confirm."
        }

        val element = ConfigManager.gson.fromJson(rawJson, JsonElement::class.java)
        val list = term.split(".").drop(1)
        val shimmy = Shimmy(root, list) ?: return "§cCould not change config element '$term', not found!"
        return try {
            shimmy.setJson(element)
            "§eChanged config element $term to $rawJson."
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Could not change config element",
                "old" to shimmy.getJson(),
                "term" to term,
                "rawJson" to rawJson,
                "args" to args.joinToString(" "),
            )
            "§cCould not change config element '$term' to '$rawJson'"
        }
    }

    private fun toggleCommand(args: Array<String>): String {
        if (args.size == 1 || args.size == 3) return "§c/shconfig toggle <config name> [value 1] [value 2]"

        val path = args[1]
        val rawJson1 = if (args.size > 2) args[2] else "true"
        val rawJson2 = if (args.size > 2) args[3] else "false"

        return try {
            val (argsFilter) = createFilter(true) { path.lowercase() }
            val (classFilter) = createFilter(false) { path.lowercase() }

            val currentValue = findConfigElements(argsFilter, classFilter, onlyValue = true).toString()
            val newValue = if (currentValue == "[$rawJson1]") rawJson2 else rawJson1

            setCommand(arrayOf("set", path, newValue))

        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Error while trying to toggle config element",
                "path" to path,
                "rawJson1" to rawJson1,
                "rawJson2" to rawJson2,
            )
            "§cError while trying to toggle config element"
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

        CoroutineSettings("copyToClipboard config search", 0.seconds).launchCoroutine {
            ClipboardUtils.copyToClipboardAsync(builder.toString())
        }
        return "§eCopied search result ($size) to clipboard."
    }

    // TODO: Use ConfigUtils.traverseConfig instead of reflection to find config elements
    private fun findConfigElements(
        configFilter: (String) -> Boolean,
        classFilter: (String) -> Boolean,
        onlyValue: Boolean = false,
    ): MutableList<String> {
        val list = mutableListOf<String>()

        val map = buildMap {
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

        for ((name, obj) in map) {
            if (name == "config.DISCORD") continue
            if (name == "config.GITHUB") continue

            // this is the old, unused storage area
            if (name.startsWith("config.hidden")) continue

            if (name == "config.storage.players") continue
            if (name == "playerSpecific.profiles") continue

            val description = if (obj != null) {
                val className = obj.getClassName()
                if (!classFilter(className)) continue
                val objectName = obj.getObjectName()
                if (obj !is Runnable &&
                    objectName.startsWith(className) &&
                    (
                        objectName.startsWith("at.hannibal2.skyhanni.config.features.") ||
                            objectName.startsWith("at.hannibal2.skyhanni.config.storage.Storage")
                        )
                ) {
                    "<category>"
                } else if (onlyValue) {
                    objectName
                } else {
                    "$className = $objectName"
                }
            } else "null"

            if (configFilter(name)) {
                if (onlyValue) {
                    list.add(description)
                } else {
                    list.add("$name $description")
                }
            }
        }
        return list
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
            description = "Searches or resets config elements §c(warning, dangerous!)"
            category = CommandCategory.DEVELOPER_DEBUG
            legacyCallbackArgs {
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
}
