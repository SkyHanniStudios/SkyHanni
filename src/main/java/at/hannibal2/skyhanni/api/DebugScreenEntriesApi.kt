package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.SkyHanniMod
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer
import net.minecraft.client.gui.components.debug.DebugScreenEntry
import net.minecraft.world.level.Level
import net.minecraft.world.level.chunk.LevelChunk

//? if >= 26.4 {
import com.mojang.serialization.Lifecycle
import net.minecraft.client.core.registries.ClientRegistries
import net.minecraft.client.gui.components.debug.DebugGroup
import net.minecraft.core.RegistrationInfo
import net.minecraft.core.WritableRegistry
import net.minecraft.resources.ResourceKey
import net.minecraft.server.packs.repository.KnownPack
import java.util.Optional
//?} else {
/*import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.utils.PreInitFinishedEvent
import net.minecraft.client.gui.components.debug.DebugScreenEntries
*///?}

//? if < 26.4
//@SkyHanniModule
object DebugScreenEntriesApi {

    private data class Entry(
        val name: String,
        val condition: () -> Boolean,
        val lineBuilder: MutableList<String>.() -> Unit,
    )

    private val entries = mutableListOf<Entry>()
    private var registrationClosed = false

    //? if >= 26.4 {
    @JvmStatic
    fun registerSkyHanniDebugScreens(registry: WritableRegistry<DebugScreenEntry>) {
        closeRegistration()
        entries.forEach { registerDebugScreenEntry(registry, it) }
    }
    //?} else {
    /*@HandleEvent(priority = HandleEvent.LOW)
    private fun onPreInitFinished(event: PreInitFinishedEvent) {
        closeRegistration()
        entries.forEach(::registerDebugScreenEntry)
    }
    *///?}

    fun registerDebugScreenEntry(
        name: String,
        condition: () -> Boolean = { true },
        lineBuilder: MutableList<String>.() -> Unit,
    ) {
        check(!registrationClosed) { "Debug screen entries must be registered before initialization completes" }
        entries += Entry(name, condition, lineBuilder)
    }

    private fun closeRegistration() {
        check(!registrationClosed) { "Debug screen entry registration is already closed" }
        registrationClosed = true
    }

    //? if >= 26.4 {
    private fun registerDebugScreenEntry(registry: WritableRegistry<DebugScreenEntry>, entry: Entry) {
        val id = SkyHanniMod.id(entry.name)
        registry.register(
            ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, id),
            object : DebugScreenEntry {
                override fun display(
                    displayer: DebugScreenDisplayer,
                    level: Level?,
                    clientChunk: LevelChunk?,
                    serverChunk: LevelChunk?,
                ) {
                    if (level == null || !entry.condition()) return
                    displayer.addToGroup(
                        DebugGroup.Builder.titled(id.path).build(),
                        buildList(entry.lineBuilder)
                    )
                }

                override fun isAllowed(reducedDebugInfo: Boolean) = true
            },
            RegistrationInfo(
                Optional.of(KnownPack("skyhanni", entry.name, SkyHanniMod.VERSION)),
                Lifecycle.stable()
            )
        )
    }
    //? } else {
    /*private fun registerDebugScreenEntry(entry: Entry) {
        val id = SkyHanniMod.id(entry.name)
        DebugScreenEntries.register(
            id,
            object : DebugScreenEntry {
                override fun display(
                    displayer: DebugScreenDisplayer,
                    level: Level?,
                    clientChunk: LevelChunk?,
                    serverChunk: LevelChunk?,
                ) {
                    if (level == null || !entry.condition()) return
                    displayer.addToGroup(id, buildList(entry.lineBuilder))
                }

                override fun isAllowed(reducedDebugInfo: Boolean) = true
            }
        )
    }
    *///?}
}
