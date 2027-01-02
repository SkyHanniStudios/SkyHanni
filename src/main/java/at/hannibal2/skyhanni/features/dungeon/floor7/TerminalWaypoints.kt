package at.hannibal2.skyhanni.features.dungeon.floor7

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.dungeon.DungeonBossApi.bossPhase
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.EnumUtils.isAnyOf
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled

@SkyHanniModule
object TerminalWaypoints {

    private val config get() = SkyHanniMod.feature.dungeon.terminalWaypoints

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return

        for (term in TerminalInfo.entries) {
            if (!term.phase.isCurrent()) continue
            if (term.unsolved) {
                event.drawWaypointFilled(term.location, config.inactiveColor.toColor(), seeThroughBlocks = true)
                event.drawDynamicText(term.location, term.text, 1.0)
            } else if (!config.removeActive)
                event.drawWaypointFilled(term.location, config.activeColor.toColor(), seeThroughBlocks = true)
        }
    }

    private fun isEnabled() = config.enabled && currentPhaseIsGoldor()

    private fun currentPhaseIsGoldor(): Boolean = bossPhase?.isAnyOf(F7_GOLDOR_1, F7_GOLDOR_2, F7_GOLDOR_3, F7_GOLDOR_4) ?: false
}
