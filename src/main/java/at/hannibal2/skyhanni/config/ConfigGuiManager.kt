package at.hannibal2.skyhanni.config

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.ConfigUtils
import io.github.notenoughupdates.moulconfig.gui.MoulConfigEditor

@SkyHanniModule
object ConfigGuiManager {

    private val widenConfig get() = SkyHanniMod.feature.gui.widenConfig

    @HandleEvent
    private fun onConfigLoad() {
        widenConfig.onToggle {
            getEditorInstance().wide = widenConfig.get()
        }
    }

    private var editor: MoulConfigEditor<SkyHanniConfig>? = null

    fun getEditorInstance() = editor ?: createEditorInstance().also { editor = it }

    internal fun resetEditorInstance() {
        editor = null
    }

    private fun createEditorInstance(): MoulConfigEditor<SkyHanniConfig> {
        val processor = SkyHanniMod.configManager.processor
        val editor = MoulConfigEditor(processor)
        editor.wide = widenConfig.get()
        return editor
    }

    fun openConfigGui(search: String? = null) {
        val editor = getEditorInstance()

        if (search != null) {
            editor.search(search)
        }
        ConfigUtils.openEditor(editor)
    }
}
