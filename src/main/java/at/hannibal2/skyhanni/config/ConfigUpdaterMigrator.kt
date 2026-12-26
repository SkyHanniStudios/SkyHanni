package at.hannibal2.skyhanni.config

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.json.asIntOrNull
import at.hannibal2.skyhanni.utils.json.shDeepCopy
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive

object ConfigUpdaterMigrator {
    val logger = SkyHanniLogger("ConfigMigration")
    const val CONFIG_VERSION = 152
    fun JsonElement.at(chain: List<String>, init: Boolean): JsonElement? {
        if (chain.isEmpty()) return this
        if (this !is JsonObject) return null
        var obj = this[chain.first()]
        if (obj == null && init) {
            obj = JsonObject()
            this.add(chain.first(), obj)
        }
        return obj?.at(chain.drop(1), init)
    }

    @PrimaryFunction("onConfigFix")
    data class ConfigFixEvent(
        val old: JsonObject,
        val new: JsonObject,
        val oldVersion: Int,
        var movesPerformed: Int,
        val dynamicPrefix: Map<String, List<String>>,
    ) : SkyHanniEvent() {
        init {
            dynamicPrefix.entries
                .filter { it.value.isEmpty() }
                .forEach {
                    logger.log("Dynamic prefix ${it.key} does not resolve to anything.")
                }
        }

        fun transform(since: Int, path: String, transform: (JsonElement) -> JsonElement = { it }) {
            move(since, path, path, transform)
        }

        fun add(since: Int, path: String, value: () -> JsonElement) {
            if (since <= oldVersion) {
                logger.log("Skipping add of $value to $path ($since <= $oldVersion)")
                return
            }
            if (since > CONFIG_VERSION) {
                error("Illegal new version $since > $CONFIG_VERSION")
            }
            if (since > oldVersion + 1) {
                logger.log("Skipping add of $value to $path (will be done in another pass)")
                return
            }
            val np = path.split(".")
            if (np.first().startsWith("#")) {
                val realPrefixes = dynamicPrefix[np.first()]
                if (realPrefixes == null) {
                    logger.log("Could not resolve dynamic prefix $path")
                    return
                }
                for (realPrefix in realPrefixes) {
                    add(since, "$realPrefix.${path.substringAfter('.')}", value)
                }
                return
            }
            val newParentElement = new.at(np.dropLast(1), true)
            if (newParentElement !is JsonObject) {
                logger.log(
                    "Skipping add of $value to $path, since another element already inhabits that path",
                )
                return
            }
            newParentElement.add(np.last(), value())
            logger.log("Added element to $path")
            return
        }

        fun move(since: Int, fromPath: String, toPath: String, transform: (JsonElement) -> JsonElement = { it }) {
            if (listOf(fromPath, toPath).any { it.startsWith("feature") }) {
                ErrorManager.crashInDevEnv("Migration path should not start with 'features.'!")
            }
            if (since <= oldVersion) {
                logger.log("Skipping move from $fromPath to $toPath ($since <= $oldVersion)")
                return
            }
            if (since > CONFIG_VERSION) {
                ErrorManager.crashInDevEnv("Illegal new version $since > $CONFIG_VERSION")
            }
            if (since > oldVersion + 1) {
                logger.log("Skipping move from $fromPath to $toPath (will be done in another pass)")
                return
            }
            internalMove(since, fromPath, toPath, transform)
        }

        private fun internalMove(since: Int, fromPath: String, toPath: String, transform: (JsonElement) -> JsonElement) {
            val op = fromPath.split(".")
            val np = toPath.split(".")
            if (op.first().startsWith("#")) {
                require(np.first() == op.first())
                val realPrefixes = dynamicPrefix[op.first()]
                if (realPrefixes == null) {
                    logger.log("Could not resolve dynamic prefix $fromPath")
                    return
                }
                for (realPrefix in realPrefixes) {
                    move(
                        since,
                        "$realPrefix.${fromPath.substringAfter('.')}",
                        "$realPrefix.${toPath.substringAfter('.')}", transform,
                    )
                }
                return
            }
            val oldElem = old.at(op, false)
            if (oldElem == null) {
                logger.log("Skipping move from $fromPath to $toPath ($fromPath not present)")
                return
            }
            val newParentElement = new.at(np.dropLast(1), true)
            if (newParentElement !is JsonObject) {
                logger.log(
                    "Catastrophic: element at path $old could not be relocated to $new, " +
                        "since another element already inhabits that path",
                )
                return
            }
            movesPerformed++
            newParentElement.add(np.last(), transform(oldElem.shDeepCopy()))
            logger.log("Moved element from $fromPath to $toPath")
            val oldParentElement = old.at(op.dropLast(1), false)
            if (oldParentElement !is JsonObject) {
                logger.log("Warning: element at path $old could not be removed from its previous location")
                return
            }
            oldParentElement.remove(op.last())
        }

        fun remove(since: Int, oldPath: String, onRemove: (JsonElement) -> Unit = {}) {
            if (since <= oldVersion) {
                logger.log("Skipping removal of $oldPath ($since <= $oldVersion)")
                return
            }
            if (since > CONFIG_VERSION) {
                error("Illegal new version $since > $CONFIG_VERSION")
            }
            if (since > oldVersion + 1) {
                logger.log("Skipping removal of $oldPath (will be done in another pass)")
                return
            }

            val op = oldPath.split(".")
            if (op.first().startsWith("#")) {
                val realPrefixes = dynamicPrefix[op.first()]
                if (realPrefixes == null) {
                    logger.log("Could not resolve dynamic prefix $oldPath")
                    return
                }
                for (realPrefix in realPrefixes) {
                    remove(since, "$realPrefix.${oldPath.substringAfter('.')}") { onRemove(it) }
                }
                return
            }
            val oldElem = old.at(op, false)
            if (oldElem == null) {
                logger.log("Skipping removal of $oldPath ($oldPath not present)")
                return
            }
            val oldParentElement = old.at(op.dropLast(1), false)
            if (oldParentElement !is JsonObject) {
                logger.log("Warning: element at path $old could not be removed")
                return
            }
            oldParentElement.remove(op.last())
            onRemove(oldElem)
        }
    }

    private fun merge(originalObject: JsonObject, overrideObject: JsonObject): Int {
        var count = 0
        for ((key, value) in overrideObject.entrySet()) {
            val element = originalObject[key]
            if (element is JsonObject && value is JsonObject) {
                count += merge(element, value)
            } else {
                if (element != null) {
                    logger.log("Encountered destructive merge. Erasing $element in favour of $value.")
                    count++
                }
                originalObject.add(key, value)
            }
        }
        return count
    }

    private fun lastVersion(config: JsonObject): Int = (config["lastVersion"] as? JsonPrimitive)?.asIntOrNull ?: -1

    fun needsMigration(config: JsonObject): Boolean = lastVersion(config) < CONFIG_VERSION

    fun fixConfig(config: JsonObject): JsonObject {
        val lastVersion = lastVersion(config)
        if (lastVersion > CONFIG_VERSION) {
            logger.log("Attempted to downgrade config version")
            config.add("lastVersion", JsonPrimitive(CONFIG_VERSION))
            return config
        }
        if (lastVersion == CONFIG_VERSION) return config
        return (lastVersion until CONFIG_VERSION).fold(config) { accumulator, i ->
            logger.log("Starting config transformation from $i to ${i + 1}")
            val storage = accumulator["storage"]?.asJsonObject
            val dynamicPrefix: Map<String, List<String>> = mapOf(
                "#profile" to (
                    storage?.get("players")?.asJsonObject?.entrySet()
                        ?.flatMap { player ->
                            player.value.asJsonObject["profiles"]?.asJsonObject?.entrySet()?.map {
                                "storage.players.${player.key}.profiles.${it.key}"
                            }.orEmpty()
                        }.orEmpty()
                    ),
                "#player" to (
                    storage?.get("players")?.asJsonObject?.entrySet()?.map { "storage.players.${it.key}" }.orEmpty()
                    ),
            )
            val migration = ConfigFixEvent(
                accumulator,
                JsonObject().also {
                    it.add("lastVersion", JsonPrimitive(i + 1))
                },
                i, 0, dynamicPrefix,
            ).also { it.post() }
            logger.log("Transformations scheduled: ${migration.new}")
            val mergesPerformed = merge(migration.old, migration.new)
            logger.log("Migration done with $mergesPerformed merges and ${migration.movesPerformed} moves performed")
            migration.old
        }.also {
            logger.log("Final config: $it")
        }
    }
}
