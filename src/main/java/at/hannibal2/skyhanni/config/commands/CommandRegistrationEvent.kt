package at.hannibal2.skyhanni.config.commands

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.config.commands.CommandsRegistry.addToRegister
import at.hannibal2.skyhanni.config.commands.CommandsRegistry.hasUniqueName
import at.hannibal2.skyhanni.config.commands.brigadier.BaseBrigadierBuilder
import at.hannibal2.skyhanni.config.commands.brigadier.CommandData
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import com.mojang.brigadier.CommandDispatcher
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource

@PrimaryFunction("onCommandRegistration")
class CommandRegistrationEvent(
    val dispatcher: CommandDispatcher<FabricClientCommandSource>,
) : SkyHanniEvent() {
    val commands: List<CommandData>
        field = mutableListOf<CommandData>()

    // TODO: Make it possible to disable specific aliases via config
    fun registerBrigadier(name: String, builder: BaseBrigadierBuilder.() -> Unit) {
        val command = BaseBrigadierBuilder(name).apply(builder)
        command.hasUniqueName(commands)
        command.checkDescriptionAndCategory()
        command.addToRegister(dispatcher, commands)
    }

    private fun CommandData.checkDescriptionAndCategory() {
        require(descriptor.isNotEmpty() || category in CommandCategory.developmentCategories) {
            "The command '$name' has no required description"
        }
    }
}
