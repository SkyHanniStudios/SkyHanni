package at.hannibal2.skyhanni.config.features.chroma

import at.hannibal2.skyhanni.config.ConfigEditorChromaColourList
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.ConfigOrder
import io.github.notenoughupdates.moulconfig.observer.Property
import me.owdding.chroma.gradient.util.GradientDirection

class ChromaColorSettings {
    @Expose
    @ConfigOption(name = "Width", desc = "Set the width of the chroma gradient.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 100f, minStep = 1f)
    val width: Property<Float> = Property.of(30f)

    @Expose
    @ConfigOption(name = "Speed", desc = "Set the animation speed of the chroma gradient.")
    @ConfigEditorSlider(minValue = 0f, maxValue = 20f, minStep = 0.1f)
    val speed: Property<Float> = Property.of(6f)

    @Expose
    @ConfigOption(name = "Direction", desc = "Choose the direction of the chroma gradient.")
    @ConfigEditorDropdown
    val direction: Property<GradientDirection> = Property.of(GradientDirection.UP_RIGHT)

    @Expose
    @ConfigOption(name = "Colors", desc = "Add, remove, edit, or reorder the colors in the gradient.")
    @ConfigEditorChromaColourList
    val colors: Property<List<ChromaColour>> = Property.of(DEFAULT_COLORS)

    companion object {
        val DEFAULT_COLORS = listOf(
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
