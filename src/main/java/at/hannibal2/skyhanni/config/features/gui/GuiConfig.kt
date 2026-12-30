package at.hannibal2.skyhanni.config.features.gui

import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.NoConfigLink
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.config.features.chroma.ChromaConfig
import at.hannibal2.skyhanni.config.features.gui.moveablehud.ActionBarConfig
import at.hannibal2.skyhanni.config.features.gui.moveablehud.HeldItemTooltipConfig
import at.hannibal2.skyhanni.config.features.gui.moveablehud.HotbarConfig
import at.hannibal2.skyhanni.config.features.gui.moveablehud.XPBarConfig
import at.hannibal2.skyhanni.config.features.markedplayer.MarkedPlayerConfig
import at.hannibal2.skyhanni.config.features.misc.DiscordRPCConfig
import at.hannibal2.skyhanni.config.features.misc.compacttablist.CompactTabListConfig
import at.hannibal2.skyhanni.config.features.misc.cosmetic.CosmeticConfig
import at.hannibal2.skyhanni.data.GuiEditManager.openGuiPositionEditor
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.OSUtils
import com.google.gson.annotations.Expose
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.Category
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.SearchTag
import io.github.notenoughupdates.moulconfig.observer.Property

class GuiConfig {
    @Expose
    @Category(name = "Compact Tab List", desc = "Compact Tab List Settings")
    @Accordion
    val compactTabList: CompactTabListConfig = CompactTabListConfig()

    @Expose
    @Category(name = "Chroma", desc = "Settings for Chroma text (Credit to SBA).")
    @Accordion
    val chroma: ChromaConfig = ChromaConfig()

    @ConfigOption(
        name = "Edit GUI Locations",
        desc = "Opens the Position Editor, allows changing the position of SkyHanni's overlays.",
    )
    @ConfigEditorButton(buttonText = "Edit")
    val positions: Runnable = Runnable { openGuiPositionEditor(true) }

    @Expose
    @ConfigOption(name = "Open Hotkey", desc = "Press this key to open the GUI Editor.")
    @ConfigEditorKeyMapping
    var keyBindOpen = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(name = "Reset Hotkey", desc = "Key to press hovering a gui element to reset it's position and scale in the GUI Editor.")
    @ConfigEditorKeyMapping(defaultKey = InputConstants.KEY_R)
    var keyBindReset = InputKeys.KEY_R

    @Expose
    @ConfigOption(name = "Global GUI Scale", desc = "Globally scale all SkyHanni GUIs.")
    @ConfigEditorSlider(minValue = 0.1f, maxValue = 10f, minStep = 0.05f)
    var globalScale: Float = 1f

    @Expose
    @ConfigOption(
        name = "Smooth Table Scrolling",
        desc = "Scroll smoothly through tables, for example in item trackers, instead of row by row.",
    )
    @ConfigEditorBoolean
    var smoothTableScrolling: Boolean = false

    @ConfigOption(
        name = "Removed Feature",
        desc = "SkyHanni's Custom Scoreboard no longer exists. Please switch to the individual mod for this feature.",
    )
    @ConfigEditorButton(buttonText = "Download Mod")
    val customScoreboardMod: Runnable = Runnable { OSUtils.openBrowser("https://modrinth.com/mod/skyblock-custom-scoreboard") }

    @Expose
    @ConfigOption(name = "Time Format", desc = "Change SkyHanni to use 24h time instead of 12h time.")
    @ConfigEditorBoolean
    @FeatureToggle
    var timeFormat24h: Boolean = false

    @Expose
    @ConfigOption(name = "Discord Rich Presence", desc = "")
    @Accordion
    val discordRPC: DiscordRPCConfig = DiscordRPCConfig()

    @Expose
    @ConfigOption(name = "Hotbar", desc = "Settings for adjusting the hotbar.")
    @Accordion
    @SearchTag("movable moveable")
    val hotbar: HotbarConfig = HotbarConfig()

    @Expose
    @ConfigOption(name = "XP Bar", desc = "Settings for adjusting the XP bar.")
    @Accordion
    @SearchTag("movable moveable")
    val xpBar: XPBarConfig = XPBarConfig()

    @Expose
    @ConfigOption(name = "Action Bar", desc = "Settings for adjusting the action bar.")
    @Accordion
    @SearchTag("movable moveable")
    val actionBar: ActionBarConfig = ActionBarConfig()

    @Expose
    @ConfigOption(name = "Held Item Tooltip", desc = "Settings for adjusting the held item tooltip.")
    @Accordion
    @SearchTag("movable moveable")
    val heldItemTooltip: HeldItemTooltipConfig = HeldItemTooltipConfig()

    @Expose
    @ConfigOption(name = "Mayor Overlay", desc = "Settings for the mayor overlay.")
    @Accordion
    var mayorOverlay = MayorOverlayConfig()

    @Expose
    @ConfigOption(name = "Marked Players", desc = "Players that got marked with §e/shmarkplayer§r.")
    @Accordion
    val markedPlayers: MarkedPlayerConfig = MarkedPlayerConfig()

    @Expose
    @ConfigOption(name = "Modify Visual Words", desc = "")
    @Accordion
    val modifyWords: ModifyWordsConfig = ModifyWordsConfig()

    @Expose
    @ConfigOption(name = "Custom Text Box", desc = "")
    @Accordion
    val customTextBox: TextBoxConfig = TextBoxConfig()

    @Expose
    @ConfigOption(name = "Tab Widget", desc = "")
    @Accordion
    val tabWidget: TabWidgetConfig = TabWidgetConfig()

    @Expose
    @ConfigOption(name = "In-Game Date", desc = "")
    @Accordion
    val inGameDate: InGameDateConfig = InGameDateConfig()

    @Expose
    @ConfigOption(name = "Beacon Power", desc = "Display the current beacon power duration and what stat is boosted.")
    @ConfigEditorBoolean
    @FeatureToggle
    var beaconPower: Boolean = false

    // TODO move beacon power options into an accordion and into their own config file
    @Expose
    @ConfigOption(name = "Show Beacon Stat", desc = "Show what stat is being boosted by your beacon.")
    @ConfigEditorBoolean
    var beaconPowerStat: Boolean = true

    @Expose
    @ConfigOption(name = "Compress Beacon Stat", desc = "Compress the beacon stat display to only show the value.")
    @ConfigEditorBoolean
    var beaconPowerCompressStat: Boolean = false

    @Expose
    @ConfigLink(owner = GuiConfig::class, field = "beaconPower")
    val beaconPowerPosition: Position = Position(10, 10)

    @Expose
    @ConfigOption(
        name = "Real Time",
        desc = "Display the current computer time, a handy feature when playing in full-screen mode.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var realTime: Boolean = false

    @Expose
    @ConfigOption(
        name = "Real Time 12h Format",
        desc = "Display the current computer time in 12hr Format rather than 24h Format.",
    )
    @ConfigEditorBoolean
    var realTimeFormatToggle: Boolean = false

    @Expose
    @ConfigOption(name = "Real Time Show Seconds", desc = "Include the current seconds in the Real Time display.")
    @ConfigEditorBoolean
    var realTimeShowSeconds: Boolean = true

    @Expose
    @ConfigLink(owner = GuiConfig::class, field = "realTime")
    val realTimePosition: Position = Position(10, 10)

    @Expose
    @Category(name = "Cosmetic", desc = "Cosmetics Settings")
    val cosmetic: CosmeticConfig = CosmeticConfig()

    @Expose
    @ConfigOption(name = "TPS Display", desc = "Show the TPS of the current server, like in Soopy.")
    @ConfigEditorBoolean
    @FeatureToggle
    var tpsDisplay: Boolean = false

    @Expose
    @ConfigLink(owner = GuiConfig::class, field = "tpsDisplay")
    val tpsDisplayPosition: Position = Position(10, 10)

    @Expose
    @ConfigOption(name = "Widen Config", desc = "Make SkyHanni's config window wider. (~1.5x)")
    @ConfigEditorBoolean
    val widenConfig: Property<Boolean> = Property.of(false)

    @Expose
    @NoConfigLink
    val titlePosition: Position = Position(0, 160)

    @Expose
    @NoConfigLink
    val titleIntentionPositions: MutableMap<TitleManager.TitleLocation, MutableMap<String, Position>> = mutableMapOf()

    @Expose
    @ConfigOption(name = "Legion/Bobbin Overlay", desc = "")
    @Accordion
    val legionBobbinOverlay: LegionBobbinOverlayConfig = LegionBobbinOverlayConfig()

    @Expose
    @ConfigOption(
        name = "Hide GUI in F3 menu",
        desc = "Hide SkyHanni GUI elements in debug menu",
    )
    @ConfigEditorBoolean
    var hideGuiInDebugMenu: Boolean = true
}
