package at.hannibal2.skyhanni.config.features.slayer

import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.core.config.Position
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorColour
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class WolfConfig {

    @Expose
    @ConfigOption(
        name = "Highlight Boss",
        desc = "Highlight your Packmaster Soul, or the wolf it hides in (the one below its name tag).",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var highlight: Boolean = true

    @Expose
    @ConfigOption(name = "Highlight Color", desc = "Color of the boss highlight.")
    @ConfigEditorColour
    var highlightColor: ChromaColour = ChromaColour.fromStaticRGB(0, 0, 88, 255)

    @Expose
    @Accordion
    @ConfigOption(name = "Line", desc = "General Line settings")
    val line: WolfLineConfig = WolfLineConfig()

    @Expose
    @ConfigOption(name = "Bloodfrenzy Display", desc = "Show the Bloodfrenzy stacks of your boss in a GUI element.")
    @ConfigEditorBoolean
    @FeatureToggle
    var bloodfrenzyDisplay: Boolean = true

    @Expose
    @ConfigLink(owner = WolfConfig::class, field = "bloodfrenzyDisplay")
    val bloodfrenzyPosition: Position = Position(10, 200)

    @Expose
    @ConfigOption(
        name = "Bloodfrenzy Alert",
        desc = "Show a title once your boss reaches the Bloodfrenzy stacks set below.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var bloodfrenzyAlert: Boolean = false

    @Expose
    @ConfigOption(name = "Alert Stacks", desc = "Bloodfrenzy stacks needed for the alert.")
    @ConfigEditorSlider(minStep = 1f, minValue = 1f, maxValue = 20f)
    var bloodfrenzyAlertStacks: Int = 5

    @Expose
    @ConfigOption(name = "Mute Wolf Repellent", desc = "Mutes the sound of the Wolf Repellent.")
    @ConfigEditorBoolean
    @FeatureToggle
    var muteWolfRepellent: Boolean = false

    class WolfLineConfig {
        @Expose
        @ConfigOption(name = "Draw Line", desc = "Draw a line from your crosshair to the boss (or the wolf it possesses).")
        @ConfigEditorBoolean
        @FeatureToggle
        var line: Boolean = false

        @Expose
        @ConfigOption(name = "Line Color", desc = "Color of the line.")
        @ConfigEditorColour
        var color: ChromaColour = ChromaColour.fromStaticRGB(0, 0, 88, 255)

        @Expose
        @ConfigOption(name = "Line Width", desc = "Width of the line.")
        @ConfigEditorSlider(minStep = 1f, minValue = 1f, maxValue = 10f)
        var width: Int = 3
    }
}
