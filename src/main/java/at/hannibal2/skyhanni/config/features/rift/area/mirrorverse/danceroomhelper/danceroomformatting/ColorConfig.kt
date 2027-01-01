package at.hannibal2.skyhanni.config.features.rift.area.mirrorverse.danceroomhelper.danceroomformatting

import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorText
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class ColorConfig {
    @Expose
    @ConfigOption(name = "Move", desc = "Color for the Move instruction")
    @ConfigEditorText
    val move: Property<String> = Property.of("&e")

    @Expose
    @ConfigOption(name = "Stand", desc = "Color for the Stand instruction")
    @ConfigEditorText
    val stand: Property<String> = Property.of("&e")

    @Expose
    @ConfigOption(name = "Sneak", desc = "Color for the Sneak instruction")
    @ConfigEditorText
    val sneak: Property<String> = Property.of("&5")

    @Expose
    @ConfigOption(name = "Jump", desc = "Color for the Jump instruction")
    @ConfigEditorText
    val jump: Property<String> = Property.of("&b")

    @Expose
    @ConfigOption(name = "Punch", desc = "Color for the Punch instruction")
    @ConfigEditorText
    val punch: Property<String> = Property.of("&d")

    @Expose
    @ConfigOption(name = "Countdown", desc = "Color for the Countdown")
    @ConfigEditorText
    val countdown: Property<String> = Property.of("&f")

    @Expose
    @ConfigOption(name = "Default", desc = "Fallback color")
    @ConfigEditorText
    val fallback: Property<String> = Property.of("&f")
}
