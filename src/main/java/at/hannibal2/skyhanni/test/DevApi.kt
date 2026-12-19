package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule

@SkyHanniModule
object DevApi {

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shdev") {
            description = "Opens SkyHanni developer settings."
            category = CommandCategory.DEVELOPER_DEBUG
            simpleCallback {
                DevConfigGuiManager.open()
            }
        }
    }
}
