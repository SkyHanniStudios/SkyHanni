package at.hannibal2.skyhanni.features.gui

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.StringFileHandler

// This feature has been removed from SkyHanni,
// this just saves the old config to a file so the dedicated Custom Scoreboard mod can read it and migrate it to its own config.
@SkyHanniModule
object CustomScoreboard {
    private val legacyFile by lazy {
        StringFileHandler(
            SkyHanniMod.configDir.resolve("legacy-custom-scoreboard.json")
        )
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.remove(150, "gui.customScoreboard") { element ->
            val jsonString = ConfigManager.gson.toJson(element)
            legacyFile.save(jsonString)
        }
    }
}
