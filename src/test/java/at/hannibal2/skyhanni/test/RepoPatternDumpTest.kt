package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.skyhannimodule.LoadedModules
import at.hannibal2.skyhanni.utils.repopatterns.RepoPatternManager
import org.junit.jupiter.api.Test
import java.io.File

class RepoPatternDumpTest {

    @Test
    fun `dump repo patterns`() {
        val label = requiredProperty(LABEL_PROPERTY)
        val file = File(requiredProperty(FILE_PROPERTY))
        check(LoadedModules.modules.isNotEmpty()) { "No modules were loaded" }
        RepoPatternManager.dump(label, file)
    }

    private fun requiredProperty(name: String): String = System.getProperty(name) ?: error("System property $name is not set")

    companion object {
        private const val LABEL_PROPERTY = "skyhanni.regexDump.label"
        private const val FILE_PROPERTY = "skyhanni.regexDump.file"
    }
}
