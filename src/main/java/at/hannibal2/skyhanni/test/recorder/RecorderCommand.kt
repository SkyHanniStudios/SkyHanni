package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.test.TestExportTools
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.ConfigUtils.jumpToEditor

@SkyHanniModule
object RecorderCommand {

    private val config get() = DevApi.config.devTool.recorder

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shrecorder") {
            description = "Menu recorder: sessions, dumps and status"
            category = CommandCategory.DEVELOPER_DEBUG

            literal("session") {
                literalCallback("start") {
                    if (!checkEnabled()) return@literalCallback
                    RecorderSessions.start()
                    ChatUtils.chat("Recorder session started.")
                }
                literalCallback("stop") {
                    if (!checkEnabled()) return@literalCallback
                    if (RecorderSessions.stop()) ChatUtils.chat("Recorder session stopped and queued for saving.")
                    else ChatUtils.userError("No recorder session is running.")
                }
                literalCallback("clear") {
                    RecorderSessions.clearStored()
                    ChatUtils.chat("Stored recorder sessions dropped.")
                }
            }

            literal("dump") {
                literalCallback("menu") {
                    if (!checkEnabled()) return@literalCallback
                    if (RecorderSessions.dumpMenu()) ChatUtils.chat("Open menu written into the recorder session.")
                    else ChatUtils.userError("No menu is open in a running recorder session.")
                }
                literalCallback("session") {
                    if (!checkEnabled()) return@literalCallback
                    if (RecorderSessions.dumpSession()) ChatUtils.chat("Recorder session saved.")
                    else ChatUtils.userError("No recorder session is running.")
                }
                literalCallback("stream") {
                    if (!checkEnabled()) return@literalCallback
                    val stream = RecorderSessions.openStream()
                    if (stream == null) {
                        ChatUtils.userError("No menu is open.")
                        return@literalCallback
                    }
                    ClipboardUtils.copyToClipboardAsync(TestExportTools.toJson(TestExportTools.MenuStreams, stream))
                    ChatUtils.chat("Change stream copied: §b${stream.records.size}§e records after the first content.")
                }
                literalCallback("graph") {
                    val session = RecorderSessions.session
                    if (session == null) {
                        ChatUtils.userError("No recorder session is running.")
                        return@literalCallback
                    }
                    ClipboardUtils.copyToClipboardAsync(SessionGraphExport.toDot(session))
                    ChatUtils.chat("Session graph copied as Graphviz DOT: §b${session.nodes.size}§e menus.")
                }
            }

            literal("record") {
                literalCallback("head") {
                    if (!checkEnabled()) return@literalCallback
                    if (SubjectRecorder.recordHead()) ChatUtils.chat("Recording your own helmet.")
                    else ChatUtils.userError("No player to record.")
                }
                literal("player") {
                    arg("name", BrigadierArguments.string()) { nameArg ->
                        callback {
                            if (!checkEnabled()) return@callback
                            val name = getArg(nameArg)
                            if (SubjectRecorder.recordPlayer(name)) ChatUtils.chat("Recording the helmet of §e$name§e.")
                            else ChatUtils.userError("No loaded player is named $name.")
                        }
                    }
                }
                literalCallback("pets") {
                    if (!checkEnabled()) return@literalCallback
                    val count = SubjectRecorder.recordPets()
                    ChatUtils.chat("Recording pets in the world. §b$count§e detected now.")
                }
                literalCallback("stop") {
                    val count = SubjectRecorder.stop()
                    if (count == 0) ChatUtils.userError("No subject with frames in this session.")
                    else ChatUtils.chat("Recording stopped. §b$count§e subjects copied to the clipboard.")
                }
                literalCallback("clear") {
                    ChatUtils.chat("Dropped §b${SubjectRecorder.clearStored()}§e recorded subjects from disk.")
                }
            }

            literalCallback("status") {
                ChatUtils.chat(statusLine())
            }

            simpleCallback {
                ChatUtils.chat("§e/shrecorder session <start|stop|clear>", prefix = false)
                ChatUtils.chat("§e/shrecorder dump <menu|session|stream|graph>", prefix = false)
                ChatUtils.chat("§e/shrecorder record <head|player <name>|pets|stop|clear>", prefix = false)
                ChatUtils.chat("§e/shrecorder status", prefix = false)
            }
        }
    }

    private fun checkEnabled(): Boolean {
        if (config.enabled.get()) return true
        ChatUtils.clickableChat(
            "The recorder is disabled. Click here to enable it in the dev tool config!",
            onClick = { config::enabled.jumpToEditor() },
            hover = "Click to open the dev tool config",
            replaceSameMessage = true,
        )
        return false
    }

    private fun statusLine(): String {
        val storage = SkyHanniMod.recorderStorage
        val stored = "§b${storage.sessions.size}§e stored sessions, §b${storage.subjects.size}§e stored subjects"
        val session = RecorderSessions.session ?: return "§eNo recorder session. $stored."
        val age = session.startedAt.passedSince().inWholeMinutes
        return "§eRecorder session running for §b$age§e min: §b${session.nodes.size}§e nodes, " +
            "§b${session.transitions.size}§e transitions, §b${SubjectRecorder.sessionSubjectCount}§e subjects. $stored."
    }
}
