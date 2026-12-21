package at.hannibal2.skyhanni.config.features.dungeon.spiritleap

import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.utils.InputKeys
import com.google.gson.annotations.Expose
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class SpiritLeapKeybindConfig {
    @Expose
    @ConfigOption(
        name = "Leap Keybinds",
        desc = "Enable or disable the Spirit Leap keybinds.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var enableKeybind = false

    @Expose
    @ConfigOption(
        name = "Display Keybind Hints",
        desc = "Show keybind hints to indicate which key to press for leap menu."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var showKeybindHint = false

    @Expose
    @ConfigOption(
        name = "Keybind: First Target",
        desc = "Keybind for teleporting to the first available Spirit Leap target.",
    )
    @ConfigEditorKeyMapping(defaultKey = InputConstants.KEY_1)
    val keybindOption1: Property<InputConstants.Key> = Property.of(InputKeys.KEY_1)

    @Expose
    @ConfigOption(
        name = "Keybind: Second Target",
        desc = "Keybind for teleporting to the second available Spirit Leap target.",
    )
    @ConfigEditorKeyMapping(defaultKey = InputConstants.KEY_2)
    val keybindOption2: Property<InputConstants.Key> = Property.of(InputKeys.KEY_2)

    @Expose
    @ConfigOption(
        name = "Keybind: Third Target",
        desc = "Keybind for teleporting to the third available Spirit Leap target.",
    )
    @ConfigEditorKeyMapping(defaultKey = InputConstants.KEY_3)
    val keybindOption3: Property<InputConstants.Key> = Property.of(InputKeys.KEY_3)

    @Expose
    @ConfigOption(
        name = "Keybind: Fourth Target",
        desc = "Keybind for teleporting to the fourth available Spirit Leap target.",
    )
    @ConfigEditorKeyMapping(defaultKey = InputConstants.KEY_4)
    val keybindOption4: Property<InputConstants.Key> = Property.of(InputKeys.KEY_4)
}
