package at.hannibal2.skyhanni.utils.renderables.primitives

import at.hannibal2.skyhanni.utils.renderables.Renderable

/** Builds its content each time it is drawn. Only for text that shows a time, everything around it belongs in a normal renderable. */
class LiveRenderable internal constructor(private val build: () -> Renderable) : Renderable {

    private var current = build()

    override val width get() = current.width
    override val height get() = current.height
    override val horizontalAlign get() = current.horizontalAlign
    override val verticalAlign get() = current.verticalAlign

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        current = build()
        current.render(mouseOffsetX, mouseOffsetY)
    }
}

fun Renderable.Companion.live(build: () -> Renderable) = LiveRenderable(build)
