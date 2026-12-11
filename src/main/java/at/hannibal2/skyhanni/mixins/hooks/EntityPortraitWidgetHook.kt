package at.hannibal2.skyhanni.mixins.hooks

object EntityPortraitWidgetHook {
    private var mouseX: Float? = null
    private var mouseY: Float? = null

    fun withMouse(x: Float, y: Float, action: () -> Unit) {
        mouseX = x
        mouseY = y
        try {
            action()
        } finally {
            mouseX = null
            mouseY = null
        }
    }

    @JvmStatic
    fun adjustX(value: Double, vanillaMouse: Int, rotationScale: Float): Double = adjust(value, vanillaMouse, mouseX, rotationScale)

    @JvmStatic
    fun adjustY(value: Double, vanillaMouse: Int, rotationScale: Float): Double = adjust(value, vanillaMouse, mouseY, rotationScale)

    private fun adjust(value: Double, vanillaMouse: Int, mouse: Float?, rotationScale: Float): Double =
        mouse?.let { value + (vanillaMouse - it) * rotationScale } ?: value
}
