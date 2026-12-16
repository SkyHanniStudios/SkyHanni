package at.hannibal2.skyhanni.config.features.chroma

import at.hannibal2.skyhanni.config.ConfigEditorGradient
import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.features.chroma.ChromaManager
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorInfoText
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class ChromaConfig {
    @ConfigOption(name = "Chroma Preview", desc = "§${ChromaManager.CHROMA_PREVIEW_COLOR_CODE}Please star SkyHanni on GitHub!")
    @ConfigEditorInfoText(infoTitle = "Only in SkyBlock")
    val chromaPreview: Boolean = false

    @Expose
    @ConfigOption(name = "Enabled", desc = "Toggle SkyHanni's chroma.")
    @ConfigEditorBoolean
    @FeatureToggle
    val enabled: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Chroma Colors", desc = "Add, remove, and edit the colors used by the chroma gradient.")
    @ConfigEditorGradient
    val gradientSettings: Property<GradientSettings> = Property.of(GradientSettings.DEFAULT)

    @ConfigOption(name = "Reset to Default", desc = "Reset all chroma settings to the default.")
    @ConfigEditorButton(buttonText = "Reset")
    val resetSettings: Runnable = Runnable { ChromaManager.resetChromaSettings() }
}
