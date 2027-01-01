package at.hannibal2.skyhanni.config.features.garden.visitor

import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.core.config.Position
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.SearchTag

class TimerConfig {
    @Expose
    @ConfigOption(
        name = "Visitor Timer",
        desc = "Timer for when the next visitor will appear, and a number for how many visitors are already waiting."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var enabled: Boolean = true

    @Expose
    @ConfigOption(
        name = "New Visitor Ping",
        desc = "Ping you when you are less than 10 seconds away from getting a new visitor.\n" +
            "§eUseful for getting Ephemeral Gratitudes during the Great Spook event."
    )
    @SearchTag("halloween")
    @ConfigEditorBoolean
    var newVisitorPing: Boolean = false

    @Expose
    @ConfigLink(owner = TimerConfig::class, field = "enabled")
    val position: Position = Position(-200, 40)
}
