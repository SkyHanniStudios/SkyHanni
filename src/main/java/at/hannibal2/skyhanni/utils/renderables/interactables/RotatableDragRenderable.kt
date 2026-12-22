package at.hannibal2.skyhanni.utils.renderables.interactables

import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.animated.rotate.AnimatedRotationLocalStorage
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecoratorOnlyRender
import net.minecraft.core.Direction.Axis

/**
 * Rotates [root] by click and drag. Horizontal drag turns the Y axis, vertical drag the X axis.
 */
class RotatableDragRenderable private constructor(
    override val root: Renderable,
    private val rotationStorage: AnimatedRotationLocalStorage,
    private val sensitivity: Double,
) : RenderableDecoratorOnlyRender {

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        Renderable.currentRenderPassMousePosition?.let { (mouseX, mouseY) ->
            updateDrag(mouseX, mouseY, isHovered(mouseOffsetX, mouseOffsetY))
        }
        root.render(mouseOffsetX, mouseOffsetY)
    }

    private fun updateDrag(mouseX: Int, mouseY: Int, hovered: Boolean) {
        val isMouseHeld = InputKeys.MOUSE_BUTTON_LEFT.isKeyHeld()
        when {
            hovered && isMouseHeld && !rotationStorage.isDragging -> {
                rotationStorage.isDragging = true
                rotationStorage.dragStartX = mouseX
                rotationStorage.dragStartY = mouseY
                rotationStorage.dragStartRotX = rotationStorage.currentRotation[Axis.X]
                rotationStorage.dragStartRotY = rotationStorage.currentRotation[Axis.Y]
            }

            !isMouseHeld -> rotationStorage.isDragging = false
        }
        if (!rotationStorage.isDragging) return
        val deltaX = (mouseX - rotationStorage.dragStartX) * sensitivity
        val deltaY = (mouseY - rotationStorage.dragStartY) * sensitivity
        rotationStorage.currentRotation = rotationStorage.currentRotation
            .applyAxisValue(Axis.Y, rotationStorage.dragStartRotY + deltaX)
            .applyAxisValue(Axis.X, rotationStorage.dragStartRotX - deltaY)
    }

    companion object {
        fun Renderable.Companion.rotatableDrag(
            root: Renderable,
            rotationStorage: AnimatedRotationLocalStorage,
            sensitivity: Double = 1.0,
        ) = RotatableDragRenderable(root, rotationStorage, sensitivity)
    }
}
