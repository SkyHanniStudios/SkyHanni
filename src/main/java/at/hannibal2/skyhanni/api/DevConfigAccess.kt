package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.config.features.dev.ChatDebugCategory
import at.hannibal2.skyhanni.config.features.dev.DebugConfig
import at.hannibal2.skyhanni.config.features.dev.DebugInfoConfig
import at.hannibal2.skyhanni.config.features.dev.DevConfig
import at.hannibal2.skyhanni.config.features.dev.DevSimulationConfig
import at.hannibal2.skyhanni.config.features.dev.DevToolsConfig
import at.hannibal2.skyhanni.config.features.dev.MainTogglesConfig

object DevConfigAccess {

    val config: DevConfig
        get() = SkyHanniMod.devConfig

    val mainToggles: MainTogglesConfig
        get() = config.mainToggles

    val infoToggles: DebugInfoConfig
        get() = config.infoToggles

    val simulation: DevSimulationConfig
        get() = config.simulation

    val tools: DevToolsConfig
        get() = config.tools

    val debug: DebugConfig
        get() = tools.debug

    val chatDebug
        get() = infoToggles.chatDebug

    fun isChatDebugEnabled(category: ChatDebugCategory): Boolean = chatDebug.isEnabled(category)
}
