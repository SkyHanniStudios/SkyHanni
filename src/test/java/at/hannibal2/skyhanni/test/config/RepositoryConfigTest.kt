package at.hannibal2.skyhanni.test.config

import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator.at
import at.hannibal2.skyhanni.config.features.dev.RepositoryConfig.RepositoryLocation
import com.google.gson.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RepositoryConfigTest {

    private val locationPath = "dev.repo.location".split(".")

    @Test
    fun `default repo name is migrated`() {
        assertEquals("SkyHanni-Data", migrateRepoName(user = "SkyHanniStudios", repoName = "SkyHanni-REPO"))
    }

    @Test
    fun `old repo name under another owner stays`() {
        assertEquals("SkyHanni-REPO", migrateRepoName(user = "SomeoneElse", repoName = "SkyHanni-REPO"))
    }

    @Test
    fun `custom repo name stays`() {
        assertEquals("CustomRepo", migrateRepoName(user = "SkyHanniStudios", repoName = "CustomRepo"))
    }

    private fun migrateRepoName(user: String, repoName: String): String? {
        val old = JsonObject()
        val location = old.at(locationPath, true) as JsonObject
        location.addProperty("user", user)
        location.addProperty("repoName", repoName)

        val event = ConfigUpdaterMigrator.ConfigFixEvent(
            old = old,
            new = JsonObject(),
            oldVersion = 152,
            movesPerformed = 0,
            dynamicPrefix = emptyMap(),
        )
        RepositoryLocation.onConfigFix(event)

        return event.new.at(locationPath + "repoName", false)?.asString
    }
}
