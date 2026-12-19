package at.hannibal2.skyhanni.config.features.dev

import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDraggableList
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class ChatDebugConfig {

    @Expose
    @ConfigOption(
        name = "Enabled Chat Debug Subsystems",
        desc = "Choose which subsystem debug messages may be sent to chat. The main debug toggle must also be enabled.",
    )
    @ConfigEditorDraggableList
    val enabled: MutableList<ChatDebugCategory> = mutableListOf()

    fun isEnabled(category: ChatDebugCategory): Boolean = category in enabled
}
