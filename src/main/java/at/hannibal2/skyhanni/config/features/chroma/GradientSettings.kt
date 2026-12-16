package at.hannibal2.skyhanni.config.features.chroma

import at.hannibal2.skyhanni.utils.KSerializable
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.ChromaColour
import me.owdding.chroma.gradient.PrideShader
import me.owdding.chroma.gradient.util.GradientDirection

@KSerializable
data class GradientSettings(
    @Expose val width: Float,
    @Expose val speed: Float,
    @Expose val direction: GradientDirection,
    @Expose val colors: List<ChromaColour>,
) {

    companion object {
        @Suppress("StorageNeedsExpose")
        val DEFAULT = GradientSettings(
            width = 30f,
            speed = 6f,
            direction = GradientDirection.UP_RIGHT,
            colors = listOf(
                ChromaColour.fromStaticRGB(255, 64, 64, 255),
                ChromaColour.fromStaticRGB(255, 159, 64, 255),
                ChromaColour.fromStaticRGB(255, 255, 64, 255),
                ChromaColour.fromStaticRGB(64, 255, 64, 255),
                ChromaColour.fromStaticRGB(64, 64, 255, 255),
                ChromaColour.fromStaticRGB(89, 32, 130, 255),
                ChromaColour.fromStaticRGB(168, 64, 255, 255),
            )
        )
    }
}
