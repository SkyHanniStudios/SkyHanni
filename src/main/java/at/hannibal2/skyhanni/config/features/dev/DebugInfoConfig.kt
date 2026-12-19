package at.hannibal2.skyhanni.config.features.dev

import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDraggableList
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class DebugInfoConfig {

    @Expose
    @ConfigOption(name = "Chat Debug Output", desc = "Choose which subsystem debug messages may be sent to chat.")
    @Accordion
    val chatDebug: ChatDebugConfig = ChatDebugConfig()

    @Expose
    @ConfigOption(name = "Enabled Extra Information", desc = "Choose which additional information should be shown in item tooltips.")
    @ConfigEditorDraggableList
    val enabled: MutableList<DebugInfoCategory> = mutableListOf()

    fun isEnabled(category: DebugInfoCategory): Boolean = category in enabled
}
