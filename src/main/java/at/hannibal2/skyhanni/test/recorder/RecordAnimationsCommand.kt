package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.config.commands.brigadier.LiteralCommandBuilder
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.test.TestExportTools
import at.hannibal2.skyhanni.test.command.record.RecordCommand
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable

/**
 * The animation recorder as a record command. A recording opens chest menus as the recorder screen and records previews.
 */
@SkyHanniModule
object RecordAnimationsCommand : RecordCommand(commonName = "animation") {

    override val config get() = DevApi.config.debug.recordAnimations
    override val recordedCount get() = SubjectRecorder.sessionSubjectCount

    override fun onRecordingStart() = RecorderSessions.start()

    override fun onRecordingEnd() = RecorderSessions.stop()

    override fun buildDisplay(): List<Renderable> = RecorderProgress.lines

    override fun export(): String = SubjectRecorder.export()

    override fun LiteralCommandBuilder.registerExtras() {
        literalCallback("head") {
            whileRecording { report(SubjectRecorder.recordHead(), "Recording your own helmet.", "No player to record.") }
        }
        literal("player") {
            argCallback("name", BrigadierArguments.string()) { name ->
                whileRecording {
                    report(SubjectRecorder.recordPlayer(name), "Recording the helmet of §e$name§e.", "No loaded player is named $name.")
                }
            }
        }
        literalCallback("pets") {
            whileRecording { ChatUtils.chat("Recording pets in the world. §b${SubjectRecorder.recordPets()}§e detected now.") }
        }
        literalCallback("clear") {
            RecorderSessions.clearStored()
            ChatUtils.chat("Dropped §b${SubjectRecorder.clearStored()}§e recorded subjects and every stored session from disk.")
        }
        literalCallback("status") { ChatUtils.chat(statusLine()) }
        literal("dump") { registerDumps() }
    }

    private fun LiteralCommandBuilder.registerDumps() {
        literalCallback("menu") {
            report(RecorderSessions.dumpMenu(), "Open menu written into the recorder session.", "No menu is open in a running recording.")
        }
        literalCallback("session") {
            report(RecorderSessions.dumpSession(), "Recorder session saved.", "No recording is running.")
        }
        literalCallback("stream") {
            val stream = RecorderSessions.openStream() ?: return@literalCallback ChatUtils.userError("No menu is open.")
            ClipboardUtils.copyToClipboardAsync(TestExportTools.toJson(TestExportTools.MenuStreams, stream))
            ChatUtils.chat("Change stream copied: §b${stream.records.size}§e records after the first content.")
        }
        literalCallback("graph") {
            val session = RecorderSessions.session ?: return@literalCallback ChatUtils.userError("No recording is running.")
            ClipboardUtils.copyToClipboardAsync(SessionGraphExport.toDot(session))
            ChatUtils.chat("Session graph copied as Graphviz DOT: §b${session.nodes.size}§e menus.")
        }
    }

    private fun whileRecording(action: () -> Unit) {
        if (isRecording) action() else ChatUtils.userError("No animation recording is running. Start one with §e/shrecordanimations§c.")
    }

    private fun report(done: Boolean, success: String, failure: String) {
        if (done) ChatUtils.chat(success) else ChatUtils.userError(failure)
    }

    private fun statusLine(): String {
        val storage = SkyHanniMod.recorderStorage
        val stored = "§b${storage.sessions.size}§e stored sessions, §b${storage.subjects.size}§e stored subjects"
        val session = RecorderSessions.session ?: return "§eNo animation recording. $stored."
        val age = session.startedAt.passedSince().inWholeMinutes
        return "§eRecording for §b$age§e min: §b${session.nodes.size}§e nodes, " +
            "§b${session.transitions.size}§e transitions, §b${SubjectRecorder.sessionSubjectCount}§e subjects. $stored."
    }
}
