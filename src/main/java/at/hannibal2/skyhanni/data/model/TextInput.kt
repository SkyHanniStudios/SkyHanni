package at.hannibal2.skyhanni.data.model

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyClicked
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.StringUtils.insert
import at.hannibal2.skyhanni.utils.StringUtils.removeWordsAtEnd
import io.github.notenoughupdates.moulconfig.common.IMinecraft
import org.apache.commons.lang3.SystemUtils
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable
import kotlinx.coroutines.runBlocking

open class TextInput {

    var textBox: String = ""
    private var carriage: Int? = null

    fun editText(textColor: LorenzColor = LorenzColor.WHITE, carriageColor: LorenzColor = LorenzColor.GREEN) = textBox.let {
        with(carriage) {
            if (this == null) it
            else it.insert(this, "${carriageColor.getChatColor()}|${textColor.getChatColor()}")
        }
    }.replace("(?<!§.\\|)§(?!.\\|§.)".toRegex(), "&&")

    fun editTextWithAlwaysCarriage() = textBox.let {
        with(carriage) {
            if (this == null) it.plus('|')
            else it.insert(this, '|')
        }
    }.replace("§", "&&")

    fun finalText() = textBox.replace("&&", "§")

    fun makeActive() = if (!isActive) {
        activate(this)
        IMinecraft.INSTANCE.startTextInput(this, true)
    } else Unit

    fun disable() = if (isActive) {
        IMinecraft.INSTANCE.startTextInput(this, false)
        Companion.disable()
    } else Unit

    fun handle() = handleTextInput(null)

    fun clear() {
        textBox = ""
        carriage = null
    }

    val isActive get() = activeInstance == this

    private val updateEvents = mutableMapOf<Int, (TextInput) -> Unit>()

    protected fun update() {
        updateEvents.forEach { (value) -> value(this) }
    }

    fun registerToEvent(key: Int, event: (TextInput) -> Unit) {
        updateEvents[key] = event
    }

    fun onTextChange(key: Int, action: (text: String) -> Unit) {
        var lastText = textBox
        registerToEvent(key) {
            if (textBox == lastText) return@registerToEvent
            lastText = textBox
            action(textBox)
        }
    }

    fun removeFromEvent(key: Int) {
        updateEvents.remove(key)
    }

    @SkyHanniModule
    companion object {
        private var activeInstance: TextInput? = null

        fun isActive() = activeInstance != null

        fun activate(instance: TextInput) {
            activeInstance = instance
        }

        fun disable() {
            activeInstance = null
        }

        @HandleEvent
        private fun onInventoryClose() {
            disable()
        }

        @JvmStatic
        fun onMinecraftInput(): Boolean = activeInstance != null

        @JvmStatic
        fun onGuiInput(ci: CallbackInfoReturnable<Boolean>) {
            if (activeInstance != null) {
                if (InputKeys.KEY_ESCAPE.isKeyHeld()) {
                    disable()
                } else {
                    ci.returnValue = false
                }
                return
            }
        }

        private var carriage
            get() = activeInstance?.carriage
            set(value) {
                activeInstance?.carriage = value
            }

        private var textBox
            get() = activeInstance?.textBox.orEmpty()
            set(value) {
                activeInstance?.textBox = value
            }

        private fun updated() {
            with(activeInstance) {
                if (this == null) return
                update()
            }
        }

        @JvmStatic
        fun charTyped(codepoint: Int?) {
            handleTextInput(codepoint)
        }

        private fun handleTextInput(codepoint: Int?) {
            if (KeyboardManager.isCopyingKeysDown()) {
                OSUtils.copyToClipboard(textBox)
                return
            }
            if (KeyboardManager.isPastingKeysDown()) {
                runBlocking {
                    textBox = OSUtils.readFromClipboard()?.take(2024) ?: return@runBlocking
                    updated()
                }
                return
            }
            val carriage = carriage

            if (InputKeys.KEY_LEFT.isKeyClicked()) {
                this.carriage = carriage?.moveCarriageLeft() ?: (textBox.length - 1)
                return
            }
            if (InputKeys.KEY_RIGHT.isKeyClicked()) {
                this.carriage = when {
                    carriage == null -> null
                    (carriage >= textBox.length - 1) -> null
                    else -> moveCarriageRight(carriage)
                }
                return
            }
            if (InputKeys.KEY_BACKSPACE.isKeyClicked() || (SystemUtils.IS_OS_MAC && InputKeys.KEY_DELETE.isKeyClicked())) {
                textBox = onRemove()
                updated()
                return
            }

            textBox = when (codepoint) {
                0 -> return
                '\b'.code -> onRemove()
                127 -> if (SystemUtils.IS_OS_MAC) {
                    onRemove()
                } else {
                    textBox
                }

                null -> textBox

                else -> if (carriage != null) {
                    this.carriage = carriage + 1
                    textBox.insert(carriage, Character.toString(codepoint))
                } else {
                    textBox + Character.toString(codepoint)
                }
            }
            updated()
        }

        private fun onRemove(): String = carriage?.let {
            if (it == 0) {
                textBox.substring(1)
            } else {
                this.carriage = it.minus(1)
                textBox.removeRange(it - 1, it)
            }
        } ?: if (KeyboardManager.isModifierKeyDown()) {
            textBox.removeWordsAtEnd(1)
        } else {
            textBox.dropLast(1)
        }

        private fun moveCarriageRight(carriage: Int) = carriage + 1

        private fun Int.moveCarriageLeft(): Int = when {
            this > 0 -> this - 1
            else -> 0
        }
    }
}
