package at.hannibal2.skyhanni

import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents

class SkyHanniModLoader : ModInitializer {

    override fun onInitialize() {
        SkyHanniMod.preInit()
        ClientLifecycleEvents.CLIENT_STARTED.register {
            SkyHanniMod.init()
        }
    }
}
