package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.test.SkyHanniDebugsAndTests
import net.minecraft.client.gui.components.debug.DebugScreenEntry
import net.minecraft.core.WritableRegistry

//? if >=26.4 {
object ClientRegistriesHook {
    fun registerSkyHanniDebugScreens(registry: WritableRegistry<DebugScreenEntry>) {
        SkyHanniDebugsAndTests.registerDebugScreensFromHook(registry)
    }
}
//? }
