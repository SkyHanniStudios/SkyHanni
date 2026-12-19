package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.core.config.Position
import com.google.gson.annotations.Expose
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class DebugConfig {
    @Expose
    @ConfigOption(name = "Enable Debug", desc = "Enable Test logic")
    @ConfigEditorBoolean
    var enabled: Boolean = false

    @Expose
    @ConfigOption(
        name = "Command Logging",
        desc = "Logs stack trace information into the console when a command gets sent to Hypixel. (by any mod or the player)",
    )
    @ConfigEditorBoolean
    var commandLogs: Boolean = false

    @Expose
    @ConfigOption(
        name = "Mod Menu Log",
        desc = "Enable debug messages when the currently opened GUI changes, with the path to the gui class. " +
            "Useful for adding more mods to quick mod menu switch.",
    )
    @ConfigEditorBoolean
    var modMenuLog: Boolean = false

    @Expose
    @ConfigOption(
        name = "ApiUtils Never Silent",
        desc = "Forces ApiUtils' `silentError` to always be false, so that errors always debug to ErrorManager.",
    )
    @ConfigEditorBoolean
    var apiUtilsNeverSilent: Boolean = false

    @Expose
    @ConfigOption(name = "Copy Internal Name", desc = "Copies the internal name of an item on key press in the clipboard.")
    @ConfigEditorKeyMapping
    var copyInternalName = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(
        name = "Copy Cosmetics Skull Data",
        desc = "Copies the cosmetic data for skins with different variants but no animations."
    )
    @ConfigEditorKeyMapping
    var copyCosmeticsSkullData = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(name = "Copy Item Data", desc = "Copies item NBT data on key press in a GUI to clipboard.")
    @ConfigEditorKeyMapping
    var copyItemData = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(name = "Copy Compressed Item Data", desc = "Copies compressed item NBT data on key press in a GUI to clipboard.")
    @ConfigEditorKeyMapping
    var copyItemDataCompressed = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(
        name = "Copy RNG Meter",
        desc = "Copies internal names and maxed XP needed from RNG meter inventories as json to clipboard.",
    )
    @ConfigEditorBoolean
    var copyRngMeter: Boolean = false

    @Expose
    @ConfigOption(name = "Copy Bestiary Data", desc = "Copies the bestiary data from the inventory as json to clipboard.")
    @ConfigEditorBoolean
    var copyBestiaryData: Boolean = false

    @Expose
    @ConfigOption(name = "Copy Sack Items", desc = "Copies sacks items from the inventory as json to clipboard.")
    @ConfigEditorBoolean
    var copySacksItems: Boolean = false

    @Expose
    @ConfigOption(
        name = "Highlight Missing Repo Items",
        desc = "Highlights each item in the current inventory that is not in your current NEU repo.",
    )
    @ConfigEditorBoolean
    var highlightMissingRepo: Boolean = false

    @Expose
    @ConfigOption(
        name = "Log Repo Errors",
        desc = "Log errors that occur while reloading/fetching any AbstractRepoManager",
    )
    @ConfigEditorBoolean
    var logRepoErrors: Boolean = false

    @Expose
    @ConfigOption(
        name = "Print Missing Bazaar Items",
        desc = "Print unknown Bazaar items to the console.",
    )
    @ConfigEditorBoolean
    var printMissingBazaarItems: Boolean = false

    @Expose
    @ConfigOption(
        name = "SkyHanni Event Counter",
        desc = "Count once per second how many SkyHanni events get triggered, show the total amount in console output.",
    )
    @ConfigEditorBoolean
    var eventCounter: Boolean = false

    @Expose
    @ConfigOption(
        name = "Bypass Advanced Tab List",
        desc = "The Advanced Player Tab list is disabled while pressing this hotkey.",
    )
    @ConfigEditorKeyMapping
    var bypassAdvancedPlayerTabList = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(name = "Ore Event Messages", desc = "Shows debug messages every time the Ore Event happens.")
    @ConfigEditorBoolean
    var oreEventMessages: Boolean = false

    @Expose
    @ConfigOption(name = "Powder Messages", desc = "Shows debug messages every time Hotm Powder changes.")
    @ConfigEditorBoolean
    var powderMessages: Boolean = false

    @Expose
    @ConfigOption(name = "Moonglade Beacon", desc = "Add more debug information to the beacon solver.")
    @ConfigEditorBoolean
    var moongladeBeacon: Boolean = false

    @Expose
    @ConfigOption(name = "Addons Debug", desc = "Enable extra Superpairs Addons debug info.")
    @ConfigEditorBoolean
    var addonsDebug: Boolean = false

    @Expose
    @ConfigLink(owner = DebugConfig::class, field = "addonsDebug")
    val addonsDebugPosition: Position = Position(300, 300)

    @Expose
    @ConfigOption(name = "Remaining Kills Debug", desc = "Enables Extra Debug messages for Remaining Slayer Kills.")
    @ConfigEditorBoolean
    var remainingKillsDebug: Boolean = false

    @Expose
    @ConfigOption(name = "Track Sound", desc = "")
    @Accordion
    val trackSound: TrackCommandConfig = TrackCommandConfig()

    @Expose
    @ConfigOption(name = "Track Particle", desc = "")
    @Accordion
    val trackParticle: TrackCommandConfig = TrackCommandConfig()
}
