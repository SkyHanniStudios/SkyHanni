package at.hannibal2.skyhanni.utils.compat

import at.hannibal2.skyhanni.events.minecraft.KeyDownEvent
import at.hannibal2.skyhanni.events.minecraft.KeyPressEvent
import at.hannibal2.skyhanni.events.minecraft.MouseScrollEvent
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InputKeys
import net.minecraft.client.Minecraft
import net.minecraft.client.input.MouseButtonInfo
import kotlin.math.sign

/**
 * This is a compatibility layer that helps with multiple Minecraft versions and mixins.
 * This class should be used in utils/data/api classes and not in feature classes.
 */
object MouseCompat {

    const val NUMBER_OF_MOUSE_BUTTONS = 6

    @JvmStatic
    var deltaMouseX = 0.0

    @JvmStatic
    var deltaMouseY = 0.0
        set(value) {
            field = value
            mouseMoveEventId++
        }

    @JvmStatic
    var scroll = 0.0
        set(value) {
            field = value
            if (value != 0.0) scrollEventId++
        }

    private var mouseMoveEventId = 0L
    private var scrollEventId = 0L

    private val buttonStates = BooleanArray(NUMBER_OF_MOUSE_BUTTONS)

    private val mouse by lazy { Minecraft.getInstance().mouseHandler }

    /**
     * internal function, use [at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld]
     */
    internal fun isButtonDown(button: Int): Boolean {
        if (button !in buttonStates.indices) return false
        return buttonStates[button]
    }

    private fun setButtonState(button: Int, down: Boolean) {
        if (button !in buttonStates.indices) return
        buttonStates[button] = down
    }

    fun getScrollDelta(): Int {
        return (getPreciseScrollDelta() * 120).toInt()
    }

    fun getPreciseScrollDelta(): Double {
        val delta = scroll
        DelayedRun.runNextTickEnd { scroll = 0.0 }
        val options = Minecraft.getInstance().options
        val scrollAmount = if (options.discreteMouseScroll().get()) delta.sign else delta
        return scrollAmount * options.mouseWheelSensitivity().get()
    }

    @JvmStatic
    fun handleScroll(vertical: Double) {
        scroll = vertical
        MouseScrollEvent.post()
        DelayedRun.runNextTickEnd { scroll = 0.0 }
    }

    fun hasScrollDelta(): Boolean = scroll != 0.0

    fun getMouseMoveEventId(): Long = mouseMoveEventId

    fun getScrollEventId(): Long = scrollEventId

    fun getX(): Int {
        return mouse.xpos().toInt()
    }

    fun getY(): Int {
        return mouse.ypos().toInt()
    }

    fun getEventButtonState(): Boolean = buttonStates.any { it }

    fun getEventDY(): Int {
        return deltaMouseY.toInt()
    }

    @JvmStatic
    fun handleMouseButton(input: MouseButtonInfo, action: Int) {
        val button: Int = input.button()
        val key = InputKeys.mouse(button)
        if (action == 1) {
            setButtonState(button, true)
            KeyDownEvent(key).post()
            KeyPressEvent(key).post()
        } else {
            KeyPressEvent(key).post()
            DelayedRun.runNextTickEnd {
                setButtonState(button, false)
            }
        }
    }
}
