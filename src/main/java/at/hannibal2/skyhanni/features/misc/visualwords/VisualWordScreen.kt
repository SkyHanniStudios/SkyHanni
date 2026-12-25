package at.hannibal2.skyhanni.features.misc.visualwords

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.mixins.hooks.VisualWordsHook
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.compat.SkyHanniChromeScreen
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import com.mojang.blaze3d.platform.InputConstants

/**
 * Standalone screen for the Visual Words editor.
 *
 * All mutable UI state lives here.
 * All Renderable construction is delegated to [VisualWordGui].
 */
class VisualWordScreen : SkyHanniChromeScreen() {

    override val screenTitle = "Visual Word Replacements"

    val phraseInput = TextInput()
    val replacementInput = TextInput()
    val listScrollValue = ScrollValue()

    var currentlyEditing = false
    var currentIndex = -1
    var activeInput: TextInput? = null
    val modifiedWords: MutableList<VisualWord> by lazy {
        ModifyVisualWords.userModifiedWords.map {
            it.toVisualWord()
        }.toMutableList()
    }

    override fun buildContent(): Renderable = VisualWordGui.buildDisplay(this)

    override fun renderPanel(render: () -> Unit) = VisualWordsHook.withoutWordChanges(render)

    override fun guiClosed() {
        if (currentlyEditing) exitEditMode()
    }

    override fun onKeyTyped(typedChar: Char?, key: InputConstants.Key?) = key?.let {
        when {
            key == InputKeys.KEY_ESCAPE || KeyboardManager.checkIsInventoryClosure(key) ->
                if (currentlyEditing) exitEditMode() else onClose()

            key == InputKeys.KEY_TAB && currentlyEditing ->
                activeInput = if (activeInput === phraseInput) replacementInput else phraseInput

            (key == InputKeys.KEY_RETURN || key == InputKeys.KEY_NUMPADENTER) && currentlyEditing ->
                exitEditMode()
        }
    } ?: Unit

    override fun isPauseScreen() = false

    fun enterEditMode(index: Int) {
        currentlyEditing = true
        currentIndex = index
        val word = modifiedWords[index]
        phraseInput.textBox = word.phrase
        replacementInput.textBox = word.replacement

        var lastPhrase = word.phrase
        var lastReplacement = word.replacement

        phraseInput.registerToEvent(PHRASE_KEY) {
            val new = phraseInput.textBox
            if (new == lastPhrase) return@registerToEvent
            lastPhrase = new
            modifiedWords.getOrNull(currentIndex)?.phrase = new
            saveChanges()
        }
        replacementInput.registerToEvent(REPLACEMENT_KEY) {
            val new = replacementInput.textBox
            if (new == lastReplacement) return@registerToEvent
            lastReplacement = new
            modifiedWords.getOrNull(currentIndex)?.replacement = new
            saveChanges()
        }

        activeInput = phraseInput
        rebuildDisplay()
    }

    fun exitEditMode() {
        val word = modifiedWords.getOrNull(currentIndex)
        if (word != null && word.phrase.isEmpty() && word.replacement.isEmpty()) {
            modifiedWords.removeAt(currentIndex)
        }
        currentlyEditing = false
        currentIndex = -1
        activeInput = null
        saveChanges()
        rebuildDisplay()
    }

    fun addNewWord() {
        modifiedWords.add(VisualWord("", "", enabled = true, caseSensitive = false))
        saveChanges()
        enterEditMode(modifiedWords.lastIndex)
    }

    fun deleteWord(index: Int) {
        modifiedWords.removeAt(index)
        currentlyEditing = false
        currentIndex = -1
        activeInput = null
        saveChanges()
        rebuildDisplay()
    }

    fun moveWord(index: Int, up: Boolean) {
        val target = if (up) index - 1 else index + 1
        if (target !in modifiedWords.indices) return
        val temp = modifiedWords[index]
        modifiedWords[index] = modifiedWords[target]
        modifiedWords[target] = temp
        saveChanges()
        rebuildDisplay()
    }

    fun toggleEnabled(index: Int) {
        modifiedWords.getOrNull(index)?.let { it.enabled = !it.enabled }
        saveChanges()
        rebuildDisplay()
    }

    fun toggleCaseSensitive(index: Int) {
        modifiedWords.getOrNull(index)?.let { it.setCaseSensitive(!it.isCaseSensitive()) }
        saveChanges()
        rebuildDisplay()
    }

    fun saveChanges() {
        ModifyVisualWords.userModifiedWords.let { storage ->
            storage.clear()
            modifiedWords.map(VisualWordText::fromVisualWord).let(storage::addAll)
        }
        ModifyVisualWords.update()
        SkyHanniMod.configManager.saveConfig(ConfigFileType.VISUAL_WORDS, "Updated visual words")
    }

    companion object {
        private const val PHRASE_KEY = 1
        private const val REPLACEMENT_KEY = 2
    }
}
