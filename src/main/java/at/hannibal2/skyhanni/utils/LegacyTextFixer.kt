package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.utils.collection.WeakIdentityCache
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import kotlin.math.max
import kotlin.time.Duration.Companion.minutes

// Credit: https://github.com/meowdding/item-data-fixer
object LegacyTextFixer {

    private val cache = WeakIdentityCache<String, Component>(1.minutes) {
        parse(it)
    }

    val EMPTY: Style = Style.EMPTY.withItalic(false)

    private const val CONTROL_CHAR = '§'
    val codeMap = buildMap<Char, Style.() -> Style> {
        // Color Codes
        put('0') { EMPTY.withColor(ChatFormatting.BLACK) }
        put('1') { EMPTY.withColor(ChatFormatting.DARK_BLUE) }
        put('2') { EMPTY.withColor(ChatFormatting.DARK_GREEN) }
        put('3') { EMPTY.withColor(ChatFormatting.DARK_AQUA) }
        put('4') { EMPTY.withColor(ChatFormatting.DARK_RED) }
        put('5') { EMPTY.withColor(ChatFormatting.DARK_PURPLE) }
        put('6') { EMPTY.withColor(ChatFormatting.GOLD) }
        put('7') { EMPTY.withColor(ChatFormatting.GRAY) }
        put('8') { EMPTY.withColor(ChatFormatting.DARK_GRAY) }
        put('9') { EMPTY.withColor(ChatFormatting.BLUE) }
        put('a') { EMPTY.withColor(ChatFormatting.GREEN) }
        put('b') { EMPTY.withColor(ChatFormatting.AQUA) }
        put('c') { EMPTY.withColor(ChatFormatting.RED) }
        put('d') { EMPTY.withColor(ChatFormatting.LIGHT_PURPLE) }
        put('e') { EMPTY.withColor(ChatFormatting.YELLOW) }
        put('f') { EMPTY.withColor(ChatFormatting.WHITE) }

        // Format Modifiers
        put('k') { this.withObfuscated(true) }
        put('l') { this.withBold(true) }
        put('m') { this.withStrikethrough(true) }
        put('n') { this.withUnderlined(true) }
        put('o') { this.withItalic(true) }
        put('r') { EMPTY }
    }

    private fun parse(text: String): Component = Component.empty().apply {
        if (!text.contains(CONTROL_CHAR)) {
            append(text)
            return@apply
        }

        var last: Style = EMPTY
        with(StringReader(text)) {
            append(this.readUntil(CONTROL_CHAR))

            while (this.canRead()) {
                codeMap[this.read().lowercaseChar()]?.let { last = last.it() } ?: SkyHanniMod.logger.warn("Unknown control character ${this.previous()} in text $text")

                if (peek() == CONTROL_CHAR) {
                    skip()
                    continue
                }

                val readStringUntil = readUntil(CONTROL_CHAR)
                append(Component.literal(readStringUntil).withStyle(last))

                last = EMPTY
            }
        }
    }

    fun convert(text: String): Component = cache[text]

    fun normalize(text: Component): Component = convert(text.formattedTextCompatLeadingWhiteLessResets())
}

private data class StringReader(val text: String) {
    var cursor: Int = 0
    val maxIndex: Int = text.length - 1

    fun canRead() = cursor <= maxIndex
    fun peek() = if (canRead()) text[cursor] else null
    fun previous() = text[max(cursor - 1, 0)]
    fun read() = text[cursor++]
    fun skip() {
        cursor++
    }

    fun readUntil(terminating: Char): String = with(StringBuilder()) {
        while (canRead() && peek() != terminating) {
            append(read())
        }
        skip()
        this
    }.toString()
}
