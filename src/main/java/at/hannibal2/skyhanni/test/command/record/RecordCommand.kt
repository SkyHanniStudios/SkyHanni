package at.hannibal2.skyhanni.test.command.record

import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.config.commands.brigadier.LiteralCommandBuilder
import at.hannibal2.skyhanni.config.features.dev.RecordCommandConfig
import at.hannibal2.skyhanni.events.minecraft.KeyPressEvent
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import kotlin.time.Duration.Companion.seconds

/**
 * Base of every record command: the recording window, its command, keybind, overlay and clipboard export.
 */
abstract class RecordCommand(
    private val onlyOnSkyblock: Boolean = true,
    protected val commonName: String,
    protected val commonNamePlural: String = StringUtils.pluralize(2, commonName),
) {
    protected abstract val config: RecordCommandConfig
    protected abstract val recordedCount: Int

    protected abstract fun buildDisplay(): List<Renderable>
    protected abstract fun export(): String

    protected open val aliases: List<String> get() = emptyList()
    protected open fun onRecordingStart() {}
    protected open fun onRecordingEnd() {}
    protected open fun LiteralCommandBuilder.registerExtras() {}

    private var lastKeyToggle: SimpleTimeMark = SimpleTimeMark.farPast()
    private var display: List<Renderable> = emptyList()
    private var cutOffTime = SimpleTimeMark.farPast()

    private val commandName = "shrecord$commonNamePlural"

    var isRecording = false
        private set

    protected val isActive get() = !cutOffTime.isInPast()

    private fun skyBlockCheck(): Boolean = if (onlyOnSkyblock && !SkyBlockUtils.inSkyBlock) {
        ChatUtils.userError("This command only works in SkyBlock!")
        false
    } else true

    private fun endRecording() {
        if (!isRecording) ChatUtils.userError("Nothing to end")
        else cutOffTime = SimpleTimeMark.now()
    }

    private fun tryStartRecording(durSec: Int? = null) {
        if (!skyBlockCheck()) return
        if (isRecording) return ChatUtils.userError(
            "§cStill recording §e$commonNamePlural§c, wait for the other recording to complete before starting a new one, " +
                "or type §e/$commandName end §cto end it prematurely",
        )

        isRecording = true
        onRecordingStart()
        cutOffTime = if (durSec != null) {
            ChatUtils.chat("§eNow started recording §a$commonNamePlural §efor §b${durSec}s")
            durSec.seconds.fromNow()
        } else {
            ChatUtils.chat("§eNow started recording $commonNamePlural §euntil manually ended")
            SimpleTimeMark.farFuture()
        }
    }

    private fun tryPutRecordedInClipboard() {
        // The function must run after cutOffTime has passed to ensure thread safety
        if (cutOffTime.passedSince() <= 0.1.seconds) return

        OSUtils.copyToClipboard(export())
        ChatUtils.chat("§b$recordedCount §a$commonNamePlural §ecopied into the clipboard!")
        onRecordingEnd()
        isRecording = false
    }

    // <editor-fold desc="Event Handlers - handled/overriden by SkyHanniModule implementers">
    internal fun onDisconnect() {
        isRecording = false
    }

    internal fun onKeyPress(event: KeyPressEvent) {
        if (event.key != config.toggleKeybind) return
        if (lastKeyToggle.passedSince() < 1.seconds) return

        if (isRecording) endRecording()
        else tryStartRecording()
        lastKeyToggle = SimpleTimeMark.now()
    }

    internal fun onGuiRenderOverlay() {
        if (cutOffTime.isInPast()) return
        config.position.renderRenderables(display, posLabel = "Record $commonName log")
    }

    internal fun onTick() {
        if (!isRecording) return

        display = buildDisplay()
        tryPutRecordedInClipboard()
    }

    internal fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier(commandName) {
            description = "§eRecords the §a$commonNamePlural §efor the specified duration (in seconds) and copies it to the clipboard"
            category = DEVELOPER_TEST
            aliases = this@RecordCommand.aliases
            literalCallback("end") { endRecording() }
            registerExtras()
            argCallback("seconds", BrigadierArguments.integer()) { seconds ->
                tryStartRecording(seconds)
            }
            simpleCallback {
                tryStartRecording()
            }
        }
    }
    // </editor-fold>
}
