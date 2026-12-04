package at.hannibal2.skyhanni.config.features.chroma

import at.hannibal2.skyhanni.config.ConfigEditorChromaColourList
import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.features.chroma.ChromaManager
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorInfoText
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class ChromaConfig {
    @ConfigOption(name = "Chroma Preview", desc = "§" + ChromaManager.CHROMA_PREVIEW_COLOR_CODE + "Please star SkyHanni on GitHub!")
    @ConfigEditorInfoText(infoTitle = "Only in SkyBlock")
    val chromaPreview: Boolean = false

    @Expose
    @ConfigOption(name = "Enabled", desc = "Toggle SkyHanni's chroma.")
    @ConfigEditorBoolean
    @FeatureToggle
    val enabled: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Chroma Colors", desc = "Add, remove, and edit the colors used by the chroma gradient.")
    @ConfigEditorChromaColourList
    val colors: Property<MutableList<ChromaColour>> = Property.of(defaultColors())

    @Expose
    @ConfigOption(name = "Chroma Size", desc = "Change the size of each color in the chroma.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 100f, minStep = 1f)
    val chromaSize: Property<Float> = Property.of(30f)

    @Expose
    @ConfigOption(name = "Chroma Speed", desc = "Change how fast the chroma animation moves.")
    @ConfigEditorSlider(minValue = 0.5f, maxValue = 20f, minStep = 0.5f)
    val chromaSpeed: Property<Float> = Property.of(6f)

    @Expose
    @ConfigOption(name = "Chroma Direction", desc = "Change the slant and direction of the chroma.")
    @ConfigEditorDropdown
    val chromaDirection: Property<Direction> = Property.of(FORWARD_RIGHT)

    enum class Direction(private val displayName: String) {
        FORWARD_RIGHT("Forward + Right"),
        FORWARD_LEFT("Forward + Left"),
        BACKWARD_RIGHT("Backward + Right"),
        BACKWARD_LEFT("Backward + Left"),
        ;

        override fun toString() = displayName
    }

    @ConfigOption(name = "Reset to Default", desc = "Reset all chroma settings to the default.")
    @ConfigEditorButton(buttonText = "Reset")
    val resetSettings: Runnable = Runnable { ChromaManager.resetChromaSettings() }

    companion object {
        fun defaultColors() = mutableListOf(
            ChromaColour.fromStaticRGB(255, 64, 64, 255),
            ChromaColour.fromStaticRGB(255, 159, 64, 255),
            ChromaColour.fromStaticRGB(255, 255, 64, 255),
            ChromaColour.fromStaticRGB(64, 255, 64, 255),
            ChromaColour.fromStaticRGB(64, 64, 255, 255),
            ChromaColour.fromStaticRGB(89, 32, 130, 255),
            ChromaColour.fromStaticRGB(168, 64, 255, 255),
        )
    }
}
