package at.hannibal2.skyhanni.config.features.rift.area.mirrorverse.danceroomhelper.danceroomformatting

import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorText
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class DanceRoomFormattingConfig {
    @Expose
    @ConfigOption(name = "Now", desc = "Formatting for \"Now:\"")
    @ConfigEditorText
    val now: Property<String> = Property.of("&7Now:")

    @Expose
    @ConfigOption(name = "Next", desc = "Formatting for \"Next:\"")
    @ConfigEditorText
    val next: Property<String> = Property.of("&7Next:")

    @Expose
    @ConfigOption(name = "Later", desc = "Formatting for \"Later:\"")
    @ConfigEditorText
    val later: Property<String> = Property.of("&7Later:")

    @Expose
    @ConfigOption(name = "Color Option", desc = "")
    @Accordion
    val color: ColorConfig = ColorConfig()
}
