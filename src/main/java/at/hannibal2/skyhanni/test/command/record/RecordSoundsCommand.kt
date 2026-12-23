package at.hannibal2.skyhanni.test.command.record

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierUtils
import at.hannibal2.skyhanni.config.commands.brigadier.LiteralCommandBuilder
import at.hannibal2.skyhanni.events.PlaySoundEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.core.registries.BuiltInRegistries

@SkyHanniModule
object RecordSoundsCommand : RecordWorldCommand<PlaySoundEvent, String>(commonName = "sound") {

    override val config get() = DevApi.config.debug.recordSounds

    override val registerIgnoreBlock: LiteralCommandBuilder.() -> Unit = {
        argCallback(
            "sound_name",
            BrigadierArguments.string(),
            BrigadierUtils.dynamicSuggestionProvider { allSoundIds },
        ) {
            val soundName = it.trim()
            if (soundName.isEmpty()) {
                ChatUtils.chat("§cSound name cannot be empty")
                return@argCallback
            }
            handleIgnorable(soundName)
        }
    }

    override fun PlaySoundEvent.getTypeIdentifier() = soundName

    override fun PlaySoundEvent.formatForDisplay() =
        Renderable.text("§3$soundName §8p:$pitch §7v:$volume")

    override fun PlaySoundEvent.formatForWorldRender(): String {
        val volumeColor = when (volume) {
            in 0.0..0.25 -> "§c"
            in 0.25..0.5 -> "§6"
            else -> "§a"
        }
        return "§7P: §e${pitch.roundTo(2)} §7V: $volumeColor${volume.roundTo(2)}"
    }

    override fun PlaySoundEvent.shouldAcceptRecordableEvent(): Boolean = when {
        soundName == "game.player.hurt" && pitch == 0f && volume == 0f -> false // remove random useless sound
        soundName.isEmpty() -> false // sound with empty name aren't useful
        else -> if (MinecraftCompat.localPlayerExists) {
            distanceToPlayer // Need to call to initialize Lazy
            true
        } else false
    }

    // PlaySoundEvent.soundName strips the namespace prefix, so suggestions mirror that
    private val allSoundIds: List<String> by lazy {
        BuiltInRegistries.SOUND_EVENT.keySet()
            .map { it.toString().removePrefix("minecraft:") }
            .sorted()
    }

    @HandleEvent(priority = HandleEvent.LOWEST, receiveCancelled = true)
    private fun onPlaySound(event: PlaySoundEvent) = onRecordableEvent(event)

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(94, "dev.debug.trackSoundPosition", "dev.debug.trackSound.position")
        event.move(152, "dev.debug.trackSound", "dev.debug.recordSounds")
    }
}
