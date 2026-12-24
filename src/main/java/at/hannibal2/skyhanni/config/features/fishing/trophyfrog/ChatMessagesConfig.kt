package at.hannibal2.skyhanni.config.features.fishing.trophyfrog

import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.features.fishing.trophy.TrophyChatMessagesConfig
import at.hannibal2.skyhanni.config.features.fishing.trophy.TrophyChatMessagesConfig.DesignFormat
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class ChatMessagesConfig : TrophyChatMessagesConfig {
    @Expose
    @ConfigOption(
        name = "Trophy Counter",
        desc = "Count Trophy Frog messages from chat and tells you how many you have found."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    override var enabled: Boolean = false

    @Expose
    @ConfigOption(
        name = "Trophy Counter Design",
        desc = "§fStyle 1: §72. §6§lGOLD §aLeap Frog\n" +
            "§fStyle 2: §bYou caught a §aLeap Frog §6§lGOLD§b. §7(2)\n" +
            "§fStyle 3: §bYou caught your 2nd §6§lGOLD §aLeap Frog§b."
    )
    @ConfigEditorDropdown
    override var design: DesignFormat = DesignFormat.STYLE_1

    @Expose
    @ConfigOption(
        name = "Show Total Amount",
        desc = "Show total amount of all rarities at the end of the chat message."
    )
    @ConfigEditorBoolean
    override var totalAmount: Boolean = false

    @Expose
    @ConfigOption(
        name = "Trophy Frog Info",
        desc = "Show information and stats about a Trophy Frog when hovering over a catch message in chat."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    override var tooltip: Boolean = true

    @Expose
    @ConfigOption(name = "Hide Repeated Catches", desc = "Delete past catches of the same Trophy Frog from chat.")
    @ConfigEditorBoolean
    @FeatureToggle
    override var duplicateHider: Boolean = false

    @Expose
    @ConfigOption(name = "Bronze Duplicates", desc = "Hide duplicate messages for bronze Trophy Frogs from chat.")
    @ConfigEditorBoolean
    override var bronzeHider: Boolean = false

    @Expose
    @ConfigOption(name = "Silver Duplicates", desc = "Hide duplicate messages for silver Trophy Frogs from chat.")
    @ConfigEditorBoolean
    override var silverHider: Boolean = false

    @Expose
    @ConfigOption(name = "Gold Alert", desc = "Send an alert upon catching a gold Trophy Frog.")
    @ConfigEditorBoolean
    @FeatureToggle
    override var goldAlert: Boolean = false

    @Expose
    @ConfigOption(name = "Diamond Alert", desc = "Send an alert upon catching a diamond Trophy Frog.")
    @ConfigEditorBoolean
    @FeatureToggle
    override var diamondAlert: Boolean = false

    @Expose
    @ConfigOption(name = "Play Sound Alert", desc = "Play a sound effect when rare Trophy Frogs are caught.")
    @ConfigEditorBoolean
    override var playSound: Boolean = true
}
