package at.hannibal2.skyhanni.test.command

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.StringUtils.stripHypixelMessage
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.compat.addChatMessageToChat
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import at.hannibal2.skyhanni.utils.compat.unformattedTextCompat
import at.hannibal2.skyhanni.utils.compat.unformattedTextForChatCompat
import com.google.gson.JsonParser
import com.mojang.serialization.JsonOps
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization

@SkyHanniModule
object TestChatCommand {

    fun command(args: Array<String>) {
        if (args.isEmpty()) {
            val syntaxStrings = listOf(
                "§7Syntax: §e/shtestmessage §7<§echat message§7> [flags]",
                "   §7[-lines]§e: §7Split the message into multiple by newlines",
                "   §7[-complex]§e: §7Parse the message as a JSON chat component",
                "   §7[-clipboard]§e: §7Read the message from the clipboard",
                "   §7[-s]§e: §7Hide the testing message",
            )
            ChatUtils.userError("Specify a chat message to test!\n${syntaxStrings.joinToString("\n")}")
            return
        }

        SkyHanniMod.launchCoroutine("test chat command") {
            val mutArgs = args.toMutableList()
            val multiLines = mutArgs.remove("-lines")
            val isComplex = mutArgs.remove("-complex")
            // can't use multi lines without clipboard
            val isClipboard = mutArgs.remove("-clipboard") || multiLines
            val isSilent = mutArgs.remove("-s")
            val text = if (isClipboard) {
                OSUtils.readFromClipboard() ?: return@launchCoroutine ChatUtils.userError("Clipboard does not contain a string!")
            } else mutArgs.joinToString(" ")
            if (multiLines) {
                for (line in text.split("\n")) {
                    extracted(isComplex, line, isSilent)
                }
            } else {
                extracted(isComplex, text, isSilent)
            }
        }
    }

    private fun extracted(isComplex: Boolean, text: String, isSilent: Boolean) {
        val component = if (isComplex) {
            try {
                ComponentSerialization.CODEC.decode(JsonOps.INSTANCE, JsonParser.parseString(text)).getOrThrow().first
            } catch (_: Exception) {
                ChatUtils.userError("Please provide a valid JSON chat component (either in the command or via -clipboard)")
                return
            }
        } else {
            text.replace("&", "§").asComponent()
        }

        SkyHanniLogger.logger.info(
            """
            Component unformatted: ${component.unformattedTextCompat()}
            Component unformatted for chat: ${component.unformattedTextForChatCompat()}
            Component style: ${component.style}
            Component siblings: ${component.siblings}
            Component: $component
            """.trimIndent()
        )

        val rawText = component.formattedTextCompat().stripHypixelMessage().replace("§", "&").replace("\n", "\\n")
        if (!isSilent) ChatUtils.chat("Testing message: §7$rawText", prefixColor = "§a")

        test(component)
    }

    private fun test(componentText: Component) {
        // the fabric event will pick up on the message so it goes through the normal chat event
        addChatMessageToChat(componentText, true)
    }

    @HandleEvent
    fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shtestmessage") {
            description = "Sends a custom chat message client side in the chat"
            category = CommandCategory.DEVELOPER_TEST
            legacyCallbackArgs { command(it) }
        }
    }
}
