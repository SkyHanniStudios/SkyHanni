package at.hannibal2.skyhanni.config

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator.at
import at.hannibal2.skyhanni.data.NotificationManager
import at.hannibal2.skyhanni.data.SkyHanniNotification
import at.hannibal2.skyhanni.data.jsonobjects.repo.EnforcedConfigValuesJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.EnforcedValue
import at.hannibal2.skyhanni.data.jsonobjects.repo.EnforcedValueData
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.json.Shimmy
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlin.time.Duration.Companion.INFINITE

@SkyHanniModule
object EnforcedConfigValues {

    private var enforcedConfigValuesData: List<EnforcedValueData> = emptyList()
    private var hasSentPSAsOnce = false

    val userValues: MutableMap<String, JsonElement>
        get() = SkyHanniMod.enforcedUserValuesStorage.userValues

    private val config: Any
        get() = SkyHanniMod.feature

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        val json = event.getConstant<EnforcedConfigValuesJson>("misc/EnforcedConfigValues").enforcedConfigValues
        // The repo reloads from a coroutine, but property observers expect the client thread
        DelayedRun.runOrNextTick("EnforcedConfigValues.onRepoReload") {
            if (!updateData(json)) return@runOrNextTick
            hasSentPSAsOnce = false
            // We have to recreate the whole config when a value changes
            // so that the option is blocked off inside the config
            SkyHanniMod.configManager.recreateConfig()
            trySendPSAs()
        }
    }

    internal fun updateData(data: List<EnforcedValueData>): Boolean {
        val oldEnforcedValues = enforcedConfigValuesData

        enforcedConfigValuesData = data
            .filter { (val minimumAffectedVersion, val affectedVersion) ->
                SkyHanniMod.modVersion <= affectedVersion &&
                    (minimumAffectedVersion?.let { minVersion -> SkyHanniMod.modVersion >= minVersion } ?: true)
            }.filter {
                it.affectedMinecraftVersions?.contains(PlatformUtils.MC_VERSION) ?: true
            }

        val enforcedValues = enforcedConfigValuesData.flatMap { it.enforcedValues }

        restoreExpiredEnforcedValues(enforcedValues.map { it.path }.toSet())
        enforceOntoConfig(enforcedValues)
        return oldEnforcedValues != enforcedConfigValuesData
    }

    /**
     * Writes the backed up user values into a config that is about to be migrated, so that migrations move,
     * transform or remove the user's own settings instead of the enforced ones. Paths the repo still enforces
     * are enforced and backed up again on the next repo reload.
     *
     * Returns the restored paths. Call [dropBackups] with them once the migrated config is saved.
     */
    internal fun restoreBeforeMigration(json: JsonObject): Set<String> {
        if (!ConfigUpdaterMigrator.needsMigration(json)) return emptySet()
        val restored = mutableSetOf<String>()
        for ([path, value] in userValues) {
            val keys = path.split(".")
            val parent = json.at(keys.dropLast(1), false) as? JsonObject ?: continue
            if (!parent.has(keys.last())) continue
            parent.add(keys.last(), value.deepCopy())
            restored.add(path)
        }
        return restored
    }

    internal fun dropBackups(paths: Set<String>) {
        if (paths.isEmpty()) return
        userValues.keys.removeAll(paths)
        SkyHanniMod.configManager.saveConfig(ENFORCED_USER_VALUES, "restored before config migration", now = true)
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onWorldChange() {
        trySendPSAs()
    }

    private fun trySendPSAs() {
        if (hasSentPSAsOnce || !SkyBlockUtils.onHypixel) return
        hasSentPSAsOnce = true
        sendPSAs()
    }

    private fun sendPSAs() {
        val notifications = enforcedConfigValuesData.mapNotNull { it.notificationPSA }
        for (notification in notifications) {
            if (notification.isNotEmpty()) {
                NotificationManager.queueNotification(SkyHanniNotification(notification, INFINITE, true))
            }
        }
        val chat = enforcedConfigValuesData.flatMap { it.chatPSA.orEmpty() }
        if (chat.isNotEmpty()) {
            var shouldPrefix = true
            for (line in chat) {
                ChatUtils.chat(line, prefix = shouldPrefix)
                shouldPrefix = false
            }
        }
    }

    private fun enforceOntoConfig(enforcedValues: List<EnforcedValue>) {
        var dirtyUserValues = false
        for ((path, value, persist) in enforcedValues) {
            val shimmy = Shimmy(config, path.split(".")) ?: run {
                SkyHanniMod.logger.warn("Could not create shimmy for path $path")
                continue
            }

            val currentValue = shimmy.getJson().deepCopy()

            if (currentValue != value && !trySet(shimmy, path, value)) continue

            if (persist) {
                // The enforced value is now permanent, so an older backup must not come back
                if (userValues.remove(path) != null) dirtyUserValues = true
            } else if (path !in userValues) {
                userValues[path] = currentValue
                dirtyUserValues = true
            }
        }

        if (dirtyUserValues) saveUserValues("enforced values")
    }

    private fun restoreExpiredEnforcedValues(currentEnforcedPaths: Set<String>) {
        // If there is a user value that is not currently enforced, we should restore it to the config and remove it from the user values.
        val pathsToRestore = userValues.keys
            .filter { it !in currentEnforcedPaths }

        var dirtyUserValues = false
        for (path in pathsToRestore) {
            val previousValue = userValues[path] ?: continue

            val shimmy = Shimmy(config, path.split(".")) ?: run {
                // The option is gone. Keeping the value could apply it to a later option that reuses the path
                SkyHanniMod.logger.warn("Dropping backup $previousValue of missing path $path")
                userValues.remove(path)
                dirtyUserValues = true
                continue
            }
            // A failed restore keeps the backup, so it is tried again on the next reload
            if (!trySet(shimmy, path, previousValue)) continue
            userValues.remove(path)
            dirtyUserValues = true
        }

        if (dirtyUserValues) saveUserValues("restored enforced values")
    }

    /** Writes [value], putting the old value back if the write fails or leaves a null behind. */
    private fun trySet(shimmy: Shimmy, path: String, value: JsonElement): Boolean {
        val oldValue = shimmy.getJson().deepCopy()
        try {
            shimmy.setJson(value)
            // Gson can turn an invalid value (e.g. an unknown enum name) into null without throwing
            check(oldValue.containsNull() || !shimmy.getJson().containsNull()) { "Value was read back as null" }
            return true
        } catch (e: Exception) {
            var reverted = true
            try {
                shimmy.setJson(oldValue)
            } catch (revertError: Exception) {
                reverted = false
                e.addSuppressed(revertError)
                if (userValues.putIfAbsent(path, oldValue) == null) saveUserValues("backup after failed write")
            }
            if (!reverted) {
                ErrorManager.logErrorWithData(
                    e,
                    "Could not restore your setting for $path",
                    "path" to path,
                    "newValue" to value,
                    "oldValue" to oldValue,
                )
            } else {
                SkyHanniMod.logger.warn("Could not set config option $path to $value: ${e.message}")
            }
            return false
        }
    }

    private fun JsonElement.containsNull(): Boolean = when {
        isJsonNull -> true
        isJsonArray -> asJsonArray.any { it.containsNull() }
        isJsonObject -> asJsonObject.entrySet().any { it.value.containsNull() }
        else -> false
    }

    private fun saveUserValues(reason: String) {
        SkyHanniMod.configManager.saveConfig(ENFORCED_USER_VALUES, reason)
    }

    fun isBlockedFromEditing(optionPath: String): String? {
        val firstEnforcedValue = enforcedConfigValuesData.firstOrNull { enforcedValueData ->
            enforcedValueData.enforcedValues.any { it.path == optionPath }
        } ?: return null

        return firstEnforcedValue.extraMessage.orEmpty()
    }
}
