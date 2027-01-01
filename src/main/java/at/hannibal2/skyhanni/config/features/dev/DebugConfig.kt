package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.data.ElectionCandidate
import at.hannibal2.skyhanni.features.misc.update.SkyHanniUpdateSource
import com.google.gson.annotations.Expose
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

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
    @ConfigOption(name = "Show Internal Name", desc = "Show internal names in item lore.")
    @ConfigEditorBoolean
    var showInternalName: Boolean = false

    @Expose
    @ConfigOption(name = "Show Empty Internal Names", desc = "Shows internal name even for items with none.")
    @ConfigEditorBoolean
    var showEmptyNames: Boolean = false

    @Expose
    @ConfigOption(name = "Show Item Rarity", desc = "Show item rarities in item lore.")
    @ConfigEditorBoolean
    var showItemRarity: Boolean = false

    @Expose
    @ConfigOption(name = "Show Item Category", desc = "Show item categories in item lore.")
    @ConfigEditorBoolean
    var showItemCategory: Boolean = false

    @Expose
    @ConfigOption(name = "Show Item Name", desc = "Show the SkyHanni item name for an item.")
    @ConfigEditorBoolean
    var showItemName: Boolean = false

    @Expose
    @ConfigOption(name = "Copy Internal Name", desc = "Copies the internal name of an item on key press in the clipboard.")
    @ConfigEditorKeyMapping
    var copyInternalName = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(name = "Copy Sub-Location", desc = "Copies the current SkyBlock sub-location to the clipboard.")
    @ConfigEditorKeyMapping
    var copySubLocation = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(
        name = "Copy Cosmetics Skull Data",
        desc = "Copies the cosmetic data for skins with different variants but no animations."
    )
    @ConfigEditorKeyMapping
    var copyCosmeticsSkullData = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(name = "Show NPC Price", desc = "Show NPC price in item lore.")
    @ConfigEditorBoolean
    var showNpcPrice: Boolean = false

    @Expose
    @ConfigOption(name = "Show Base Values", desc = "Show item base values in item lore.")
    @ConfigEditorBoolean
    var showBaseValues: Boolean = false

    @Expose
    @ConfigOption(name = "Show Craft Price", desc = "Show craft price in item lore.")
    @ConfigEditorBoolean
    var showCraftPrice: Boolean = false

    @Expose
    @ConfigOption(name = "Show BZ Price", desc = "Show BZ price in item lore.")
    @ConfigEditorBoolean
    var showBZPrice: Boolean = false

    @Expose
    @ConfigOption(name = "Show Bin Price", desc = "Show Bin price in item lore.")
    @ConfigEditorBoolean
    var showBinPrice: Boolean = false

    @Expose
    @ConfigOption(name = "Show Item UUID", desc = "Show the Unique Identifier of items in the lore.")
    @ConfigEditorBoolean
    var showItemUuid: Boolean = false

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
        name = "Load Repos From Disk",
        desc = "Load the SkyHanni and NEU repo from the folders .minecraft/skyhanni/shrepo and .minecraft/skyhanni/neurepo " +
            "instead of the downloaded tar.gz. Edit the files, then run /shreloadlocalrepo or /neureloadrepo.\n" +
            "§cEvery new tar.gz overwrites the folder: auto update, /shupdaterepo, /neuresetrepo and the backup repo.",
    )
    @ConfigEditorBoolean
    var loadRepoFromDisk: Boolean = false

    @Expose
    @ConfigOption(
        name = "Print Missing Bazaar Items",
        desc = "Print unknown Bazaar items to the console.",
    )
    @ConfigEditorBoolean
    var printMissingBazaarItems: Boolean = false

    @Expose
    @ConfigOption(
        name = "Update Source",
        desc = "Source to use to check for updates.\n" +
            "§cDo not change this unless you know what you are doing!"
    )
    @ConfigEditorDropdown
    val updateSource: Property<SkyHanniUpdateSource> = Property.of(SkyHanniUpdateSource.MODRINTH)

    @Expose
    @ConfigOption(
        name = "Always Outdated",
        desc = "When checking for updates, act like you are always outdated.",
    )
    @ConfigEditorBoolean
    var alwaysOutdated: Boolean = false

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
    @ConfigOption(name = "Assume Mayor", desc = "Select a mayor to assume.")
    @ConfigEditorDropdown
    val assumeMayor: Property<ElectionCandidate> = Property.of(ElectionCandidate.DISABLED)

    @Expose
    @ConfigOption(name = "Set Mayor on Start", desc = "Set assumed mayor to disabled on game start.")
    @ConfigEditorBoolean
    var disableAssumeMayor: Boolean = true

    @Expose
    @ConfigOption(name = "Always Year of Pig", desc = "Assumes the Year of the Pig is always active, even if it is not.")
    @ConfigEditorBoolean
    var alwaysYearOfThePig: Boolean = false

    @Expose
    @ConfigOption(name = "Always April Fools", desc = "Always show April fools jokes.")
    @ConfigEditorBoolean
    var alwaysFunnyTime: Boolean = false

    @Expose
    @ConfigOption(name = "Never April Fools", desc = "Admit it, you hate fun.")
    @ConfigEditorBoolean
    var neverFunnyTime: Boolean = false

    @Expose
    @ConfigOption(name = "Always Hoppity's", desc = "Always act as if Hoppity's Hunt is active.")
    @ConfigEditorBoolean
    var alwaysHoppitys: Boolean = false

    @Expose
    @ConfigOption(name = "Always Great Spook", desc = "Assumes the Great Spook is always active.")
    @ConfigEditorBoolean
    val forceGreatSpook: Property<Boolean> = Property.of(false)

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
    @ConfigOption(name = "Record Sounds", desc = "")
    @Accordion
    val recordSounds: RecordCommandConfig = RecordCommandConfig()

    @Expose
    @ConfigOption(name = "Record Particles", desc = "")
    @Accordion
    val recordParticles: RecordCommandConfig = RecordCommandConfig()

    @Expose
    @ConfigOption(name = "Record Animations", desc = "")
    @Accordion
    val recordAnimations: RecordCommandConfig = RecordCommandConfig()
}
