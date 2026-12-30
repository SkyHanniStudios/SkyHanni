package at.hannibal2.skyhanni.utils.renderables.interactables

import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecoratorOnlyRender
import at.hannibal2.skyhanni.utils.renderables.interactables.ClickableRenderable.Companion.clickable
import at.hannibal2.skyhanni.utils.renderables.interactables.HoverTipsRenderable.Companion.hoverTips

/**
 * A button that switches through every entry of [universe], forwards on left click and backwards on right click.
 */
class CycleButton<T> internal constructor(
    private val label: String,
    private val current: T,
    private val universe: List<T>,
    private val config: CycleButtonConfig<T>,
) : RenderableDecoratorOnlyRender {
    override val root: Renderable = Renderable.horizontal {
        addString("§7$label §a[")
        add(createButton())
        addString("§a]")
    }

    private fun createButton(): Renderable {
        val name = Renderable.hoverTips("§e${config.getName(current)}") { tips = createTips() }
        return Renderable.clickable(name) {
            onLeftClick { cycle(1) }
            onRightClick { cycle(-1) }
            if (config.enableUniverseScroll) scrollValue = config.scrollValue
        }
    }

    private fun createTips(): List<String> = buildList {
        add("§a$label")
        add(" ")
        for (entry in universe) {
            val name = config.getName(entry)
            add(if (entry == current) "§e▶ $name" else "§7  $name")
        }
        add(" ")
        add("§bRight-click to go backwards!")
        add("§eClick to switch $label!")
        if (config.enableUniverseScroll) add("§8You can also mouse scroll!")
    }

    private fun cycle(step: Int) {
        if ((System.currentTimeMillis() - ChatUtils.lastButtonClicked) < 150) return
        val next = (universe.indexOf(current) + step + universe.size) % universe.size
        config.onChange(universe[next])
        SoundUtils.playClickSound()
        ChatUtils.lastButtonClicked = System.currentTimeMillis()
    }

    companion object {
        fun <T> Renderable.Companion.cycleButton(
            label: String,
            current: T,
            universe: List<T>,
            config: CycleButtonConfig<T>.() -> Unit,
        ): Renderable = CycleButton(label, current, universe, CycleButtonConfig<T>().apply(config))
    }
}

class CycleButtonConfig<T> {
    var getName: (T) -> String = { it.toString() }
    var onChange: (T) -> Unit = {}
    var enableUniverseScroll: Boolean = true
    var scrollValue: ScrollValue = ScrollValue()
}
