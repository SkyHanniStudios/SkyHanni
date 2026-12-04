package at.hannibal2.skyhanni.features.nether

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.data.model.TabWidgetType
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matchGroup
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.network.chat.Component

@SkyHanniModule
object VolcanoExplosivityDisplay {

    private val config get() = SkyHanniMod.feature.crimsonIsle
    private var display: Component = Component.empty()

    @HandleEvent(onlyOnIsland = CRIMSON_ISLE)
    private fun onWidgetUpdate(event: WidgetUpdateEvent<TabWidgetType.Volcano>) {
        if (!config.volcanoExplosivity) return

        display = if (event.isClear()) {
            Component.empty()
        } else TabWidget.VOLCANO.pattern.matchGroup(event.lines.first(), "status")?.let {
            componentBuilder {
                append("§bVolcano Explosivity§7: ")
                append(it)
            }
        } ?: Component.empty()
    }

    @HandleEvent(onlyOnIsland = CRIMSON_ISLE)
    private fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!config.volcanoExplosivity) return
        config.positionVolcano.renderRenderable(Renderable.text(display), posLabel = "Volcano Explosivity")
    }
}
