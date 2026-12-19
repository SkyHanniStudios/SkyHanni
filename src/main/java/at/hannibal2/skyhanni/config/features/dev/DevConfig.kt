package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.utils.ConfigUtils.asStructuredText
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.Config
import io.github.notenoughupdates.moulconfig.annotations.Category
import io.github.notenoughupdates.moulconfig.common.text.StructuredText

class DevConfig : Config() {

    override fun saveNow() {
        SkyHanniMod.configManager.saveConfig(ConfigFileType.DEV, "dev-config-close")
    }

    override fun getTitle(): StructuredText = "SkyHanni Developer Settings".asStructuredText()

    @Expose
    @Category(name = "Main Debug Toggles", desc = "Disable major SkyHanni backend systems.")
    val mainToggles: MainTogglesConfig = MainTogglesConfig()

    @Expose
    @Category(name = "Show Information", desc = "Show additional debug information in game.")
    val infoToggles: DebugInfoConfig = DebugInfoConfig()

    @Expose
    @Category(name = "Simulate Behaviour", desc = "Override normal game, event, or repository behaviour.")
    val simulation: DevSimulationConfig = DevSimulationConfig()

    @Expose
    @Category(name = "Tools and Tests", desc = "Developer tools, diagnostics, and test settings.")
    val tools: DevToolsConfig = DevToolsConfig()
}
