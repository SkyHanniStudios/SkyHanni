package at.hannibal2.skyhanni.test.api

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer
import net.minecraft.client.gui.components.debug.DebugScreenEntries
import net.minecraft.client.gui.components.debug.DebugScreenEntry
import net.minecraft.world.level.Level
import net.minecraft.world.level.chunk.LevelChunk

@SkyHanniModule
object DebugScreenEntriesApi {

    @PrimaryFunction("onDebugScreenEntryRegistration")
    class DebugScreenEntryRegistrationEvent internal constructor() : SkyHanniEvent() {
        fun registerDebugScreenEntry(
            name: String,
            condition: () -> Boolean = { true },
            lineBuilder: MutableList<String>.() -> Unit,
        ) = DebugScreenEntriesApi.registerDebugScreenEntry(name, condition, lineBuilder)
    }

    @HandleEvent(priority = HandleEvent.LOW)
    private fun onPreInitFinished() {
        runCatching { DebugScreenEntryRegistrationEvent().post() }.onFailure { error ->
            ErrorManager.crashInDevEnv("Error while registering debug screen entries") { error }
        }
    }

    private fun registerDebugScreenEntry(
        name: String,
        condition: () -> Boolean,
        lineBuilder: MutableList<String>.() -> Unit,
    ) {
        val id = SkyHanniMod.id(name)
        DebugScreenEntries.register(
            id,
            object : DebugScreenEntry {
                override fun display(
                    displayer: DebugScreenDisplayer,
                    level: Level?,
                    clientChunk: LevelChunk?,
                    serverChunk: LevelChunk?,
                ) {
                    if (level == null || !condition()) return
                    displayer.addToGroup(id, buildList(lineBuilder))
                }

                override fun isAllowed(reducedDebugInfo: Boolean) = true
            },
        )
    }
}
