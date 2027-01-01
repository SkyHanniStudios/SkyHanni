package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator.at
import at.hannibal2.skyhanni.data.repo.AbstractRepoConfig
import at.hannibal2.skyhanni.data.repo.AbstractRepoLocationConfig
import at.hannibal2.skyhanni.data.repo.SkyHanniRepoManager
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import com.google.gson.JsonPrimitive
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorText
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import org.jetbrains.annotations.VisibleForTesting

class RepositoryConfig : AbstractRepoConfig {
    @Expose
    @ConfigOption(
        name = "Repo Auto Update",
        desc = "Update the repository on every startup and try to auto fix bugs.\n" +
            "§cOnly disable this if you know what you are doing!",
    )
    @ConfigEditorBoolean
    override var repoAutoUpdate: Boolean = true

    @ConfigOption(name = "Update Repo Now", desc = "Update your repository to the latest version")
    @ConfigEditorButton(buttonText = "Update")
    override val updateRepo: Runnable = Runnable { SkyHanniRepoManager.updateRepo("config button") }

    @Expose
    @ConfigOption(name = "Repository Location", desc = "")
    @Accordion
    override val location: RepositoryLocation = RepositoryLocation()

    class RepositoryLocation : AbstractRepoLocationConfig {
        @ConfigOption(name = "Reset Repository Location", desc = "Reset your repository location to the default.")
        @ConfigEditorButton(buttonText = "Reset")
        val resetRepoLocation: Runnable = Runnable { reset() }

        @Expose
        @ConfigOption(name = "Repository User", desc = "The Repository User, default: SkyHanniStudios")
        @ConfigEditorText
        override var user: String = "SkyHanniStudios"

        @Expose
        @ConfigOption(name = "Repository Name", desc = "The Repository Name, default: SkyHanni-Data")
        @ConfigEditorText
        override var repoName: String = "SkyHanni-Data"

        @Expose
        @ConfigOption(name = "Repository Branch", desc = "The Repository Branch, default: main")
        @ConfigEditorText
        override var branch: String = "main"

        @Transient
        override val defaultUser = "SkyHanniStudios"

        @Transient
        override val defaultRepoName = "SkyHanni-Data"

        @Transient
        override val defaultBranch = "main"

        @SkyHanniModule
        companion object {
            @HandleEvent
            @VisibleForTesting
            @Suppress("PrivateEventListener")
            internal fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
                // The repo moved from hannibal002 to SkyHanniStudios. Only that owner is replaced, any other
                // owner stays.
                event.transform(148, "dev.repo.location.user") { element ->
                    val owner = element.takeIf { it.isJsonPrimitive }?.asString
                    if (owner.equals("hannibal002", ignoreCase = true)) JsonPrimitive("SkyHanniStudios") else element
                }
                // Only the official repo has the new name, a fork under another owner keeps its own.
                event.transform(153, "dev.repo.location.repoName") { element ->
                    val owner = event.old.at("dev.repo.location.user".split("."), false)?.takeIf { it.isJsonPrimitive }?.asString
                    val repoName = element.takeIf { it.isJsonPrimitive }?.asString
                    val isOfficialRepo = owner.equals("SkyHanniStudios", ignoreCase = true) &&
                        repoName.equals("SkyHanni-REPO", ignoreCase = true)
                    if (isOfficialRepo) JsonPrimitive("SkyHanni-Data") else element
                }
            }
        }
    }
}
