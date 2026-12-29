package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.events.TabListLineRenderEvent
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import net.minecraft.client.gui.components.PlayerTabOverlay
import net.minecraft.network.chat.Component
import kotlin.reflect.KProperty

fun <T> tabListGuarded(block: (PlayerTabOverlay) -> T): T {
    tabListGuard = true
    try {
        return block(MinecraftCompat.hud.tabList)
    } finally {
        tabListGuard = false
    }
}

private var tabListGuard by object : ThreadLocal<Boolean>() {
    override fun initialValue(): Boolean {
        return false
    }
}

operator fun <T> ThreadLocal<T>.setValue(t: Any?, property: KProperty<*>, any: T) {
    this.set(any)
}

operator fun <T> ThreadLocal<T>.getValue(t: Any?, property: KProperty<*>): T {
    return get()
}

fun getPlayerName(original: Component): Component {
    if (tabListGuard) return original
    val text = original.formattedTextCompat()
    val newText = TabListLineRenderEvent(text).apply { post() }.text
    return if (newText == text) original else newText.asComponent()
}
