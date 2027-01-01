package at.hannibal2.skyhanni.utils.renderables

import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.utils.renderables.container.ScrollListRenderableConfig
import at.hannibal2.skyhanni.utils.renderables.container.SearchBoxRenderable
import at.hannibal2.skyhanni.utils.renderables.container.SearchBoxRenderableConfig
import at.hannibal2.skyhanni.utils.renderables.container.SearchableScrollList
import at.hannibal2.skyhanni.utils.renderables.container.SearchableVerticalContainer
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecoratorOnlyRender
import at.hannibal2.skyhanni.utils.renderables.primitives.textInput

/**
 * A list of [Searchable]s with a search field above it. The list keeps its height while entries are filtered out.
 */
class SearchableListRenderable internal constructor(
    items: List<Searchable>,
    textInput: TextInput,
    config: SearchableListRenderableConfig,
) : RenderableDecoratorOnlyRender {
    override val root = config.withSearchField(config.createList(items, textInput), textInput)

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) = root.render(mouseOffsetX, mouseOffsetY)

    companion object {
        fun Renderable.Companion.searchableList(
            items: List<Searchable>,
            textInput: TextInput,
            config: SearchableListRenderableConfig.() -> Unit,
        ): Renderable = SearchableListRenderable(items, textInput, SearchableListRenderableConfig().apply(config))
    }
}

/**
 * With a [height] the list scrolls, without one it shows every entry. The search field takes input while the list is hovered,
 * or after a click with [focusOnClick].
 */
class SearchableListRenderableConfig : ScrollListRenderableConfig() {
    var height: Int? = null

    private var clickField: ((textInput: TextInput, width: Int) -> Renderable)? = null

    fun focusOnClick(isActive: () -> Boolean, onActivate: () -> Unit) {
        clickField = { textInput, width -> Renderable.textInput(textInput, isActive, onActivate, width) }
    }

    internal fun createList(items: List<Searchable>, textInput: TextInput): Renderable {
        val content = items.associate<Searchable, Renderable, String?> { it to it.searchText }
        val height = height
            ?: return SearchableVerticalContainer(content, spacing = 1, textInput, LIST_KEY, horizontalAlign, verticalAlign)
        return SearchableScrollList(content, height, textInput, LIST_KEY, this)
    }

    internal fun withSearchField(list: Renderable, textInput: TextInput): Renderable {
        val field = clickField?.invoke(textInput, list.width)
        if (field != null) return Renderable.vertical(field, list, spacing = 4)
        val config = SearchBoxRenderableConfig(textInput = textInput, bypassChecks = bypassChecks, condition = condition)
        return SearchBoxRenderable(list, SEARCH_PREFIX, config)
    }

    private companion object {
        const val LIST_KEY = 1
    }
}
