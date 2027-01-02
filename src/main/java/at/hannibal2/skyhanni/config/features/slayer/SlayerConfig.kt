package at.hannibal2.skyhanni.config.features.slayer

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.config.features.slayer.blaze.BlazeConfig
import at.hannibal2.skyhanni.config.features.slayer.endermen.EndermanConfig
import at.hannibal2.skyhanni.config.features.slayer.spider.SpiderConfig
import at.hannibal2.skyhanni.config.features.slayer.vampire.VampireConfig
import at.hannibal2.skyhanni.features.slayer.HideSlayerSpawnParticles.SpawnParticles
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.Category
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDraggableList
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.SearchTag
import io.github.notenoughupdates.moulconfig.observer.Property

class SlayerConfig {

    @Expose
    @ConfigOption(name = "Zombie", desc = "")
    @Accordion
    val zombie: ZombieConfig = ZombieConfig()

    @Expose
    @ConfigOption(name = "Spider", desc = "")
    @Accordion
    val spider: SpiderConfig = SpiderConfig()

    @Expose
    @ConfigOption(name = "Wolf", desc = "")
    @Accordion
    val wolf: WolfConfig = WolfConfig()

    @Expose
    @Category(name = "Enderman", desc = "Enderman Slayer Feature")
    @Accordion
    val enderman: EndermanConfig = EndermanConfig()

    @Expose
    @Category(name = "Blaze", desc = "Blaze Slayer Features")
    val blaze: BlazeConfig = BlazeConfig()

    @Expose
    @Category(name = "Vampire", desc = "Vampire Slayer Features")
    val vampire: VampireConfig = VampireConfig()

    @Expose
    @ConfigOption(name = "Item Profit Tracker", desc = "")
    @Accordion
    val itemProfitTracker: SlayerProfitTrackerConfig = SlayerProfitTrackerConfig()

    @Expose
    @ConfigOption(name = "Items on Ground", desc = "")
    @Accordion
    val itemsOnGround: ItemsOnGroundConfig = ItemsOnGroundConfig()

    @Expose
    @ConfigOption(name = "RNG Meter Display", desc = "")
    @Accordion
    val rngMeterDisplay: RngMeterDisplayConfig = RngMeterDisplayConfig()

    @Expose
    @ConfigOption(name = "Boss Spawn Warning", desc = "")
    @Accordion
    val slayerBossWarning: SlayerBossWarningConfig = SlayerBossWarningConfig()

    @Expose
    @ConfigOption(name = "Slayer Time Messages", desc = "")
    @Accordion
    val slayerTimeMessages: SlayerTimeMessagesConfig = SlayerTimeMessagesConfig()

    @Expose
    @ConfigOption(name = "Remaining Kills Display", desc = "")
    @Accordion
    val slayerRemainingKills: SlayerRemainingKillsConfig = SlayerRemainingKillsConfig()

    @Expose
    @ConfigOption(name = "Active Boss Transparency", desc = "")
    @Accordion
    val activeBossTransparency: ActiveBossTransparencyConfig = ActiveBossTransparencyConfig()

    @Expose
    @ConfigOption(
        name = "Block Not Spawnable",
        desc = "Prevent clicking slayer bosses that cannot be spawned in the current dimension in Maddox's menu.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var blockNotSpawnable: Boolean = true

    @Expose
    @ConfigOption(name = "Miniboss Highlight", desc = "Highlight Slayer Mini-Boss in blue color.")
    @ConfigEditorBoolean
    @FeatureToggle
    var slayerMinibossHighlight: Boolean = false

    @Expose
    @ConfigOption(name = "Line to Miniboss", desc = "Add a line to every Slayer Mini-Boss around you.")
    @ConfigEditorBoolean
    @FeatureToggle
    var slayerMinibossLine: Boolean = false

    @Expose
    @ConfigOption(
        name = "Line to Miniboss Width",
        desc = "The width of the line pointing to every Slayer Mini-Boss around you.",
    )
    @ConfigEditorSlider(minStep = 1f, minValue = 1f, maxValue = 10f)
    var slayerMinibossLineWidth: Int = 3

    @Expose
    @ConfigOption(
        name = "Hide Mob Names",
        desc = "Hide the name of the mobs you need to kill in order for the Slayer boss to spawn. " +
            "Exclude mobs that are damaged, corrupted, runic or semi rare.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var hideMobNames: Boolean = false

    @Expose
    @ConfigOption(
        name = "Quest Warning",
        desc = "Warn when wrong Slayer quest is selected, or killing mobs for the wrong Slayer.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var questWarning: Boolean = true

    @Expose
    @ConfigOption(name = "Quest Warning Title", desc = "Send a title when warning.")
    @ConfigEditorBoolean
    @FeatureToggle
    var questWarningTitle: Boolean = true

    @Expose
    @ConfigOption(
        name = "Hide Irrelevant Mobs",
        desc = "Makes mobs partially transparent so that they don't annoy while having an active slayer quest. " +
            "Useful for e.g. Magma Cubes in Burning Desert for Tara Slayer.",
    )
    @SearchTag("tarantula spider opacity")
    @ConfigEditorBoolean
    @FeatureToggle
    var hideIrrelevantMobs: Boolean = false

    @Expose
    @ConfigOption(
        name = "Adjust Irrelevant Transparency",
        desc = "Adjust the transparency of irrelevant mobs. (in %)",
    )
    @SearchTag("magma cube tarantula tara spider slayer quest")
    @ConfigEditorSlider(minValue = 0f, maxValue = 100f, minStep = 1f)
    var hideIrrelevantMobsTransparency: Int = 40

    @Expose
    @ConfigOption(name = "Slayer Cocoon Title", desc = "Send title when Slayer Boss is cocooned.")
    @ConfigEditorBoolean
    var cocoonTitle: Boolean = false

    @Expose
    @ConfigOption(name = "Slayer Cocoon Notification Sound", desc = "Sends a sound notification when your Slayer Boss is cocooned.")
    @ConfigEditorBoolean
    var cocoonDing: Boolean = false

    @Expose
    @ConfigOption(name = "Spawn Particles", desc = "Spawn Particles To Hide")
    @ConfigEditorDraggableList
    val spawnParticleHider: Property<MutableList<SpawnParticles>> = Property.of(mutableListOf())

    @Expose
    @ConfigOption(name = "Hide Damage Splashes Near Slayer Boss", desc = "Hides Damage Splashes Near Slayer Boss.")
    @ConfigEditorBoolean
    var damageSplashHider: Boolean = false

    @Expose
    @ConfigOption(
        name = "No Gummy Warning",
        desc = "Sends a warning when you don't have a Re-Heated Gummy Polar Bear active " +
            "while you have Habanero Tactics on your gear, or are in the Smoldering Tomb."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var gummyWarning: Boolean = true

    @Expose
    @ConfigLink(owner = SlayerConfig::class, field = "gummyWarning")
    val gummyWarningPosition: Position = Position(2, 100)

    @SkyHanniModule
    companion object {
        @HandleEvent
        fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
            val oldPath = "slayer."
            event.move(126, "${oldPath}hideIrrelevantMobsOpacity", "${oldPath}hideIrrelevantMobsTransparency")
            val remainingKillsPath = "${oldPath}slayerRemainingKills."
            event.move(138, "${oldPath}remainingKills", "${remainingKillsPath}display")
            event.move(138, "${oldPath}remainingKillsLevel", "${remainingKillsPath}includeMobLevel")
            event.move(138, "${oldPath}remainingKillsHealth", "${remainingKillsPath}includeMobHealth")
            event.move(138, "${oldPath}remainingKillsPosition", "${remainingKillsPath}remainingKillsPosition")

            event.move(153, "slayer.endermen", "slayer.enderman")
            event.move(153, "slayer.blazes", "slayer.blaze")
            val oldBase = "slayer.itemProfitTracker"
            event.move(153, "$oldBase.voidgloomInNest", "slayer.enderman.showInNest")
            event.move(153, "$oldBase.voidgloomInNoArea", "slayer.enderman.showInNoArea")
            event.move(153, "$oldBase.revenantInGraveyard", "slayer.zombie.showInGraveyard")
        }
    }
}
