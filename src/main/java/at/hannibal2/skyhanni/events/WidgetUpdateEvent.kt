package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.EnumTypedSkyHanniEvent
import at.hannibal2.skyhanni.data.model.TabWidgetType
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import net.minecraft.network.chat.Component

/** The events get send on change of the widget and on island switch */
@PrimaryFunction("onWidgetUpdate")
class WidgetUpdateEvent<W : TabWidgetType>(
    widgetType: W,
    val lines: List<Component>,
) : EnumTypedSkyHanniEvent<W>(widgetType) {

    val widget by lazy { widgetType.entry }
    val cleanLines by lazy { lines.map { it.string.removeColor() } }

    fun isClear() = lines.isEmpty()
}
