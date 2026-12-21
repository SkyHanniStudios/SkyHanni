package at.hannibal2.skyhanni.config

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.config.core.config.PositionList
import at.hannibal2.skyhanni.config.storage.AchievementStorage
import at.hannibal2.skyhanni.config.storage.CustomTodosStorage
import at.hannibal2.skyhanni.config.storage.OrderedWaypointsRoutes
import at.hannibal2.skyhanni.config.storage.SeenContributorStorage
import at.hannibal2.skyhanni.config.storage.SpecificSeaCreatureStorage
import at.hannibal2.skyhanni.data.HypixelData
import at.hannibal2.skyhanni.data.PetDataStorage
import at.hannibal2.skyhanni.data.jsonobjects.local.FriendsJson
import at.hannibal2.skyhanni.data.jsonobjects.local.JacobContestsJson
import at.hannibal2.skyhanni.data.jsonobjects.local.KnownFeaturesJson
import at.hannibal2.skyhanni.data.jsonobjects.local.VisualWordsJson
import at.hannibal2.skyhanni.features.misc.update.UpdateManager
import at.hannibal2.skyhanni.features.pets.PetDisplayConfigGuiManager
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.ReflectionUtils.makeAccessible
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.StringFileHandler
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.json.BaseGsonBuilder
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.gui.GuiOptionEditor
import io.github.notenoughupdates.moulconfig.processor.BuiltinMoulConfigGuis
import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption
import io.github.notenoughupdates.moulconfig.processor.ProcessedOptionImpl
import java.io.File
import java.io.IOException
import java.lang.reflect.Field
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KMutableProperty0
import kotlin.time.Duration.Companion.days

class ConfigManager {
    companion object {
        val gson: Gson = BaseGsonBuilder.gson().create()
    }

    private val logger = SkyHanniLogger("config_manager")

    private val jsonHolder: Map<ConfigFileType, Any> = enumMapOf()

    lateinit var processor: BlockingMoulConfigProcessor
    private var disableSaving = false
    private val pendingSaves = ConcurrentHashMap<ConfigFileType, String>()

    private fun setConfigHolder(type: ConfigFileType, value: Any) {
        require(value.javaClass == type.clazz)
        @Suppress("UNCHECKED_CAST")
        (type.property as KMutableProperty0<Any>).set(value)
        (jsonHolder as MutableMap<ConfigFileType, Any>)[type] = value
    }

    fun firstLoad() {
        if (jsonHolder.isNotEmpty()) {
            logger.log("Loading config despite config being already loaded?")
        }
        SkyHanniMod.configDir.mkdirs()
        // TODO: Remove in 10.0.0
        copyLegacyConfigFiles()

        for (fileType in ConfigFileType.entries) {
            val clazzInstance = fileType.clazz.getDeclaredConstructor().newInstance()
            setConfigHolder(fileType, firstLoadFile(fileType.file, fileType, clazzInstance))
        }

        recreateConfig()

        try {
            findPositionLinks()
        } catch (e: Exception) {
            ErrorManager.crashInDevEnv("Couldn't load config links") { e }
        }

        deleteOldBackups()
    }

    /**
     * Copies missing config files from config/skyhanni relative to the working directory, if that is not
     * [SkyHanniMod.configDir]. Copied, not moved, since instances can share a working directory.
     */
    private fun copyLegacyConfigFiles() {
        val marker = SkyHanniMod.dataDir.resolve("legacy_config_copied")
        if (marker.exists()) return
        val legacyDirectory = File("config/skyhanni")
        if (!legacyDirectory.resolve("${ConfigFileType.FEATURES.fileName}.json").isFile) return
        val sameDirectory = runCatching {
            legacyDirectory.canonicalFile == SkyHanniMod.configDir.canonicalFile
        }.getOrElse { e ->
            logger.logError("Could not compare ${legacyDirectory.absolutePath} with the config directory", e)
            return
        }
        if (sameDirectory) return

        var failed = false
        for (fileType in ConfigFileType.entries) {
            val legacyFile = legacyDirectory.resolve("${fileType.fileName}.json")
            if (!legacyFile.isFile || fileType.file.exists()) continue
            runCatching {
                legacyFile.copyTo(fileType.file)
            }.onSuccess {
                logger.log("Copied legacy ${fileType.fileName} from ${legacyFile.absolutePath}")
            }.onFailure { e ->
                logger.logError("Could not copy legacy ${fileType.fileName} from ${legacyFile.absolutePath}", e)
                failed = true
            }
        }
        if (failed) return
        // Without it, deleting the config later would bring the legacy one back.
        runCatching {
            marker.parentFile?.mkdirs()
            marker.createNewFile()
        }.onFailure { e ->
            logger.logError("Could not create ${marker.absolutePath}", e)
        }
    }

    private fun deleteOldBackups() {
        val file = SkyHanniMod.configDir.resolve("backup")
        OSUtils.deleteExpiredFiles(file, SkyHanniMod.feature.dev.configBackupExpiryTime.days)
    }

    private fun findPositionLinks() {
        var missingConfigLink = false

        ConfigUtils.traverseConfig(SkyHanniMod.feature) { owner, field, _ ->
            if (field.type != Position::class.java &&
                field.type != PositionList::class.java
            ) {
                return@traverseConfig
            }

            val configLink = field.getAnnotation(ConfigLink::class.java)
            if (configLink == null) {
                if (PlatformUtils.isDevEnvironment) {
                    var name = "${field.declaringClass.name}.${field.name}"
                    name = name.replace("at.hannibal2.skyhanni.config.", "")
                    val hasExplanatoryAnnotation = field.getAnnotation(NoConfigLink::class.java) != null
                    if (!hasExplanatoryAnnotation) {
                        println("WEE WOO WEE WOO HIER FEHLT EIN @CONFIGLINK: $name")
                        missingConfigLink = true
                    }
                }
                return@traverseConfig
            }

            val value = field.get(owner) ?: return@traverseConfig
            when (value) {
                is Position -> value.setLink(configLink)
                is PositionList -> value.setLink(configLink)
            }
        }
        if (missingConfigLink) {
            println("")
            println(
                "This crash is here to remind you to fix the missing " +
                    "@ConfigLink annotation over your new config position config element.",
            )
            println("")
            println("Steps to fix:")
            println("1. Search for `WEE WOO WEE WOO` in the console output.")
            println("2. Either add the Config Link.")
            println("3. Or add the @NoConfigLink annotation to the field.")
            println("")
            PlatformUtils.shutdownMinecraft("Missing Config Link")
        }
    }

    private fun firstLoadFile(file: File?, fileType: ConfigFileType, defaultValue: Any): Any {
        val fileName = fileType.fileName
        logger.log("Trying to load $fileName from $file")
        var output: Any? = defaultValue

        if (file!!.exists()) {
            try {
                val text = StringFileHandler(file).load()
                val lenientGson = BaseGsonBuilder.lenientGson().create()
                logger.log("load-$fileName-now")

                output = if (fileType == ConfigFileType.FEATURES) {
                    val jsonObject = lenientGson.fromJson(text, JsonObject::class.java)
                    val newJsonObject = ConfigUpdaterMigrator.fixConfig(jsonObject)
                    fillMissingFromDefaults(defaultValue, newJsonObject, lenientGson)
                    val run = { lenientGson.fromJson(newJsonObject, defaultValue.javaClass) }
                    if (PlatformUtils.isDevEnvironment) {
                        try {
                            run()
                        } catch (e: Throwable) {
                            logger.logError("Failed to read $fileName from $file", e)
                            PlatformUtils.shutdownMinecraft(
                                "Config is corrupt inside development environment. " +
                                    "Maybe you forgot to implement a config migration, or the migration failed. " +
                                    "Cause: ${e.message}",
                            )
                        }
                    } else {
                        run()
                    }
                } else {
                    lenientGson.fromJson(text, defaultValue.javaClass)
                }

                logger.log("Loaded $fileName from file")
            } catch (e: Exception) {
                val backupFile = file.resolveSibling("$fileName-${SimpleTimeMark.now().toMillis()}-backup.json")
                logger.logError(
                    "Exception while reading $file. Will load blank $fileName and save backup to $backupFile",
                    e,
                )
                try {
                    file.copyTo(backupFile)
                } catch (e: Exception) {
                    logger.logError("Could not create backup for $fileName file", e)
                }
            }
        }
        if (output == null) {
            logger.log("Setting $fileName to be blank as it was null. It will be saved once something is written to it")
            output = defaultValue
        }

        return output
    }

    private fun fillMissingFromDefaults(defaults: Any, json: JsonObject, gson: Gson) {
        val fields = generateSequence<Class<*>>(defaults.javaClass) { it.superclass }.flatMap { it.declaredFields.asSequence() }
        for (field in fields.filter { it.isAnnotationPresent(Expose::class.java) }) {
            val value = field.makeAccessible().get(defaults) ?: continue
            val name = field.getAnnotation(SerializedName::class.java)?.value ?: field.name
            when (val existing = json[name]) {
                null -> json.add(name, gson.toJsonTree(value, field.genericType))
                is JsonObject if value.javaClass.name.startsWith("at.hannibal2.skyhanni.config.") ->
                    fillMissingFromDefaults(value, existing, gson)
            }
        }
    }

    fun saveConfig(fileType: ConfigFileType, reason: String, now: Boolean = false) {
        if (now) {
            pendingSaves.remove(fileType)
            writeConfig(fileType, reason)
        } else {
            pendingSaves[fileType] = reason
        }
    }

    fun savePendingConfigs() {
        for (fileType in ConfigFileType.entries) {
            pendingSaves.remove(fileType)?.let { writeConfig(fileType, it) }
        }
    }

    @Synchronized
    private fun writeConfig(fileType: ConfigFileType, reason: String) {
        val data = jsonHolder[fileType] ?: error("Could not find json object for $fileType")
        val json = lazy { gson.toJson(data) }
        try {
            saveFile(fileType.file, fileType.fileName, data, json, reason)
            saveFile(fileType.backupFile, fileType.fileName, data, json, reason)
        } catch (e: ConcurrentModificationException) {
            logger.log("Config changed while saving ${fileType.fileName}, retrying later: ${e.message}")
            pendingSaves.putIfAbsent(fileType, reason)
        }
    }

    private fun saveFile(file: File, fileName: String, data: Any, json: Lazy<String>, reason: String) {
        if (disableSaving) return
        if (HypixelData.hypixelAlpha && !PlatformUtils.isDevEnvironment) return
        logger.log("saveConfig: $reason")
        try {
            logger.log("Saving $fileName file")
            file.parentFile.mkdirs()
            StringFileHandler(file).save(json.value)
            logger.log("Saved $fileName file successfully")
        } catch (e: ClassCastException) {
            ErrorManager.logErrorWithData(
                e,
                "Could not save $fileName file to $file",
                "file" to file,
                "data" to data,
                "dataClass" to data.javaClass,
                "fileName" to fileName,
            )
        } catch (e: IOException) {
            logger.logError("Could not save $fileName file to $file", e)
        }
    }

    fun disableSaving() {
        disableSaving = true
    }

    /**
     * Rebuilds the MoulConfig editor and processor only. Config objects (SkyHanniMod.feature and
     * all nested objects) are not recreated here; they are created once in firstLoad() and remain
     * the same instances for the entire session.
     */
    fun recreateConfig() {
        ConfigGuiManager.editor = null
        PetDisplayConfigGuiManager.invalidate()
        ConfigUtils.clearEditorCache()
        val features = SkyHanniMod.feature
        processor = BlockingMoulConfigProcessor()
        BuiltinMoulConfigGuis.addProcessors(processor)
        UpdateManager.injectConfigProcessor(processor)
        KeyboardManager.injectConfigProcessor(processor)
        val driver = ConfigProcessorDriver(processor)
        driver.warnForPrivateFields = false
        driver.processConfig(features)
    }
}

private fun getBackupFile(file: File): File {
    val parent = file.parentFile
    val fileName = file.nameWithoutExtension
    val now = LocalDate.now()
    val year = now.format(DateTimeFormatter.ofPattern("yyyy"))
    val month = now.format(DateTimeFormatter.ofPattern("MM"))
    val day = now.format(DateTimeFormatter.ofPattern("dd"))

    val directory = File(parent, "backup/$year/$month")

    return File(directory, "$year-$month-$day-${SkyHanniMod.VERSION}-$fileName.json")
}

enum class ConfigFileType(val fileName: String, val clazz: Class<*>, val property: KMutableProperty0<*>) {
    FEATURES("config", SkyHanniConfig::class.java, SkyHanniMod::feature),
    SACKS("sacks", SackData::class.java, SkyHanniMod::sackData),
    FRIENDS("friends", FriendsJson::class.java, SkyHanniMod::friendsData),
    KNOWN_FEATURES("known_features", KnownFeaturesJson::class.java, SkyHanniMod::knownFeaturesData),
    JACOB_CONTESTS("jacob_contests", JacobContestsJson::class.java, SkyHanniMod::jacobContestsData),
    VISUAL_WORDS("visual_words", VisualWordsJson::class.java, SkyHanniMod::visualWordsData),
    PETS("pets", PetDataStorage::class.java, SkyHanniMod::petData),
    STORAGE("storage", StorageData::class.java, SkyHanniMod::storageData),
    ROUTES("routes", OrderedWaypointsRoutes::class.java, SkyHanniMod::orderedWaypointsRoutesData),
    CUSTOM_TODOS("custom_todos", CustomTodosStorage::class.java, SkyHanniMod::customTodos),
    SEA_CREATURES("sea_creature_settings", SpecificSeaCreatureStorage::class.java, SkyHanniMod::seaCreatureStorage),
    ACHIEVEMENTS("achievements", AchievementStorage::class.java, SkyHanniMod::achievementStorage),
    SEEN_CONTRIBUTORS("seen_contributors", SeenContributorStorage::class.java, SkyHanniMod::seenContributorStorage),
    ;

    val file: File by lazy { SkyHanniMod.configDir.resolve("$fileName.json") }
    val backupFile get() = getBackupFile(file)
}

class BlockingMoulConfigProcessor : MoulConfigProcessor<SkyHanniConfig>(SkyHanniMod.feature) {
    override fun createOptionGui(
        processedOption: ProcessedOption,
        field: Field,
        option: ConfigOption,
    ): GuiOptionEditor? {
        val default = super.createOptionGui(processedOption, field, option) ?: return null
        if (processedOption !is ProcessedOptionImpl) return default
        var extraPath = ""
        val categoryParent = processedOption.category.parentCategoryId
        if (categoryParent != null) {
            extraPath = categoryParent.split(".").last() + "."
        }
        extraPath += processedOption.getPath()
        EnforcedConfigValues.isBlockedFromEditing(extraPath)?.let { extraMessage ->
            return GuiOptionEditorBlocked(default, extraMessage)
        }

        if (!PlatformUtils.isDevEnvironment) {
            if (field.isAnnotationPresent(OnlyDevEnv::class.java)) {
                return GuiOptionEditorHidden(default)
            }
        }

        return default
    }
}
