package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.api.skyblockapi.DataSourceChoice
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class DataSourcesConfig {

    @Expose
    @ConfigOption(
        name = "Hypixel Packets",
        desc = "Which implementation receives the Hypixel Mod API hello and location packets. " +
            "These decide whether you are on Hypixel, on SkyBlock and on which island.",
    )
    @ConfigEditorDropdown
    var hypixelPackets: DataSourceChoice = DataSourceChoice.DEFAULT

    @Expose
    @ConfigOption(
        name = "Cold and Heat",
        desc = "Which implementation tracks cold in the Glacite areas and heat in the Crystal Hollows.",
    )
    @ConfigEditorDropdown
    var climate: DataSourceChoice = DataSourceChoice.DEFAULT

    @Expose
    @ConfigOption(
        name = "Compare Sources",
        desc = "Reads every data domain from both implementations once per second and logs values that differ. " +
            "Needs §e/shdebug §rmode for the chat output.",
    )
    @ConfigEditorBoolean
    var compare: Boolean = false
}
