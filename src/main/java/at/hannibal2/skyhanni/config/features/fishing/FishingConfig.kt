package at.hannibal2.skyhanni.config.features.fishing

import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.config.features.fishing.trophyfishing.TrophyFishingConfig
import at.hannibal2.skyhanni.features.fishing.SeaCreatureManager.CompactDoubleHookPosition
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.Category
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorInfoText
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.SearchTag

class FishingConfig {
    @Expose
    @Category(name = "Trophy Fishing", desc = "Trophy Fishing Settings")
    val trophyFishing: TrophyFishingConfig = TrophyFishingConfig()

    @Expose
    @ConfigOption(name = "Wormhole Finder", desc = "Settings for the Wormhole Finder on Lotus Atoll and Crimson Isle.")
    @Accordion
    val wormholeFinder: WormholeFinderConfig = WormholeFinderConfig()

    @Expose
    @ConfigOption(name = "Thunder Spark", desc = "")
    @Accordion
    val thunderSpark: ThunderSparkConfig = ThunderSparkConfig()

    @Expose
    @ConfigOption(name = "Barn Fishing Timer", desc = "")
    @Accordion
    val barnTimer: BarnTimerConfig = BarnTimerConfig()

    @Expose
    @ConfigOption(name = "Fishing Bobber Timer", desc = "")
    @Accordion
    val bobberTimer: FishingBobberTimerConfig = FishingBobberTimerConfig()

    @Expose
    @ConfigOption(name = "Chum/Chumcap Bucket Hider", desc = "")
    @Accordion
    val chumBucketHider: ChumBucketHiderConfig = ChumBucketHiderConfig()

    @Expose
    @ConfigOption(name = "Fished Item Name", desc = "")
    @Accordion
    val fishedItemName: FishedItemNameConfig = FishedItemNameConfig()

    @Expose
    @ConfigOption(name = "Fishing Hook Display", desc = "")
    @Accordion
    val fishingHookDisplay: FishingHookDisplayConfig = FishingHookDisplayConfig()

    @Expose
    @ConfigOption(name = "Fishing Bait Display", desc = "")
    @Accordion
    val fishingBaitDisplay: FishingBaitDisplayConfig = FishingBaitDisplayConfig()

    @Expose
    @ConfigOption(name = "Bait Warnings", desc = "")
    @Accordion
    val fishingBaitWarnings: FishingBaitWarningsConfig = FishingBaitWarningsConfig()

    @Expose
    @ConfigOption(name = "Rare Sea Creatures", desc = "")
    @Accordion
    val rareCatches: RareCatchesConfig = RareCatchesConfig()

    @Expose
    @ConfigOption(name = "Fishing Profit Tracker", desc = "")
    @Accordion
    val fishingProfitTracker: FishingProfitTrackerConfig = FishingProfitTrackerConfig()

    @Expose
    @ConfigOption(name = "Totem of Corruption", desc = "")
    @Accordion
    val totemOfCorruption: TotemOfCorruptionConfig = TotemOfCorruptionConfig()

    @Expose
    @ConfigOption(name = "Sea Creature Tracker", desc = "")
    @Accordion
    val seaCreatureTracker: SeaCreatureTrackerConfig = SeaCreatureTrackerConfig()

    @Expose
    @ConfigOption(name = "Lava Replacement", desc = "")
    @Accordion
    val lavaReplacement: LavaReplacementConfig = LavaReplacementConfig()

    @Expose
    @ConfigOption(name = "Health Display", desc = "")
    @Accordion
    val healthDisplay: SeaCreatureHealthDisplayConfig = SeaCreatureHealthDisplayConfig()

    @Expose
    @ConfigOption(name = "Cocoon Settings", desc = "")
    @Accordion
    val cocoonSettings: FishingCocoonConfig = FishingCocoonConfig()

    @Expose
    @ConfigOption(name = "Common Sea Creature Hider", desc = "")
    @Accordion
    val commonSeaCreatureHider: CommonSeaCreatureHiderConfig = CommonSeaCreatureHiderConfig()

    @Expose
    @ConfigOption(name = "Shark Fish Counter", desc = "Counts how many Sharks have been caught.")
    @ConfigEditorBoolean
    @FeatureToggle
    var sharkFishCounter: Boolean = false

    @Expose
    @ConfigLink(owner = FishingConfig::class, field = "sharkFishCounter")
    val sharkFishCounterPos: Position = Position(10, 10)

    @Expose
    @ConfigOption(
        name = "Shorten Fishing Message",
        desc = "Shorten the chat message that says what type of Sea Creature you have fished.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var shortenFishingMessage: Boolean = false

    @Expose
    @ConfigOption(
        name = "Compact Double Hook",
        desc = "Add Double Hook to the Sea Creature chat message instead of in a previous line.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var compactDoubleHook: Boolean = true

    @Expose
    @ConfigOption(
        name = "Compact Double Hook Position",
        desc = "Where to put the DOUBLE HOOK! text in the catch message.\n" +
            "§eRequires Compact Double Hook to be enabled!",
    )
    @SearchTag("before after")
    @ConfigEditorDropdown
    var compactDoubleHookPosition: CompactDoubleHookPosition = CompactDoubleHookPosition.LEFT

    @Expose
    @ConfigOption(name = "Hotspot Radar Guesser", desc = "Shows where the closest Fishing Hotspot is when using the §9Hotspot Radar§r.")
    @ConfigEditorBoolean
    @FeatureToggle
    var guessHotspotRadar: Boolean = true

    @Expose
    @ConfigOption(
        name = "Pathfind to Hotspots",
        desc = "When the Hotspot Radar Guesser feature finds a target, shows a pathfind to that Fishing Hotspot.",
    )
    @ConfigEditorBoolean
    var guessHotspotRadarPathFind: Boolean = true

    @Expose
    @ConfigOption(name = "Line to Hotspot", desc = "Draws a line towards the Fishing Hotspot.")
    @ConfigEditorBoolean
    @FeatureToggle
    var lineToHotspot: Boolean = false

    @Expose
    @ConfigOption(name = "Mute Banshee sounds", desc = "Disables the screams of a Banshee.")
    @ConfigEditorBoolean
    @FeatureToggle
    var muteBanshee: Boolean = false

    @Expose
    @ConfigOption(name = "Flay/Whip Hider", desc = "Hides Flaming Flay/Soul Whip particles that are within this Distance of you")
    @ConfigEditorSlider(minValue = 0.0f, maxValue = 15.0f, minStep = 1f)
    var flayHideDistance: Float = 2.0f

    @Expose
    @ConfigOption(
        name = "Sea Creature Kill Time",
        desc = "Sends a chat message that shows how much time it took to kill a specific sea creature."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var seaCreatureKillTimer: Boolean = false

    @Expose
    @ConfigOption(
        name = "Only on Own Mobs",
        desc = "Only send the Kill Time for mobs detected as your own."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var seaCreatureKillTimerOwnMobsOnly: Boolean = true

    @ConfigOption(name = "Custom Kill Time Mobs", desc = "This Feature can be customized under /shseacreatures!")
    @ConfigEditorInfoText
    val notice1: String = ""

    @Expose
    @ConfigOption(
        name = "Lootshare Range",
        desc = "Shows the range at which you can lootshare. The range is §aGreen §rwhen the mob is your own or" +
            " when inside the lootshare range."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var lootshareRange = false

    @ConfigOption(name = "Custom LS Mobs", desc = "This Feature can be customized under /shseacreatures!")
    @ConfigEditorInfoText
    val notice: String = ""

    @Expose
    @ConfigOption(name = "Lily Pads Helper", desc = "Settings for the Exploding Lily Pads Helper on Lotus Atoll.")
    @Accordion
    val explodingLilyPadsHelper: ExplodingLilyPadConfig = ExplodingLilyPadConfig()
}
