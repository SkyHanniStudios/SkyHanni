package at.hannibal2.skyhanni.config.features.inventory.customwardrobe

import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.utils.InputKeys
import com.google.gson.annotations.Expose
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class CustomWardrobeConfig {
    @Expose
    @ConfigOption(name = "Enable", desc = "Enable the Custom Wardrobe GUI.")
    @ConfigEditorBoolean
    @FeatureToggle
    val enabled: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(name = "Follow mouse", desc = "Whether the \"players\" follow the movement of the mouse.")
    @ConfigEditorBoolean
    var eyesFollowMouse: Boolean = true

    @Expose
    @ConfigOption(name = "Animate Skins", desc = "When a skin is animated, plays the animation in the gui.")
    @ConfigEditorBoolean
    val animatedSkins: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(name = "Hide Empty Slots", desc = "Hide wardrobe slots with no armor.")
    @ConfigEditorBoolean
    val hideEmptySlots: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Hide Locked Slots", desc = "Hide locked wardrobe slots.")
    @ConfigEditorBoolean
    val hideLockedSlots: Property<Boolean> = Property.of(false)

    @Expose
    var onlyFavorites: Boolean = false

    @Expose
    @ConfigOption(name = "Estimated Value", desc = "Show a §2$ §rsign you can hover to see the wardrobe slot value.")
    @ConfigEditorBoolean
    val estimatedValue: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(
        name = "Loading text",
        desc = "Show a \"§cLoading...§r\" text when the wardrobe page hasn't fully loaded in yet."
    )
    @ConfigEditorBoolean
    val loadingText: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(
        name = "Armor Tooltip Keybind",
        desc = "Only show the lore of the item hovered when holding a keybind."
    )
    @ConfigEditorBoolean
    val showTooltipOnlyKeybind: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Tooltip Keybind", desc = "Press this key to show the item tooltip.")
    @ConfigEditorKeyMapping(defaultKey = InputConstants.KEY_LSHIFT)
    var tooltipKeybind = InputKeys.KEY_LSHIFT

    @Expose
    @ConfigOption(name = "Show REI Items", desc = "Enables showing the REI item list from Firmament while in the custom wardrobe.")
    @ConfigEditorBoolean
    val showReiItems: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(name = "Colors", desc = "Change the color settings.")
    @Accordion
    val color: ColorConfig = ColorConfig()

    @Expose
    @ConfigOption(name = "Spacing", desc = "")
    @Accordion
    val spacing: SpacingConfig = SpacingConfig()

    @Expose
    @ConfigOption(name = "Keybinds", desc = "")
    @Accordion
    val keybinds: KeybindConfig = KeybindConfig()
}
