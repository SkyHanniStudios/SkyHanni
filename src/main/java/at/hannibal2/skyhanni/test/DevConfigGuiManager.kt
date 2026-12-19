package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.api.DevConfigAccess
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.dev.DevConfig
import at.hannibal2.skyhanni.events.ConfigLoadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.KeyboardManager
import io.github.notenoughupdates.moulconfig.gui.MoulConfigEditor
import io.github.notenoughupdates.moulconfig.processor.BuiltinMoulConfigGuis
import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor

@SkyHanniModule
object DevConfigGuiManager {

    private var editor: MoulConfigEditor<DevConfig>? = null

    fun getEditorInstance(): MoulConfigEditor<DevConfig> {
        editor?.let { return it }
        val processor = MoulConfigProcessor(DevConfigAccess.config)
        BuiltinMoulConfigGuis.addProcessors(processor)
        KeyboardManager.injectConfigProcessor(processor)
        val driver = ConfigProcessorDriver(processor)
        driver.warnForPrivateFields = false
        driver.processConfig(DevConfigAccess.config)
        return MoulConfigEditor(processor).also { editor = it }
    }

    fun open() {
        ConfigUtils.openEditor(getEditorInstance())
    }

    @HandleEvent(ConfigLoadEvent::class)
    private fun onConfigLoad() {
        editor = null
    }
}
