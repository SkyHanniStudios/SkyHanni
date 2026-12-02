package at.hannibal2.skyhanni.utils.renderables

import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyClicked
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.compat.MouseCompat
import com.mojang.blaze3d.platform.InputConstants

abstract class ScrollInput(
    protected val scrollValue: ScrollValue,
    protected val minValue: Int,
    protected val maxValue: Int,
    protected val velocity: Double,
    protected val dragScrollMouseButton: InputConstants.Key?,
    startValue: Double?,
) {

    init {
        scrollValue.init(startValue ?: minValue.toDouble())
        coerceInLimit()
    }

    protected var scroll
        set(value) {
            scrollValue.setValue(value)
        }
        get() = scrollValue.getValue()

    fun atMinimum() = scroll <= minValue
    fun atMaximum() = scroll >= maxValue
    fun asInt() = scroll.toInt()
    fun asDouble() = scroll
    fun asDirection() =
        if (scroll == 0.0) ScrollDirection.NONE
        else if (scroll > 0.0) ScrollDirection.DOWN
        else ScrollDirection.UP

    enum class ScrollDirection {
        NONE,
        UP,
        DOWN,
    }

    protected fun coerceInLimit() =
        if (maxValue < minValue) {
            scroll = minValue.toDouble()
        } else {
            scroll = scroll.coerceIn(minValue.toDouble(), maxValue.toDouble())
        }

    protected fun consumeMouseMoveEvent(): Boolean = scrollValue.consumeMouseMoveEvent()
    protected fun consumeScrollEvent(): Boolean = scrollValue.consumeScrollEvent()
    protected fun isPureScrollEvent() = scrollValue.isPureScrollEvent()

    abstract fun update(isValid: Boolean)

    companion object {

        open class Vertical(
            scrollValue: ScrollValue,
            minHeight: Int,
            maxHeight: Int,
            velocity: Double,
            dragScrollMouseButton: InputConstants.Key? = null,
            startValue: Double? = null,
        ) : ScrollInput(scrollValue, minHeight, maxHeight, velocity, dragScrollMouseButton, startValue) {
            override fun update(isValid: Boolean) {
                if (maxValue < minValue) return
                if (!isValid) return
                var changed = false
                if (
                    dragScrollMouseButton != null &&
                    scrollValue.thumbGrabOffset == null &&
                    dragScrollMouseButton.isKeyHeld() &&
                    consumeMouseMoveEvent()
                ) {
                    scroll += MouseCompat.getEventDY() * velocity
                    changed = true
                }
                if (consumeScrollEvent()) {
                    val deltaWheel = MouseCompat.getPreciseScrollDelta()
                    scroll += -deltaWheel * 2.5 * velocity
                    changed = true
                }
                if (changed) coerceInLimit()
            }

            fun updateThumbDrag(localMouseY: Int?, overTrack: Boolean, thumbY: Int, thumbHeight: Int, trackHeight: Int) {
                val held = InputKeys.MOUSE_BUTTON_LEFT.isKeyHeld()
                val pressed = held && !scrollValue.wasLeftMouseHeld
                scrollValue.wasLeftMouseHeld = held
                if (!held) {
                    if (scrollValue.thumbGrabOffset != null) InputKeys.MOUSE_BUTTON_LEFT.isKeyClicked()
                    scrollValue.thumbGrabOffset = null
                    return
                }
                val mouseY = localMouseY ?: return
                val grabOffset = scrollValue.thumbGrabOffset ?: run {
                    if (!overTrack || !pressed) return
                    InputKeys.MOUSE_BUTTON_LEFT.isKeyClicked()
                    (mouseY - thumbY).takeIf { it in 0 until thumbHeight } ?: (thumbHeight / 2)
                }
                scrollValue.thumbGrabOffset = grabOffset
                val travel = (trackHeight - thumbHeight).coerceAtLeast(1)
                scroll = minValue + (mouseY - grabOffset).toDouble() / travel * (maxValue - minValue)
                coerceInLimit()
            }
        }

        /**
         * Instead of storing a state here, we are solely storing a -1/1 value for the scroll status.
         * Should not be used to hold actual data, but rather as a tracker for pure scroll events.
         */
        class PureVertical(
            scrollValue: ScrollValue = ScrollValue(),
        ) : Vertical(scrollValue, -1, 1, 1.0, null, 0.0) {
            override fun update(isValid: Boolean) {
                // For pure events, we don't care about tracking state
                // and only care about tracking a 1/-1 for the scroll status.
                // We reset to 0 to avoid repeatedly applying the same scroll value.
                dispose()
                if (!isPureScrollEvent()) return

                // Otherwise we let the parent class handle the rest.
                super.update(isValid)
            }

            fun dispose() {
                scroll = 0.0
            }
        }

    }
}

class ScrollValue {
    private var field: Double? = null
    internal var thumbGrabOffset: Int? = null
    internal var wasLeftMouseHeld = false
    private var lastMouseMoveEventId = 0L
    private var lastScrollEventId = 0L
    private var lastMouseX = 0
    private var lastMouseY = 0

    fun getValue(): Double =
        field ?: throw IllegalStateException("ScrollValue should be initialized before get.")

    fun setValue(value: Double) {
        field = value
    }

    fun init(value: Double) {
        if (field != null) return
        field = value
    }

    fun isMouseEventValid(): Boolean = consumeScrollEvent()

    fun consumeMouseMoveEvent(): Boolean {
        val eventId = MouseCompat.getMouseMoveEventId()
        if (eventId == lastMouseMoveEventId) return false
        lastMouseMoveEventId = eventId
        return true
    }

    fun consumeScrollEvent(): Boolean {
        val eventId = MouseCompat.getScrollEventId()
        if (eventId == lastScrollEventId || !MouseCompat.hasScrollDelta()) return false
        lastScrollEventId = eventId
        return true
    }

    fun isPureScrollEvent(): Boolean {
        val mouseX = MouseCompat.getX()
        val mouseY = MouseCompat.getY()
        val isScrollEvent = MouseCompat.hasScrollDelta()
        val hasMouseMoved = mouseX != lastMouseX || mouseY != lastMouseY

        // Update last mouse position
        lastMouseX = mouseX
        lastMouseY = mouseY

        return isScrollEvent && !hasMouseMoved
    }
}
