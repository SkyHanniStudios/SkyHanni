package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.MessageSendToServerEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConfigUtils.jumpToEditor
import at.hannibal2.skyhanni.utils.LorenzColor.Companion.toLorenzColor
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.StringUtils.stripHypixelMessage
import at.hannibal2.skyhanni.utils.TimeUtils.ticks
import at.hannibal2.skyhanni.utils.chat.TextHelper
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.chat.TextHelper.onClick
import at.hannibal2.skyhanni.utils.chat.TextHelper.send
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.addChatMessageToChat
import at.hannibal2.skyhanni.utils.compat.append
import at.hannibal2.skyhanni.utils.compat.command
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import at.hannibal2.skyhanni.utils.compat.hover
import at.hannibal2.skyhanni.utils.compat.url
import at.hannibal2.skyhanni.utils.compat.withColor
import net.minecraft.ChatFormatting
import net.minecraft.client.multiplayer.ClientPacketListener
import net.minecraft.client.multiplayer.chat.GuiMessage
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import java.util.LinkedList
import java.util.Queue
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.fetchAndIncrement
import kotlin.reflect.KProperty0
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.times

private const val DEBUG_PREFIX = "[SkyHanni Debug] §7"
private const val USER_ERROR_PREFIX = "§c[SkyHanni] "
private const val CHAT_PREFIX = "[SkyHanni] "

@SkyHanniModule
object ChatUtils {

    // TODO log based on chat category (error, warning, debug, user error, normal)
    private val log = SkyHanniLogger("chat/mod_sent")
    var lastButtonClicked = 0L

    fun Component.hoverTextLines(): List<String> = buildList {
        addHoverTextLines(this@hoverTextLines)
    }

    private fun MutableList<String>.addHoverTextLines(component: Component) {
        component.hover?.formattedTextCompat()?.split("\n")?.let(::addAll)
        component.siblings.forEach { addHoverTextLines(it) }
    }

    /**
     * Sends a debug message to the chat and the console.
     * This is only sent if the debug feature is enabled.
     *
     * @param message The message to be sent
     *
     * @see DEBUG_PREFIX
     */
    fun debug(
        message: String,
        replaceSameMessage: Boolean = false,
    ) {
        if (SkyBlockUtils.debug && internalChat(DEBUG_PREFIX + message, replaceSameMessage)) {
            consoleLog("[Debug] $message")
        }
    }

    /**
     * Sends a message to the user that they did something incorrectly.
     * We should tell them what to do instead as well.
     *
     * @param message The message to be sent
     *
     * @see USER_ERROR_PREFIX
     */
    fun userError(
        message: String,
        replaceSameMessage: Boolean = false,
    ) {
        internalChat(USER_ERROR_PREFIX + message, replaceSameMessage)
    }

    /**
     * Sends a message to the user
     * @param message The message to be sent
     * @param prefix Whether to prefix the message with the chat prefix, default true
     * @param prefixColor Color that the prefix should be, default yellow (§e)
     * @param replaceSameMessage Replace the old message with this new message if they are identical
     *
     * @see CHAT_PREFIX
     */
    fun chat(
        message: String,
        prefix: Boolean = true,
        prefixColor: String? = null,
        replaceSameMessage: Boolean = false,
        onlySendOnce: Boolean = false,
        messageId: Int? = null,
    ) {
        var color: Int? = null
        if (prefixColor != null) {
            color = prefixColor.replace("§", "")[0].toLorenzColor()?.toColor()?.rgb
        }
        chat(message.asComponent(), prefix, color, replaceSameMessage, onlySendOnce, messageId)
    }

    fun chat(
        prefix: Boolean = true,
        prefixColor: Int? = null,
        replaceSameMessage: Boolean = false,
        onlySendOnce: Boolean = false,
        messageId: Int? = null,
        builder: MutableComponent.() -> Unit = { },
    ) = chat(componentBuilder(builder), prefix, prefixColor, replaceSameMessage, onlySendOnce, messageId)

    fun chat(
        message: Component,
        prefix: Boolean = true,
        prefixColor: Int? = null,
        replaceSameMessage: Boolean = false,
        onlySendOnce: Boolean = false,
        messageId: Int? = null,
    ) {
        if (prefix) {
            val text = getFormattedChatPrefix(prefixColor).append(message)
            internalChatComponent(text, replaceSameMessage, onlySendOnce, messageId = messageId)
        } else {
            internalChatComponent(message, replaceSameMessage, onlySendOnce, messageId = messageId)
        }
    }

    private val messagesThatAreOnlySentOnce = mutableSetOf<String>()
    private val messagesThatAreOnlySentOnceComponent = mutableSetOf<Component>()

    private fun internalChat(
        message: String,
        replaceSameMessage: Boolean,
        onlySendOnce: Boolean = false,
        messageId: Int? = null,
    ): Boolean {
        val text = message.asComponent()
        if (onlySendOnce && !messagesThatAreOnlySentOnce.add(message)) return false
        return if (replaceSameMessage || messageId != null) {
            text.send(messageId ?: message.getMessageIdForString())
            logAndSendMessage(text, false)
        } else logAndSendMessage(text)
    }

    private fun internalChatComponent(
        message: Component,
        replaceSameMessage: Boolean,
        onlySendOnce: Boolean = false,
        messageId: Int? = null,
    ): Boolean {
        if (onlySendOnce && !messagesThatAreOnlySentOnceComponent.add(message)) return false
        return if (replaceSameMessage || messageId != null) {
            message.send(messageId ?: message.getMessageIdForString())
            logAndSendMessage(message, false)
        } else logAndSendMessage(message)
    }

    private fun logAndSendMessage(message: Component, send: Boolean = true): Boolean {
        val formattedMessage = message.formattedTextCompat()
        log.log(formattedMessage)

        if (!MinecraftCompat.localPlayerExists) {
            consoleLog(message.string.removeColor())
            return false
        }

        if (send) addChatMessageToChat(message)
        return true
    }

    /**
     * Sends a message to the user that they can click and run an action
     * @param message The message to be sent
     * @param onClick The runnable to be executed when the message is clicked
     * @param hover The string to be shown when the message is hovered
     * @param expireAt When the click action should expire, default never
     * @param prefix Whether to prefix the message with the chat prefix, default true
     * @param prefixColor Color that the prefix should be, default yellow (§e)
     * @param replaceSameMessage Replace the old message with this new message if they are identical
     *
     * @see CHAT_PREFIX
     */
    fun clickableChat(
        message: String,
        onClick: () -> Unit,
        hover: String = "§eClick here!",
        expireAt: SimpleTimeMark = SimpleTimeMark.farFuture(),
        prefix: Boolean = true,
        prefixColor: String? = null,
        oneTimeClick: Boolean = false,
        replaceSameMessage: Boolean = false,
        messageId: Int? = null,
    ) {
        var color: Int? = null
        if (prefixColor != null) {
            color = prefixColor.replace("§", "")[0].toLorenzColor()?.toColor()?.rgb
        }
        val msgPrefix = if (prefix) getFormattedChatPrefix(color) else Component.empty()

        val text = componentBuilder {
            append(msgPrefix)
            append(message) {
                if (color == null) withColor(ChatFormatting.YELLOW)
                else withColor(color)
            }
            this.onClick(expireAt, oneTimeClick, onClick)
            this.hover = hover.asComponent()
        }
        messageId?.let {
            text.send(it)
        } ?: run {
            if (replaceSameMessage) text.send(text.getMessageIdForString())
            else logAndSendMessage(text)
        }
    }

    /**
     * Sends the message in chat.
     * Show the lines when on hover.
     * Offer option to click on the chat message to copy the lines to clipboard.
     * Useful for quick debug infos
     */
    fun clickToClipboard(message: String, lines: List<String>) {
        val text = lines.joinToString("\n") { "§7$it" }
        clickableChat(
            "$message §7(hover for info)",
            hover = "$text\n \n§eClick to copy to clipboard!",
            onClick = {
                ClipboardUtils.copyToClipboard(text.removeColor())
            },
        )
    }

    // <editor-fold desc="Message IDs">
    private val lastMessageId = AtomicInt(0)

    /**
     * Atomically returns a unique message ID, to be used for custom messages sent by SkyHanni to be
     * able to easily reference and delete them later.
     */
    fun getUniqueMessageId() = lastMessageId.fetchAndIncrement()

    private val stringToMessageId = mutableMapOf<String, Int>()

    private fun String.getMessageIdForString() =
        stringToMessageId.getOrPut(this) { getUniqueMessageId() }

    private fun Component.getMessageIdForString() =
        stringToMessageId.getOrPut(string) { getUniqueMessageId() }
    // </editor-fold>

    /**
     * Sends a message to the user that they can click and run a command
     * @param message The message to be sent
     * @param hover The message to be shown when the message is hovered
     * @param command The command to be executed when the message is clicked
     * @param prefix Whether to prefix the message with the chat prefix, default true
     * @param prefixColor Color that the prefix should be, default yellow (§e)
     *
     * @see CHAT_PREFIX
     */
    fun hoverableChat(
        message: String,
        hover: List<String>,
        command: String? = null,
        prefix: Boolean = true,
        prefixColor: String? = null,
    ) {
        var color: Int? = null
        if (prefixColor != null) {
            color = prefixColor.replace("§", "")[0].toLorenzColor()?.toColor()?.rgb
        }
        val msgPrefix = if (prefix) getFormattedChatPrefix(color) else Component.empty()

        logAndSendMessage(
            componentBuilder {
                append(msgPrefix)
                append(message) {
                    if (color == null) withColor(ChatFormatting.YELLOW)
                    else withColor(color)
                }
                this.hover = TextHelper.multiline(hover)
                if (command != null) {
                    this.command = command
                }
            },
        )
    }

    /**
     * Sends a message to the user that they can click and run a command
     * @param message The message to be sent
     * @param url The url to be opened
     * @param autoOpen Automatically opens the url as well as sending the clickable link message
     * @param hover The message to be shown when the message is hovered
     * @param prefix Whether to prefix the message with the chat prefix, default true
     * @param prefixColor Color that the prefix should be, default yellow (§e)
     *
     * @see CHAT_PREFIX
     */
    fun clickableLinkChat(
        message: String,
        url: String,
        hover: String = "§eOpen $url",
        autoOpen: Boolean = false,
        prefix: Boolean = true,
        prefixColor: String? = null,
        replaceSameMessage: Boolean = false,
    ) {
        var color: Int? = null
        if (prefixColor != null) {
            color = prefixColor.replace("§", "")[0].toLorenzColor()?.toColor()?.rgb
        }
        val msgPrefix = if (prefix) getFormattedChatPrefix(color) else Component.empty()
        val text = componentBuilder {
            append(msgPrefix)
            append(message) {
                if (color == null) withColor(ChatFormatting.YELLOW)
                else withColor(color)
            }
            this.url = url
            this.hover = hover.asComponent {
                if (color != null) withColor(color)
                else withColor(ChatFormatting.YELLOW)
            }
        }

        if (replaceSameMessage) text.send(message.getMessageIdForString())
        else logAndSendMessage(text)

        if (autoOpen) OSUtils.openBrowser(url)
    }

    private val chatGui get() = MinecraftCompat.hud.chat

    val chatMessages: MutableList<GuiMessage>
        get() = chatGui.allMessages

    private var deleteNext: Pair<String, (Component) -> Boolean>? = null

    @HandleEvent(priority = HandleEvent.HIGH)
    fun onChat(event: SkyHanniChatEvent.Allow) {
        val [reason, predicate] = deleteNext ?: return
        this.deleteNext = null

        if (predicate(event.chatComponent)) {
            event.blockedReason = reason
        }
    }

    @HandleEvent
    fun onSendMessage(event: MessageSendToServerEvent) {
        if (event.senderIsSkyhanni()) return
        lastMessageSent = SimpleTimeMark.now()
    }

    fun deleteNextMessage(
        reason: String,
        predicate: (Component) -> Boolean,
    ) {
        deleteNext = reason to predicate
    }

    private var lastMessageSent = SimpleTimeMark.farPast()
    private val sendQueue: Queue<String> = LinkedList()
    private val messageDelay = 300.milliseconds

    fun getTimeWhenNewlyQueuedMessageGetsExecuted() =
        (lastMessageSent + sendQueue.size * messageDelay).takeIf { !it.isInPast() } ?: SimpleTimeMark.now()

    @HandleEvent
    private fun onTick() {
        if (lastMessageSent.passedSince() > messageDelay) {
            val message = sendQueue.poll() ?: return
            MinecraftCompat.localPlayerOrThrow.connection.dispatchMessage(message)
        }
    }

    fun sendMessageToServer(message: String) {
        if (canSendInstantly()) {
            MinecraftCompat.localPlayerOrNull?.let {
                it.connection.dispatchMessage(message)
                return
            }
        }
        sendQueue.add(message)
    }

    private fun ClientPacketListener.dispatchMessage(message: String) {
        if (message.startsWith('/')) sendCommand(message.drop(1))
        else sendChat(message)
        lastMessageSent = SimpleTimeMark.now()
    }

    private fun canSendInstantly() = sendQueue.isEmpty() && lastMessageSent.passedSince() > messageDelay

    fun chatAndOpenConfig(message: String, property: KProperty0<*>) {
        clickableChat(
            message,
            onClick = { property.jumpToEditor() },
            "§eClick to find setting in the config!",
        )
    }

    fun clickToActionOrDisable(
        message: String,
        option: KProperty0<*>,
        actionName: String,
        action: () -> Unit,
        oneTimeClick: Boolean = false,
    ) {
        val hint = if (SkyHanniMod.feature.chat.hideClickableHint) "" else
            "\n§e[CLICK to $actionName or disable this feature]"
        val modifier = KeyboardManager.getModifierKeyName()
        clickableChat(
            "$message$hint",
            onClick = {
                if (KeyboardManager.isShiftKeyDown() || KeyboardManager.isModifierKeyDown()) {
                    option.jumpToEditor()
                } else {
                    action()
                }
            },
            hover = "§eClick to $actionName!\n" +
                "§eShift-Click or $modifier-Click to disable this feature!",
            oneTimeClick = oneTimeClick,
            replaceSameMessage = true,
        )
    }

    /**
     * Almost identical to chatAndOpenConfig and clickToActionOrDisable.
     * Diff to chatAndOpenConfig: uses the wording "disable" as alternative, not "open config".
     * Diff to clickToActionOrDisable: does not offer a normal click and action behavior.
     */
    fun notifyOrDisable(
        message: String,
        option: KProperty0<*>,
        oneTimeClick: Boolean = false,
        messageId: Int? = null,
    ) {
        val hint = if (SkyHanniMod.feature.chat.hideClickableHint) "" else
            "\n§e[CLICK to disable this feature]"
        clickableChat(
            "$message$hint",
            onClick = { option.jumpToEditor() },
            hover = "§eClick to disable this feature!",
            oneTimeClick = oneTimeClick,
            replaceSameMessage = true,
            messageId = messageId,
        )
    }

    fun chat(
        messages: List<String>,
        prefix: Boolean = true,
        prefixColor: String? = null,
    ) {
        messages.forEachIndexed { index, message ->
            chat(
                message = message,
                prefix = prefix && index == 0,
                prefixColor = prefixColor,
                // TODO: add support for replaceSameMessage and onlySendOnce and messageId
                replaceSameMessage = false,
                onlySendOnce = false,
                messageId = null,
            )
        }
    }

    fun clickableChat(
        messages: List<String>,
        onClick: () -> Unit,
        hover: String = "§eClick here!",
        expireAt: SimpleTimeMark = SimpleTimeMark.farFuture(),
        prefix: Boolean = true,
        prefixColor: String? = null,
    ) {
        messages.forEach { message ->
            clickableChat(
                message = message,
                onClick = onClick,
                hover = hover,
                expireAt = expireAt,
                prefix = prefix,
                prefixColor = prefixColor,
                // TODO: add support
                oneTimeClick = false,
                replaceSameMessage = false,
                messageId = null
            )
        }
    }

    fun hoverableChat(
        messages: List<String>,
        hover: List<String>,
        command: String? = null,
        prefix: Boolean = true,
        prefixColor: String? = null,
    ) {
        messages.forEach { message ->
            hoverableChat(
                message = message,
                hover = hover,
                command = command,
                prefix = prefix,
                prefixColor = prefixColor
            )
        }
    }

    fun clickableLinkChat(
        messages: List<String>,
        url: String,
        hover: String = "§eOpen $url",
        autoOpen: Boolean = false,
        prefix: Boolean = true,
        prefixColor: String? = null,
    ) {
        messages.forEachIndexed { index, message ->
            clickableLinkChat(
                message = message,
                url = url,
                hover = hover,
                autoOpen = autoOpen && index == 0,
                prefix = prefix,
                prefixColor = prefixColor,
                // TODO: add support
                replaceSameMessage = false
            )
        }
    }

    var Component.skyhanniCreated: Boolean
        get() = (this as? MutableComponent)?.`skyhanni$didCreate`() ?: false
        set(value) {
            if (this !is MutableComponent) {
                throw UnsupportedOperationException("Attempted to set skyhanniCreated on non-MutableComponent instance")
            }
            `skyhanni$setCreated`(value)
        }

    val GuiMessage.chatMessage get() = content.formattedTextCompat().stripHypixelMessage()
    fun GuiMessage.passedSinceSent() = (MinecraftCompat.hud.guiTicks - addedTime()).ticks

    fun consoleLog(text: String) {
        SkyHanniLogger.logger.info(text)
    }

    private fun getFormattedChatPrefix(prefixColor: Int?): Component {
        return componentBuilder {
            if (prefixColor != null) {
                append(CHAT_PREFIX)
                withColor(prefixColor)
            } else {
                append(TextHelper.createGradientText(LorenzColor.YELLOW, LorenzColor.GOLD, CHAT_PREFIX))
                withColor(ChatFormatting.YELLOW)
            }
        }
    }
}
