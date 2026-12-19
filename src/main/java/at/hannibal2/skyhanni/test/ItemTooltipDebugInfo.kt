package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.api.DevConfigAccess
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.dev.DebugInfoCategory
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.addAll
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty

@SkyHanniModule
object ItemTooltipDebugInfo {

    private val config get() = DevConfigAccess.infoToggles

    @HandleEvent(onlyOnSkyblock = true)
    private fun onShowInternalName(event: ToolTipTextEvent) {
        val itemStack = event.itemStack
        for (entry in DebugInfoCategory.entries) {
            if (!config.isEnabled(entry)) continue
            val lines = entry.getTooltipDetails(itemStack).takeIfNotEmpty() ?: continue
            event.toolTip.addAll(lines)
        }
    }
}
