package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.data.hypixel.chat.event.SystemMessageEvent
import at.hannibal2.skyhanni.utils.ColorUtils.getFirstColorCode
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.RegexUtils.findAll
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.chat.ChatComponentUtils
import at.hannibal2.skyhanni.utils.chat.TextHelper
import net.minecraft.network.chat.Component
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.NavigableMap
import java.util.NavigableSet
import java.util.UUID
import java.util.regex.Matcher
import java.util.regex.Pattern

// TODO refactor
@Suppress("MemberVisibilityCanBePrivate", "TooManyFunctions")
object StringUtils {
    private val whiteSpaceResetPattern = "^(?:\\s|§r)*|(?:\\s|§r)*$".toPattern()
    private val whiteSpacePattern = "^\\s*|\\s*$".toPattern()
    private val resetPattern = "(?i)§R".toPattern()
    private val sFormattingPattern = "(?i)§S".toPattern()
    private val asciiWithColorCodePattern = "[^\\x00-\\x7F§]".toPattern()
    private val minecraftColorCodesPattern = "(?i)(§[0-9a-fklmnor])+".toPattern()
    private val lettersAndNumbersPattern = "(§.)|[^a-zA-Z0-9 ]".toPattern()
    private val formattingChars = "kmolnrKMOLNR".toSet()
    private val colorChars = "abcdefABCDEF0123456789zZ".toSet()

    fun String.removeAllNonLettersAndNumbers(): String = lettersAndNumbersPattern.matcher(this).replaceAll("")
    fun String.cleanString(): String = removeAllNonLettersAndNumbers().trimWhiteSpaceAndResets().lowercase()
    fun String.takeIfNotEmpty(): String? = ifEmpty { null }

    fun String.trimWhiteSpaceAndResets(): String = whiteSpaceResetPattern.matcher(this).replaceAll("")
    fun String.trimWhiteSpace(): String = whiteSpacePattern.matcher(this).replaceAll("")
    fun String.removeResets(): String = resetPattern.matcher(this).replaceAll("")
    fun String.removeSFormattingCode(): String = sFormattingPattern.matcher(this).replaceAll("")
    fun String.removeNonAsciiNonColorCode(): String = asciiWithColorCodePattern.matcher(this).replaceAll("")

    fun String.firstLetterUppercase(): String =
        lowercase(Locale.getDefault())
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }

    /**
     * Removes color and optionally formatting codes from the given string, leaving plain text.
     *
     * @param keepFormatting Boolean indicating whether to retain non-color formatting codes (default: false).
     * @return A string with color codes removed (and optionally formatting codes if specified).
     */
    fun CharSequence.removeColor(keepFormatting: Boolean = false): String {
        // Glossary:
        // Formatting indicator: The '§' character indicating the beginning of a formatting sequence
        // Formatting code: The character following a formatting indicator which specifies what color or text style this sequence corresponds to
        // Formatting sequence: The combination of a formatting indicator and code that changes the color or format of a string

        // Flag for whether there is a text style (non-color and non-reset formatting code) currently being applied
        var isFormatted = false

        // Find the first formatting indicator
        var nextFormattingSequence = indexOf('§')

        // If this string does not contain any formatting indicators, just return this string directly
        if (nextFormattingSequence < 0) return toString()

        // Let's create a new string, and pre-allocate enough space to store this entire string
        val cleanedString = StringBuilder(length)

        // Read index stores the position in `this` which we have written up until now
        // a/k/a where we need to start reading from
        var readIndex = 0

        // As long as there still is a formatting indicator left in our string
        while (nextFormattingSequence >= 0) {
            // Write everything from the read index up to the next formatting indicator into our clean string
            cleanedString.append(this, readIndex, nextFormattingSequence)

            // Get the formatting code (note: this may not be a valid formatting code)
            val formattingCode = getOrNull(nextFormattingSequence + 1)

            // If the next formatting sequence's code indicates a non-color format and we should keep those
            if (keepFormatting && formattingCode in formattingChars) {
                // Update formatted flag based on whether this is a reset or a style format code
                isFormatted = formattingCode?.lowercaseChar() != 'r'

                // Set the readIndex to the formatting indicator, so that the next loop will start writing from that paragraph symbol
                readIndex = nextFormattingSequence
                // Find the next § symbol after the formatting sequence
                nextFormattingSequence = indexOf('§', startIndex = readIndex + 1)
            } else {
                // If this formatting sequence should be skipped (either a color code, or !keepFormatting or an incomplete formatting sequence without a code)

                // If being formatted and color code encountered, reset the current formatting code
                if (isFormatted && formattingCode in colorChars) {
                    cleanedString.append("§r")
                    isFormatted = false
                }

                // Set the readIndex to after this formatting sequence, so that the next loop will skip over it before writing the string
                readIndex = nextFormattingSequence + 2
                // Find the next § symbol after the formatting sequence
                nextFormattingSequence = indexOf('§', startIndex = readIndex)

                // If the next read would be out of bound, reset the readIndex to the very end of the string, resulting in a "" string to be appended
                readIndex = readIndex.coerceAtMost(length)
            }
        }
        // Finally, after the last formatting sequence was processed, copy over the last sequence of the string
        cleanedString.append(this, readIndex, length)

        // And turn the string builder into a string
        return cleanedString.toString()
    }

    /**
     * From https://stackoverflow.com/questions/10711494/get-values-in-treemap-whose-string-keys-start-with-a-pattern
     */
    fun <T> subMapOfStringsStartingWith(prefix: String, map: NavigableMap<String, T>): NavigableMap<String, T> {
        if (prefix == "") return map
        val lastKey = nextLexicographicallyStringWithSameLength(prefix)
        return map.subMap(prefix, true, lastKey, false)
    }

    fun subMapOfStringsStartingWith(prefix: String, map: NavigableSet<String>): NavigableSet<String> {
        if (prefix == "") return map
        val lastKey = nextLexicographicallyStringWithSameLength(prefix)
        return map.subSet(prefix, true, lastKey, false)
    }

    fun nextLexicographicallyStringWithSameLength(input: String): String {
        val lastCharPosition = input.length - 1
        val inputWithoutLastChar = input.substring(0, lastCharPosition)
        val lastChar = input[lastCharPosition]
        val incrementedLastChar = (lastChar.code + 1).toChar()
        return inputWithoutLastChar + incrementedLastChar
    }

    fun UUID.toUnDashedUUID(): String = toString().replace("-", "")

    @Throws(IllegalArgumentException::class)
    fun parseUUID(uuidString: String): UUID = if (uuidString.isValidUuid()) UUID.fromString(uuidString)
    else {
        require(uuidString.length == 32) { "UUID string must either have dashes, or be 32 characters long" }
        val builder = StringBuilder(uuidString)
        builder.insert(8, '-').insert(13, '-').insert(18, '-').insert(23, '-')
        UUID.fromString(builder.toString())
    }

    fun parseUUIDOrNull(uuidString: String): UUID? = runCatching { parseUUID(uuidString) }.getOrNull()

    private fun String.internalCleanPlayerName(): String {
        val split = trim().split(" ")
        return if (split.size > 1) {
            split[1].removeColor()
        } else {
            split[0].removeColor()
        }.removeSuffix("'s")
    }

    fun String.cleanPlayerName(displayName: Boolean = false): String {
        return if (displayName) {
            if (SkyHanniMod.feature.chat.playerMessage.playerRankHider) {
                // TODO custom color
                "§b" + internalCleanPlayerName()
            } else this

        } else {
            internalCleanPlayerName()
        }
    }

    fun String.isPlayerName() = UtilsPatterns.playerNamePattern.matches(this)

    fun String.substringBeforeLastOrNull(needle: String): String? {
        val index = lastIndexOf(needle)
        if (index < 0) return null
        return substring(0, index)
    }

    fun encodeBase64(input: String): String = Base64.getEncoder().encodeToString(input.toByteArray())

    fun decodeBase64(input: String) = Base64.getDecoder().decode(input).decodeToString()

    fun String.removeWordsAtEnd(i: Int) = split(" ").dropLast(i).joinToString(" ")
    fun Double.removeUnusedDecimal() = if (this % 1 == 0.0) toInt().toString() else toString()

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to TextHelper",
        ReplaceWith("this.splitLines(width)", "at.hannibal2.skyhanni.utils.chat.TextHelper.splitLines"),
    )
    fun String.splitLines(width: Int): String = with(TextHelper) { splitLines(width) }

    /**
     * Creates a comma-separated list using natural formatting (a, b, and c).
     * this = the list of strings to join into a string, containing 0 or more elements.
     * @param delimiterColor - the color code of the delimiter, inserted before each delimiter (commas and "and").
     * @return a string representing the list joined with the Oxford comma and the word "and".
     */
    fun List<String>.createCommaSeparatedList(delimiterColor: String = ""): String {
        if (isEmpty()) return ""
        if (size == 1) return this[0]
        if (size == 2) return "${this[0]}$delimiterColor and ${this[1]}"
        val lastIndex = size - 1
        val allButLast = subList(0, lastIndex).joinToString("$delimiterColor, ")
        return "$allButLast$delimiterColor, and ${this[lastIndex]}"
    }

    fun String.pluralize(number: Int) = pluralize(number, this)

    fun pluralize(number: Int, singular: String, plural: String? = null, withNumber: Boolean = false): String =
        pluralize(number.toLong(), singular, plural, withNumber)

    fun pluralize(number: Long, singular: String, plural: String? = null, withNumber: Boolean = false): String {
        val pluralForm = plural ?: "${singular}s"
        var str = if (number == 1L || number == -1L) singular else pluralForm
        if (withNumber) str = "${number.addSeparators()} $str"
        return str
    }

    fun progressBar(percentage: Double, steps: Int = 24): Any {
        // '§5§o§2§l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §f§l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §l§m §r §e348,144.3§6/§e936k'
        val prefix = "§5§o§2"
        val step = "§l§m "
        val missing = "§f"
        val end = "§r"

        val builder = StringBuilder()
        var inMissingArea = false
        builder.append(prefix)
        for (i in 0..steps) {
            val toDouble = i.toDouble()
            val stepPercentage = toDouble / steps
            if (stepPercentage >= percentage && !inMissingArea) {
                builder.append(missing)
                inMissingArea = true
            }
            builder.append(step)
        }
        builder.append(end)
        return builder.toString()
    }

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to TextHelper",
        ReplaceWith(
            "this.capAtMinecraftLength(limit)",
            "at.hannibal2.skyhanni.utils.chat.TextHelper.capAtMinecraftLength",
        ),
    )
    fun String.capAtMinecraftLength(limit: Int) = with(TextHelper) { capAtMinecraftLength(limit) }

    fun String.getPlayerNameFromChatMessage(): String? = matchPlayerChatMessage(this)?.group("username")

    fun String.getPlayerNameAndRankFromChatMessage(): String? = matchPlayerChatMessage(this)?.group("rankedName")

    private fun matchPlayerChatMessage(string: String): Matcher? {
        var username = ""
        var matcher = UtilsPatterns.playerChatPattern.matcher(string)
        if (matcher.matches()) {
            username = matcher.group("important").removeResets()
        }
        if (username == "") return null

        if (username.contains("[NPC]")) {
            return null
        }

        if (username.contains(">")) {
            username = username.substring(username.indexOf('>') + 1).trim()
        }

        username = username.removePrefix("§dFrom ")
        username = username.removePrefix("§dTo ")

        matcher = UtilsPatterns.chatUsernamePattern.matcher(username)
        return if (matcher.matches()) matcher else null
    }

    fun String.convertToFormatted(): String = replace("&&", "§")
    fun String.convertToUnformatted(): String = replace("§", "&")

    fun String.allLettersFirstUppercase() =
        split("_").joinToString(" ") { it.firstLetterUppercase() }

    fun String?.equalsIgnoreColor(string: String?) =
        this?.let { it.removeColor() == string?.removeColor() } ?: false

    fun String.isRoman(): Boolean = UtilsPatterns.isRomanPattern.matches(this)

    fun isEmpty(message: String): Boolean =
        message.removeColor().trimWhiteSpaceAndResets().isEmpty()

    fun generateRandomId() = UUID.randomUUID().toString()

    fun String.insert(pos: Int, chars: CharSequence): String =
        substring(0, pos) + chars + substring(pos)

    fun String.insert(pos: Int, char: Char): String =
        substring(0, pos) + char + substring(pos)

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to ChatComponentUtils",
        ReplaceWith(
            "ChatComponentUtils.replaceIfNeeded(original, newText)",
            "at.hannibal2.skyhanni.utils.chat.ChatComponentUtils",
        ),
    )
    fun replaceIfNeeded(original: Component, newText: String): Component? =
        ChatComponentUtils.replaceIfNeeded(original, newText)

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to ChatComponentUtils",
        ReplaceWith(
            "ChatComponentUtils.replaceIfNeeded(original, newText)",
            "at.hannibal2.skyhanni.utils.chat.ChatComponentUtils",
        ),
    )
    fun <T : Component> replaceIfNeeded(
        original: T,
        newText: T,
    ): T? = ChatComponentUtils.replaceIfNeeded(original, newText)

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to ChatComponentUtils",
        ReplaceWith(
            "this.applyIfPossible(transformationReason, transform)",
            "at.hannibal2.skyhanni.utils.chat.ChatComponentUtils.applyIfPossible",
        ),
    )
    fun SystemMessageEvent.Modify.applyIfPossible(
        transformationReason: String? = null,
        transform: (String) -> String,
    ) = with(ChatComponentUtils) { applyIfPossible(transformationReason, transform) }

    fun String.replaceAll(oldValue: String, newValue: String, ignoreCase: Boolean = false): String {
        var text = this
        while (true) {
            val newText = text.replace(oldValue, newValue, ignoreCase = ignoreCase)
            if (newText == text) {
                return text
            }
            text = newText
        }
    }

    /**
     * Removes leading and trailing reset formatting codes that serve no purpose.
     */
    fun String.stripHypixelMessage(): String {
        var message = this

        while (message.startsWith("§r")) {
            message = message.substring(2)
        }
        while (message.endsWith("§r")) {
            message = message.substring(0, message.length - 2)
        }
        return message
    }

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to TextHelper",
        ReplaceWith(
            "this.applyFormattingFrom(original)",
            "at.hannibal2.skyhanni.utils.chat.TextHelper.applyFormattingFrom",
        ),
    )
    fun String.applyFormattingFrom(original: ComponentSpan): Component =
        with(TextHelper) { applyFormattingFrom(original) }

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to TextHelper",
        ReplaceWith(
            "this.applyFormattingFrom(original)",
            "at.hannibal2.skyhanni.utils.chat.TextHelper.applyFormattingFrom",
        ),
    )
    fun String.applyFormattingFrom(original: Component): Component =
        with(TextHelper) { applyFormattingFrom(original) }

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to TextHelper",
        ReplaceWith("this.contains(other)", "at.hannibal2.skyhanni.utils.chat.TextHelper.contains"),
    )
    fun Component.contains(other: String): Boolean = with(TextHelper) { contains(other) }

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to TextHelper",
        ReplaceWith("this.startsWith(other)", "at.hannibal2.skyhanni.utils.chat.TextHelper.startsWith"),
    )
    fun Component.startsWith(other: String): Boolean = with(TextHelper) { startsWith(other) }

    // TODO remove this deprecated alias in November 2026
    @Deprecated(
        "Moved to TextHelper",
        ReplaceWith("this.width()", "at.hannibal2.skyhanni.utils.chat.TextHelper.width"),
    )
    fun String.width(): Int = with(TextHelper) { width() }

    private val vowels = "aeiouAEIOU".toSet()

    fun Char.isVowel(): Boolean = this in vowels

    fun String.lastColorCode(): String? = minecraftColorCodesPattern.findAll(this).lastOrNull()

    fun String.splitCamelCase() = replace("([a-z])([A-Z])".toRegex(), "$1 $2")

    fun String.isValidUuid(): Boolean = runCatching(UUID::fromString).isSuccess

    fun optionalAn(string: String): String = when {
        string.isEmpty() -> ""
        string.first().isVowel() -> "an"
        else -> "a"
    }

    fun String.hasWhitespace(): Boolean = any { it.isWhitespace() }

    fun String.splitLastWhitespace(): Pair<String, String> {
        val lastWhitespaceIndex = lastIndexOf(" ")
        return if (lastWhitespaceIndex == -1) {
            "" to this
        } else {
            substring(0, lastWhitespaceIndex) to substring(lastWhitespaceIndex + 1)
        }
    }

    /**
     * Add strikethrough and remove other formatting.
     * @param strikethrough if this is false, return the string without changing it
     * @param colorChar set a color for the strikethrough, defaults to the first color code
     */
    fun String.addStrikethrough(strikethrough: Boolean = true, colorChar: Char? = null): String {
        if (!strikethrough) return this

        val firstColor = colorChar ?: getFirstColorCode()
        val format = if (firstColor != null) "§$firstColor" else ""

        val clean = removeColor()
        return "$format§m$clean"
    }

    fun getListOfStringsMatchingLastWord(words: Array<String>, args: Collection<String>): List<String> {
        val lastWord = words.lastOrNull() ?: return emptyList()
        val matches = args.filter { it.startsWith(lastWord, ignoreCase = true) }
        return matches
    }

    // Just fully yoinked this one from the font renderer thx dinner bone
    fun getFormatFromString(text: String): String {
        val length = text.length
        var string = ""
        var i = -1

        while ((text.indexOf(167.toChar(), i + 1).also { i = it }) != -1) {
            if (i < length - 1) {
                val c0 = text[i + 1]
                if (isFormatColor(c0)) {
                    string = "§$c0"
                } else if (isFormatSpecial(c0)) {
                    string = "$string§$c0"
                }
            }
        }

        return string
    }

    private fun isFormatColor(colorChar: Char): Boolean {
        return colorChar in '0'..'9' || colorChar in 'a'..'f' || colorChar in 'A'..'F'
    }

    private fun isFormatSpecial(formatChar: Char): Boolean {
        return formatChar in 'k'..'o' || formatChar in 'K'..'O' || formatChar in "rR"
    }

    fun String.removePrefix(prefixPattern: Pattern): String {
        val matcher = prefixPattern.matcher(this)
        // Only remove the prefix if it matches at the start of the string
        return if (matcher.find() && matcher.start() == 0) {
            substring(matcher.end())
        } else this
    }

    fun String.addSkyHanniUtm(): String = "$this?utm_source=SkyHanni"

    fun Map<String, Any>.toQueryString(): String = "?" + map { (key, value) ->
        "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value.toString(), "UTF-8")}"
    }.joinToString("&")

    fun Sequence<String>.withWrappedLines(): Sequence<String> = sequence {
        val lines = toList()

        for (i in lines.indices) {
            yield(lines[i])

            if (i + 1 < lines.size) {
                yield(lines[i] + " " + lines[i + 1])
            }
        }
    }

    fun List<String>.withWrappedLines(): Sequence<String> = asSequence().withWrappedLines()

    fun Iterator<String>.withWrappedLines(): Sequence<String> = asSequence().withWrappedLines()
}
