package at.hannibal2.skyhanni.test.command.record

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.events.minecraft.KeyPressEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.recorder.RecordAnimationsCommand

@SkyHanniModule
object RecordCommandManager {

    private val recorders: List<RecordCommand> = listOf(RecordSoundsCommand, RecordParticlesCommand, RecordAnimationsCommand)
    private val worldRecorders = recorders.filterIsInstance<RecordWorldCommand<*, *>>()

    @HandleEvent
    private fun onKeyPress(event: KeyPressEvent) = recorders.forEach { it.onKeyPress(event) }

    @HandleEvent
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) = worldRecorders.forEach { it.onRenderWorld(event) }

    @HandleEvent
    private fun onGuiRenderOverlay() = recorders.forEach { it.onGuiRenderOverlay() }

    @HandleEvent
    private fun onTick() = recorders.forEach { it.onTick() }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) = recorders.forEach { it.onCommandRegistration(event) }

    @HandleEvent
    private fun onDisconnect() = recorders.forEach { it.onDisconnect() }
}
