package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.config.core.config.Position
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class RecorderConfig {
    @Expose
    @ConfigOption(name = "Enabled", desc = "Open chest menus as the recorder screen, with the recorder panel and §e/shrecorder§7.")
    @ConfigEditorBoolean
    val enabled: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigLink(owner = RecorderConfig::class, field = "enabled")
    val position: Position = Position(20, 20)

    @Expose
    @ConfigLink(owner = RecorderConfig::class, field = "enabled")
    val progressPosition: Position = Position(20, 120)

    @Expose
    @ConfigOption(name = "Kept Sessions", desc = "How many recorder sessions stay in the recorder file.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 20f, minStep = 1f)
    var keptSessions: Int = 5

    @Expose
    @ConfigOption(name = "Record World", desc = "Record deployed deployables seen in the world while the recorder is enabled.")
    @ConfigEditorBoolean
    var recordWorld: Boolean = true

    @Expose
    @ConfigOption(name = "Preview Scale", desc = "Scale of the animated preview in the recorder panel.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 6f, minStep = 1f)
    var previewScale: Float = 2f
}
