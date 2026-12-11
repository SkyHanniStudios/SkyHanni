package at.hannibal2.skyhanni.config.features.misc

import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.NoConfigLink
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.config.enums.OutsideSBFeature
import at.hannibal2.skyhanni.config.features.commands.CommandsConfig
import at.hannibal2.skyhanni.config.features.minion.MinionsConfig
import at.hannibal2.skyhanni.config.features.misc.frogmask.FrogMaskFeaturesConfig
import at.hannibal2.skyhanni.config.features.misc.navigation.NavigationConfig
import at.hannibal2.skyhanni.config.features.misc.tracker.generic.TimedTrackerConfig
import at.hannibal2.skyhanni.config.features.misc.tracker.individual.GenericIndividualTrackerConfig.TrackerSync.setUseUniversalConfig
import at.hannibal2.skyhanni.config.features.misc.tracker.individual.GenericIndividualTrackerConfig.TrackerSync.syncAllTrackers
import at.hannibal2.skyhanni.config.features.misc.tracker.settings.ItemTrackerSettings
import at.hannibal2.skyhanni.config.features.pets.PetConfig
import at.hannibal2.skyhanni.config.features.stranded.StrandedConfig
import at.hannibal2.skyhanni.utils.SoundUtils
import com.google.gson.annotations.Expose
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.Category
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDraggableList
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorInfoText
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.SearchTag
import io.github.notenoughupdates.moulconfig.observer.Property

@Suppress("AvoidBritishSpelling")
class MiscConfig {
    @Expose
    @Category(name = "Pets", desc = "Pets Settings")
    val pets: PetConfig = PetConfig()

    @Expose
    @Category(name = "Commands", desc = "Enable or disable commands.")
    val commands: CommandsConfig = CommandsConfig()

    @Expose
    @Category(name = "Party Commands", desc = "Enable or disable party commands.")
    val partyCommands: PartyCommandsConfig = PartyCommandsConfig()

    @Expose
    @Category(name = "Minions", desc = "The minions on your private island.")
    val minions: MinionsConfig = MinionsConfig()

    @Expose
    @Category(name = "Stranded", desc = "Features designed for the Stranded game mode.")
    val stranded: StrandedConfig = StrandedConfig()

    @Expose
    @Category(name = "Navigation", desc = "Navigation features and other related settings.")
    val navigation: NavigationConfig = NavigationConfig()

    @ConfigOption(name = "Hide Armor", desc = "")
    @Accordion
    @Expose
    val hideArmor: HideArmorConfig = HideArmorConfig()

    @Expose
    @ConfigOption(name = "Non-God Pot Effects", desc = "")
    @Accordion
    val nonGodPotEffect: NonGodPotEffectsConfig = NonGodPotEffectsConfig()

    @JvmField
    @Expose
    @ConfigOption(name = "Particle Hider", desc = "")
    @Accordion
    val particleHiders: ParticleHiderConfig = ParticleHiderConfig()

    @ConfigOption(name = "Trevor The Trapper", desc = "")
    @Accordion
    @Expose
    val trevorTheTrapper: TrevorTheTrapperConfig = TrevorTheTrapperConfig()

    @ConfigOption(name = "Teleport Pads On Private Island", desc = "")
    @Accordion
    @Expose
    val teleportPad: TeleportPadConfig = TeleportPadConfig()

    @ConfigOption(name = "Quick Mod Menu Switch", desc = "")
    @Accordion
    @Expose
    val quickModMenuSwitch: QuickModMenuSwitchConfig = QuickModMenuSwitchConfig()

    @Expose
    @ConfigOption(name = "Highlight Party Members", desc = "")
    @Accordion
    val highlightPartyMembers: HighlightPartyMembersConfig = HighlightPartyMembersConfig()

    @Expose
    @ConfigOption(name = "Kick Duration", desc = "")
    @Accordion
    val kickDuration: KickDurationConfig = KickDurationConfig()

    @Expose
    @ConfigOption(name = "Tracker", desc = "Tracker Settings")
    @Accordion
    val tracker: UniversalTrackerSettings = UniversalTrackerSettings()

    class UniversalTrackerSettings : ItemTrackerSettings() {
        @Expose
        @ConfigOption(name = "Timed Tracker", desc = "Timed Tracker Settings")
        @Accordion
        val timedTracker: TimedTrackerConfig = TimedTrackerConfig()

        @ConfigOption(
            name = "Use Universal Settings",
            desc = "Sets the \"Use Universal Settings\" option in all tracker configs to True."
        )
        @ConfigEditorButton(buttonText = "SET")
        val useUniversal: Runnable = Runnable { setUseUniversalConfig(true) }

        @ConfigOption(
            name = "Sync All Trackers",
            desc = "Sync all SkyHanni Trackers with these settings.\n§c§lTHIS WILL OVERRIDE ALL OF YOUR INDIVIDUAL TRACKER SETTINGS!"
        )
        @ConfigEditorButton(buttonText = "Sync")
        val sync: Runnable = Runnable { syncAllTrackers() }

    }

    @Expose
    @ConfigOption(name = "Pet Candy Display", desc = "")
    @Accordion
    val petCandy: PetCandyDisplayConfig = PetCandyDisplayConfig()

    @Expose
    @ConfigOption(name = "Bits Features", desc = "")
    @Accordion
    val bits: BitsConfig = BitsConfig()

    // TODO rename to coordsWaypoint
    @Expose
    @ConfigOption(name = "Coords Waypoints", desc = "")
    @Accordion
    val patcherCoordsWaypoint: CoordsWaypointConfig = CoordsWaypointConfig()

    @Expose
    @ConfigOption(name = "Reminders", desc = "")
    @Accordion
    val reminders: RemindersConfig = RemindersConfig()

    @Expose
    @ConfigOption(name = "Last Servers", desc = "")
    @Accordion
    val lastServers: LastServersConfig = LastServersConfig()

    @Expose
    @ConfigOption(name = "Enchanted Clock", desc = "")
    @Accordion
    val enchantedClock: EnchantedClockConfig = EnchantedClockConfig()

    @ConfigOption(name = "Century Party Invitation", desc = "Features for the Century Party Invitation")
    @Accordion
    @Expose
    val centuryPartyInvitation: CenturyPartyInvitationConfig = CenturyPartyInvitationConfig()

    @ConfigOption(name = "Fruit Bowl", desc = "Features for Fruit Bowl")
    @Accordion
    @Expose
    val fruitBowl: FruitBowlConfig = FruitBowlConfig()

    @Expose
    @ConfigOption(name = "Cake Counter Features", desc = "")
    @Accordion
    val cakeCounter: CakeCounterConfig = CakeCounterConfig()

    @Expose
    @ConfigOption(name = "Frog Mask Features", desc = "")
    @Accordion
    val frogMaskFeatures: FrogMaskFeaturesConfig = FrogMaskFeaturesConfig()

    @Expose
    @ConfigOption(name = "Glowing Mushroom Highlighter", desc = "")
    @Accordion
    val glowingMushroomHighlighter: GlowingMushroomHighlighterConfig = GlowingMushroomHighlighterConfig()

    @Expose
    @ConfigOption(name = "Colorful Item Tooltips", desc = "")
    @Accordion
    val colorfulItemTooltips: ColorfulItemTooltips = ColorfulItemTooltips()

    @Expose
    @ConfigOption(
        name = "Glowing Dropped Items",
        desc = "Gives items on the ground that Hypixel doesn't already highlight a glowing outline based on their rarity.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var glowingDroppedItems: Boolean = false

    @Expose
    @ConfigOption(name = "Boop Party", desc = "")
    @Accordion
    val boopParty: BoopPartyConfig = BoopPartyConfig()

    @Expose
    @ConfigOption(name = "Reset Search on Close", desc = "Reset the search in GUIs after closing the inventory.")
    @ConfigEditorBoolean
    var resetSearchGuiOnClose: Boolean = true

    @Expose
    @ConfigOption(name = "Show Outside SkyBlock", desc = "Show these features outside of SkyBlock.")
    @ConfigEditorDraggableList
    val showOutsideSB: Property<MutableList<OutsideSBFeature>> = Property.of(mutableListOf())

    @Expose
    @ConfigOption(name = "Auto Join Skyblock", desc = "Automatically join Skyblock when you join Hypixel.")
    @ConfigEditorBoolean
    @FeatureToggle
    var autoJoinSkyblock: Boolean = false

    @Expose
    @ConfigOption(name = "Exp Bottles", desc = "Hide all the experience orbs lying on the ground.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideExpBottles: Boolean = false

    @Expose
    @ConfigOption(
        name = "Armor Stands",
        desc = "Hide armor stands that are sometimes visible for a fraction of a second.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var hideTemporaryArmorStands: Boolean = true

    @Expose
    @NoConfigLink
    val collectionCounterPos: Position = Position(10, 10)

    @Expose
    @NoConfigLink
    val carryPosition: Position = Position(10, 10)

    @Expose
    @ConfigOption(name = "Brewing Stand Overlay", desc = "Display the item names directly inside the Brewing Stand.")
    @ConfigEditorBoolean
    @FeatureToggle
    var brewingStandOverlay: Boolean = true

    @Expose
    @ConfigOption(name = "Crash on Death", desc = "Crashes your game every time you die in SkyBlock")
    @ConfigEditorBoolean
    var crashOnDeath: Boolean = false

    @Expose
    @ConfigOption(name = "Crash on TTT Fail", desc = "Crashes your game every time you fail Tic-Tac-Toe in Dungeons")
    @ConfigEditorBoolean
    var crashOnTttFail: Boolean = false

    @Expose
    @ConfigOption(
        name = "SkyBlock XP Bar",
        desc = "Replaces the vanilla XP bar with a SkyBlock XP bar.\n" +
            "Except in Catacombs & Rift.\n" +
            "Best used with the option below.",
    )
    @SearchTag("skyblockxp skyblocklevel level lvl")
    @ConfigEditorBoolean
    @FeatureToggle
    var skyblockXPBar: Boolean = false

    @Expose
    @ConfigOption(
        name = "XP in Inventory",
        desc = "Show your current XP in inventory lore that would use your XP.\n" +
            "E.g. when hovering over the anvil combine button.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var xpInInventory: Boolean = true

    @Expose
    @ConfigOption(name = "Hide Piggy", desc = "Replace 'Piggy' with 'Purse' in the Scoreboard.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hidePiggyScoreboard: Boolean = true

    @Expose
    @ConfigOption(
        name = "Color Month Names",
        desc = "Color the month names in the Scoreboard.\nAlso applies to the Custom Scoreboard.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var colorMonthNames: Boolean = false

    @Expose
    @ConfigOption(name = "Explosions Hider", desc = "Hide explosions.")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideExplosions: Boolean = false

    @Expose
    @ConfigOption(name = "CH Join", desc = "Help buy a pass for accessing the Crystal Hollows if needed.")
    @ConfigEditorBoolean
    @FeatureToggle
    var crystalHollowsJoin: Boolean = true

    @Expose
    @ConfigOption(name = "Fire Overlay Hider", desc = "Hide the fire overlay (Like in Skytils).")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideFireOverlay: Boolean = false

    @Expose
    @ConfigOption(name = "Movement Speed", desc = "Show the player movement speed in blocks per second.")
    @ConfigEditorBoolean
    @FeatureToggle
    var playerMovementSpeed: Boolean = false

    @Expose
    @ConfigLink(owner = MiscConfig::class, field = "playerMovementSpeed")
    val playerMovementSpeedPos: Position = Position(394, 124)

    @Expose
    @ConfigOption(
        name = "Server Restart Title",
        desc = "Show a title with seconds remaining until the server restarts after a Game Update or Scheduled Restart.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var serverRestartTitle: Boolean = true

    @Expose
    @ConfigOption(
        name = "Piece Of Wizard Portal",
        desc = "Restore the Earned By lore line on bought Piece Of Wizard Portal.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var restorePieceOfWizardPortalLore: Boolean = true

    @Expose
    @ConfigOption(
        name = "Account Upgrade Reminder",
        desc = "Remind you to claim community shop account and profile upgrades when complete.",
    )
    @ConfigEditorBoolean
    @SearchTag("Elizabeth Community Center")
    @FeatureToggle
    var accountUpgradeReminder: Boolean = true

    @Expose
    @ConfigOption(name = "Time In Limbo", desc = "Show the time since you entered the limbo.")
    @ConfigEditorBoolean
    @FeatureToggle
    var showTimeInLimbo: Boolean = true

    @Expose
    @ConfigLink(owner = MiscConfig::class, field = "showTimeInLimbo")
    val showTimeInLimboPosition: Position = Position(400, 200, 1.3f)

    @Expose
    @ConfigOption(name = "Limbo Playtime Detailed", desc = "Show your total time in limbo in the detailed /playtime.")
    @ConfigEditorBoolean
    @FeatureToggle
    var showLimboTimeInPlaytimeDetailed: Boolean = true

    @Expose
    @ConfigOption(name = "Lesser Orb of Healing Hider", desc = "Hide the Lesser Orb of Healing.")
    @ConfigEditorBoolean
    @FeatureToggle
    var lesserOrbHider: Boolean = false

    // doesn't work properly
    /*@ConfigOption(
        name = "Fix Ghost Entities",
        desc = "Remove ghost entities caused by a Hypixel bug.\n" +
            "This includes Diana, Dungeon and Crimson Isle mobs and nametags.",
    )
    @ConfigEditorBoolean
    @FeatureToggle*/
    @Expose
    var fixGhostEntities: Boolean = true

    @Expose
    @ConfigOption(
        name = "Replace Roman Numerals",
        desc = "Replace Roman Numerals with Arabic Numerals in inventories and in SkyHanni displays.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    val replaceRomanNumerals: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(
        name = "Charge Bottle Notification",
        desc = "Send a message when your charge bottle (thunder in a bottle, storm in a bottle, hurricane in a bottle) is fully charged.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var chargeBottleNotification: Boolean = true

    @Expose
    @ConfigOption(
        name = "Unknown Perkpocalypse Mayor Warning",
        desc = "Show a warning when the Unknown Perkpocalypse Mayor is unknown.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var unknownPerkpocalypseMayorWarning: Boolean = true

    @ConfigOption(name = "Hide Far Entities", desc = "")
    @Accordion
    @Expose
    val hideFarEntities: HideFarEntitiesConfig = HideFarEntitiesConfig()

    @Expose
    @ConfigOption(name = "Last Storage", desc = "")
    @Accordion
    val lastStorage: LastStorageConfig = LastStorageConfig()

    @Expose
    @ConfigOption(name = "Custom Todos", desc = "")
    @Accordion
    val customTodos: CustomTodosConfig = CustomTodosConfig()

    @Expose
    @ConfigOption(
        name = "Boost Warning Volume",
        desc = "Always play SkyHanni warning sounds at 100% volume (unless the game is muted).\n" +
            "§cThis may be very loud if your game is at low volume!",
    )
    @ConfigEditorBoolean
    @SearchTag("beep change ding during maintain pling quiet warnings")
    var boostWarningVolume: Boolean = false

    @ConfigOption(name = "Test Warning Sound", desc = "Play a test warning sound to see how loud it will be.")
    @ConfigEditorButton(buttonText = "Test")
    @SearchTag("beep boost change ding during loud maintain pling quiet volume warnings")
    val testWarningSound: Runnable = Runnable(SoundUtils::playPlingSound)

    @Expose
    @ConfigOption(
        name = "Fast Fairy Souls",
        desc = "Uses a fast pathfinder route to get to all Fairy Souls on the current island.",
    )
    @ConfigEditorBoolean
    var fastFairySouls: Boolean = false

    @Expose
    @ConfigOption(
        name = "Spider Den Relic Pathfinder",
        desc = "Uses a fast pathfinder route to get to all Relics in Spider's Den.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var spiderRelicPathfinder: Boolean = false

    @Expose
    @ConfigOption(
        name = "GFS Piggy Bank",
        desc = "When your Piggy Bank breaks, send a chat warning to get enchanted pork from sacks.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var gfsPiggyBank: Boolean = true

    // Not a FeatureToggle: moving a Hypixel UI element is a personal preference, not a feature to auto-enable.
    @Expose
    @ConfigOption(
        name = "Move Insert Into Sack Button",
        desc = "Moves the \"Insert Into Sack\" button to a more convenient location in the sack menu.",
    )
    @ConfigEditorBoolean
    var moveInsertIntoSackButton: Boolean = false

    @Expose
    @ConfigOption(name = "SkyHanni User Luck", desc = "Shows SkyHanni User Luck in the SkyBlock Stats.")
    @ConfigEditorBoolean
    @FeatureToggle
    var userLuck: Boolean = true

    @Expose
    @ConfigOption(
        name = "Computer Time Offset Warning",
        desc = "Sends a Chat Warning if your computer time is not synchronized with the actual time.\n" +
            "§cMaking sure your computer time is correct is important for SkyHanni to display times correctly.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var warnAboutPcTimeOffset: Boolean = true

    @Expose
    @ConfigOption(name = "NPC Daily Limit Tracker", desc = "")
    @Accordion
    val npcDayLimitTracker: NpcDayLimitTrackerConfig = NpcDayLimitTrackerConfig()

    @Expose
    @ConfigOption(name = "Coral Fish Helper", desc = "Shows a helper for which fish are cheapest to buy for the NPC §dCoral§r.")
    @ConfigEditorBoolean
    @FeatureToggle
    var coralFishHelper: Boolean = true

    @Expose
    @ConfigLink(owner = MiscConfig::class, field = "coralFishHelper")
    val coralFishHelperPosition: Position = Position(174, 139)

    @Expose
    @ConfigOption(
        name = "Transparent Tooltips",
        desc = "Shows item tooltips transparent. This only impacts tooltips shown in SkyHanni GUI's.. §cFUN!",
    )
    @ConfigEditorBoolean
    var transparentTooltips: Boolean = false

    @Expose
    @ConfigOption(
        name = "Hide Co-op Member Collections",
        desc = "Hides specific co-op members from collections.\n" +
            "§eOpen the Historic Members menu (automatic) or use /shedithiddencoopmembers (manual) " +
            "to update the list.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var hideExCoopMembers: Boolean = false

    @Expose
    @ConfigOption(name = "Abiphone Hotkey", desc = "Answer incoming abiphone calls with a hotkey.")
    @ConfigEditorKeyMapping
    var abiphoneAcceptKey = InputConstants.UNKNOWN

    @Expose
    @ConfigOption(
        name = "Fix item double clicks",
        desc = "Fixes a Hypixel bug causing double clicks on blocks with blaze daggers or a fishing rod with autopet.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var fixDoubleClicks: Boolean = true

    @ConfigOption(
        name = "Color Particle Warning",
        desc = "§c§lThis can break particle Coloring in parts of Skyblock where it is done properly.",
    )
    @ConfigEditorInfoText
    @SearchTag(
        "Fixes Hypixel not setting colored particles properly " +
            "such as Slayer Specific Spawn Particles or Motes Fix Colored Particles",
    )
    val notice: String = ""

    @Expose
    @ConfigOption(
        name = "Fix Colored Particles",
        desc = "Fixes Hypixel not setting colored particles properly such as Slayer Specific Spawn Particles or Motes.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    @SearchTag("Colour Spell Spawn Specific")
    var fixColorParticles: Boolean = false

    @Expose
    @ConfigOption(
        name = "Rainbow Action Bar",
        desc = "Makes the Action bar rainbow. Why? For fun!",
    )
    @ConfigEditorBoolean
    var rainbowActionBar: Boolean = false

    @Expose
    @ConfigOption(
        name = "Show Achievement Messages",
        desc = "You can do §e/shachievements§r to see them all!",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var achievementMessages: Boolean = true

    @Expose
    @ConfigOption(
        name = "Muted Narrator Warning",
        desc = "Send a warning reminder in chat when the narrator is enabled, but in a muted state. " +
            "§eNarrator destroys performance in SkyBlock.",
    )
    @ConfigEditorBoolean
    val mutedNarratorWarning: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(
        name = "Mute Stereo Pants",
        desc = "Mutes music played by Stereo Pants.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var muteStereoPants: Boolean = false

    @Expose
    @ConfigOption(name = "Gift Clean Display", desc = "Show only 'CLICK TO OPEN' on gifts.")
    @SearchTag("century cake slice")
    @ConfigEditorBoolean
    @FeatureToggle
    var giftCleanDisplay: Boolean = false
}
