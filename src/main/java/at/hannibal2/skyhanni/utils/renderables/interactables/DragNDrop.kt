package at.hannibal2.skyhanni.utils.renderables.interactables

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecoratorOnlyRender
import at.hannibal2.skyhanni.utils.renderables.interactables.ClickableRenderable.Companion.clickable
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import net.minecraft.world.level.block.Blocks

@SkyHanniModule
object DragNDrop {

    private var currentDrag: DragItem<*>? = null

    private var isInvalidDrop = false

    private val BUTTON_MAPPED = InputKeys.MOUSE_BUTTON_LEFT

    private val invalidItem by lazy {
        Renderable.item(SafeItemStack(Blocks.BARRIER)) { scale = 1.0 }
    }

    @HandleEvent
    fun onGuiContainerBeforeDraw(event: GuiContainerEvent.PreDraw) {
        isInvalidDrop = false
    }

    @HandleEvent
    fun onGuiContainerAfterDraw(event: GuiContainerEvent.PostDraw) {
        val item = currentDrag ?: return
        if (!BUTTON_MAPPED.isKeyHeld()) {
            currentDrag = null
            return
        }
        DrawContextUtils.translate(event.mouseX.toFloat(), event.mouseY.toFloat())
        if (isInvalidDrop) {
            invalidItem.render(event.mouseX, event.mouseY)
        } else {
            item.onRender(event.mouseX, event.mouseY)
        }
        DrawContextUtils.translate(-event.mouseX.toFloat(), -event.mouseY.toFloat())
    }

    fun Renderable.Companion.draggable(
        item: () -> DragItem<*>,
        content: Renderable,
        config: InteractionConfig.() -> Unit,
    ): Renderable {
        val dragConfig = InteractionConfig().apply(config)
        return Renderable.clickable(content) {
            bypassChecks = dragConfig.bypassChecks
            condition = dragConfig.condition
            onLeftClick { currentDrag = item() }
        }
    }

    fun Renderable.Companion.droppable(drop: Droppable, content: Renderable, config: InteractionConfig.() -> Unit): Renderable =
        DroppableRenderable(content, drop, InteractionConfig().apply(config))

    @Deprecated("Use Renderable.draggable with a config block instead")
    fun Renderable.Companion.draggable(
        display: Renderable,
        item: () -> DragItem<*>,
        bypassChecks: Boolean = false,
        condition: () -> Boolean = { true },
    ): Renderable = Renderable.draggable(item, display) {
        this.bypassChecks = bypassChecks
        this.condition = condition
    }

    @Deprecated("Use Renderable.droppable with a config block instead")
    fun Renderable.Companion.droppable(
        display: Renderable,
        drop: Droppable,
        bypassChecks: Boolean = false,
        condition: () -> Boolean = { true },
    ): Renderable = Renderable.droppable(drop, display) {
        this.bypassChecks = bypassChecks
        this.condition = condition
    }

    private class DroppableRenderable(
        override val root: Renderable,
        private val drop: Droppable,
        private val config: InteractionConfig,
    ) : RenderableDecoratorOnlyRender {
        override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
            if (config.isActive(this, mouseOffsetX, mouseOffsetY)) handelDroppable(drop)
            root.render(mouseOffsetX, mouseOffsetY)
        }
    }

    private fun handelDroppable(drop: Droppable) {
        val item = currentDrag ?: return
        if (drop.validTarget(item.get())) {
            if (!BUTTON_MAPPED.isKeyHeld()) {
                drop.handle(item.get())
                currentDrag = null
            }
        } else {
            isInvalidDrop = true
        }

    }
}

fun SafeItemStack.toDragItem(scale: Double = 1.0) = object : DragItem<SafeItemStack> {

    val render = Renderable.item(this@toDragItem) {
        this.scale = scale
        xSpacing = 0
    }

    override fun get(): SafeItemStack = this@toDragItem

    override fun onRender(mouseX: Int, mouseY: Int) = render.render(mouseX, mouseY)
}

interface DragItem<T> {

    fun get(): T
    fun onRender(mouseX: Int, mouseY: Int)

}

interface Droppable {

    fun handle(drop: Any?)
    fun validTarget(item: Any?): Boolean
}
