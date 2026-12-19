package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.NoConfigLink
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.config.features.dev.minecraftconsole.MinecraftConsoleConfig
import com.google.gson.annotations.Expose
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class DevToolsConfig {

    @Expose
    @ConfigOption(name = "Debug and Test Controls", desc = "")
    @Accordion
    val debug: DebugConfig = DebugConfig()

    @Expose
    @ConfigOption(name = "Debug Mob", desc = "Every debug related to the mob system.")
    @Accordion
    val mobDebug: DebugMobConfig = DebugMobConfig()

    @Expose
    @ConfigOption(name = "Minecraft Console", desc = "Minecraft console settings.")
    @Accordion
    val minecraftConsoles: MinecraftConsoleConfig = MinecraftConsoleConfig()

    @Expose
    @ConfigOption(name = "Developer Tools", desc = "Tooling for developers.")
    @Accordion
    val devTool: DevToolConfig = DevToolConfig()

    @Expose
    @ConfigOption(name = "Parkour Waypoints", desc = "")
    @Accordion
    val waypoint: WaypointsConfig = WaypointsConfig()

    @Expose
    @ConfigOption(name = "Contributor Settings", desc = "")
    @Accordion
    val contributor: ContributorConfig = ContributorConfig()

    @Expose
    @ConfigOption(name = "Log Expiry Time", desc = "Deletes your SkyHanni logs after this time period in days.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 30f, minStep = 1f)
    var logExpiryTime: Int = 14

    @Expose
    @ConfigOption(name = "Backup Expiry Time", desc = "Deletes your backups of SkyHanni configs after this time period in days.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 30f, minStep = 1f)
    var configBackupExpiryTime: Int = 7

    @Expose
    @ConfigOption(
        name = "Chat History Length",
        desc = "The number of messages to keep in memory for §e/shchathistory§r.\n" +
            "§cExcessively high values may cause memory allocation issues.",
    )
    @ConfigEditorSlider(minValue = 100f, maxValue = 5000f, minStep = 10f)
    var chatHistoryLength: Int = 100

    @Expose
    @ConfigOption(name = "Slot Number", desc = "Show slot number in inventory while pressing this key.")
    @ConfigEditorKeyMapping
    var showSlotNumberKey = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(
        name = "World Edit",
        desc = "Use wood axe or command /shworldedit to render a box, similar like the WorldEdit plugin.",
    )
    @ConfigEditorBoolean
    var worldEdit: Boolean = false

    @Expose
    @NoConfigLink
    val debugPos: Position = Position(10, 10)

}
