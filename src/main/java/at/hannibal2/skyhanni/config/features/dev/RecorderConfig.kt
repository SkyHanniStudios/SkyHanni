package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.config.NoConfigLink
import at.hannibal2.skyhanni.config.core.config.Position
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class RecorderConfig {
    @Expose
    @NoConfigLink
    val position: Position = Position(20, 20)

    @Expose
    @ConfigOption(name = "Kept Sessions", desc = "How many recorder sessions stay in the recorder file.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 20f, minStep = 1f)
    var keptSessions: Int = 5

    @Expose
    @ConfigOption(name = "Record World", desc = "Record deployed deployables seen in the world while an animation recording runs.")
    @ConfigEditorBoolean
    var recordWorld: Boolean = true

    @Expose
    @ConfigOption(name = "Preview Scale", desc = "Scale of the animated preview in the recorder panel.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 6f, minStep = 1f)
    var previewScale: Float = 2f
}
