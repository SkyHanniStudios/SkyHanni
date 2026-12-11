package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer
import net.minecraft.client.gui.components.debug.DebugScreenEntry
import net.minecraft.world.level.Level
import net.minecraft.world.level.chunk.LevelChunk
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import net.minecraft.client.gui.components.debug.DebugScreenEntries

//? if >= 26.4 {
import com.mojang.serialization.Lifecycle
import net.minecraft.client.core.registries.BuiltInClientRegistries
import net.minecraft.client.core.registries.ClientRegistries
import net.minecraft.client.gui.components.debug.DebugEntryCategory
import net.minecraft.client.gui.components.debug.DebugGroups
import net.minecraft.core.RegistrationInfo
import net.minecraft.core.Registry
import net.minecraft.core.WritableRegistry
import net.minecraft.resources.ResourceKey
import net.minecraft.server.packs.repository.KnownPack
import java.util.Optional
//?}

@SkyHanniModule
object DebugScreenEntriesApi {

    @PrimaryFunction("onDebugScreenEntryRegistration")
    class DebugScreenEntryRegistrationEvent internal constructor(
        private val registerEntry: (String, () -> Boolean, MutableList<String>.() -> Unit) -> Unit,
    ) : SkyHanniEvent() {

        private var acceptingEntries = true

        fun registerDebugScreenEntry(
            name: String,
            condition: () -> Boolean = { true },
            lineBuilder: MutableList<String>.() -> Unit,
        ) {
            check(acceptingEntries) { "Debug screen entries can only be registered during registration event dispatch" }
            registerEntry(name, condition, lineBuilder)
        }

        internal fun close() {
            acceptingEntries = false
        }
    }

    @HandleEvent(priority = HandleEvent.LOW)
    private fun onPreInitFinished() {
        val event = DebugScreenEntryRegistrationEvent(::registerDebugScreenEntry)
        try {
            event.post()
        } catch (t: Throwable) {
            ErrorManager.crashInDevEnv("Error while registering debug screen entries") { t }
        } finally {
            event.close()
        }
    }

    //? if >= 26.4 {
    private fun registerDebugScreenEntry(
        name: String,
        condition: () -> Boolean,
        lineBuilder: MutableList<String>.() -> Unit,
    ) {
        val id = SkyHanniMod.id(name)
        val key = ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, id)
        Registry.register(
            BuiltInClientRegistries.DEBUG_SCREEN_ENTRY,
            key,
            object : DebugScreenEntry {
                override fun display(
                    displayer: DebugScreenDisplayer,
                    level: Level?,
                    clientChunk: LevelChunk?,
                    serverChunk: LevelChunk?,
                ) {
                    if (level == null || !condition()) return

                    displayer.addToGroup(
                        DebugGroups.MISC,
                        buildList(lineBuilder)
                    )
                }

                override fun isAllowed(reducedDebugInfo: Boolean) = true

                override fun category() = DebugEntryCategory.SCREEN_TEXT
            }
        )
    }
    //?} else {
    /*private fun registerDebugScreenEntry(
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
            }
        )
    }
    *///?}
}
