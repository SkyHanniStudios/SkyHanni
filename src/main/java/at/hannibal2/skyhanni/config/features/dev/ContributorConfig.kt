package at.hannibal2.skyhanni.config.features.dev

import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class ContributorConfig {
    @Expose
    @ConfigOption(name = "Fancy Contributors", desc = "Marks SkyHanni's contributors fancy in the tab list.")
    @ConfigEditorBoolean
    var fancyContributors: Boolean = true

    @Expose
    @ConfigOption(name = "Contributor Nametags", desc = "Makes SkyHanni contributors' nametags fancy too.")
    @ConfigEditorBoolean
    var contributorNametags: Boolean = true

    @Expose
    @ConfigOption(
        name = "Discover Contributor Message",
        desc = "Sends a chat message when you see a unique contributor.",
    )
    @ConfigEditorBoolean
    var discoverContributorMessage: Boolean = false

    @Expose
    @ConfigOption(
        name = "Contributor Fangirling Tracker",
        desc = "Tracks how many times you have been noticed as a contributor by a player.",
    )
    @ConfigEditorBoolean
    var contributorMentionTracker: Boolean = true

    @Expose
    @ConfigOption(name = "Flip Contributors", desc = "Make SkyHanni contributors appear upside down in the world.")
    @ConfigEditorBoolean
    var flipContributors: Boolean = true

    @Expose
    @ConfigOption(
        name = "Spin Contributors",
        desc = "Make SkyHanni contributors spin around when you are looking at them. Requires Flip Contributors.",
    )
    @ConfigEditorBoolean
    var rotateContributors: Boolean = false
}
