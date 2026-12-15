package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.api.skyblockapi.DataSource
import com.google.gson.annotations.Expose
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
    var hypixelPackets: DataSource = DataSource.SKYHANNI

    @Expose
    @ConfigOption(
        name = "Cold and Heat",
        desc = "Which implementation tracks cold in the Glacite areas and heat in the Crystal Hollows.",
    )
    @ConfigEditorDropdown
    var climate: DataSource = DataSource.SKYHANNI
}
