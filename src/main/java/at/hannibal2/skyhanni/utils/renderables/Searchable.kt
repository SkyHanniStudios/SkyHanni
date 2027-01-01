package at.hannibal2.skyhanni.utils.renderables

import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.renderables.SearchableListRenderable.Companion.searchableList
import at.hannibal2.skyhanni.utils.renderables.container.table.SearchableTable.Companion.searchableTable
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecoratorOnlyRender

/**
 * A renderable that a search can filter out. Without a [searchText] it always stays visible.
 */
interface Searchable : Renderable {
    val searchText: String?
}

private class SearchableRenderable(
    override val root: Renderable,
    override val searchText: String?,
) : Searchable, RenderableDecoratorOnlyRender {
    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) = root.render(mouseOffsetX, mouseOffsetY)
}

fun Renderable.toSearchable(searchText: String? = null): Searchable = SearchableRenderable(this, searchText?.removeColor())
const val SEARCH_PREFIX = "§eSearch: §7"

@Deprecated("Use Renderable.searchableList with a config block instead")
fun List<Searchable>.buildSearchBox(
    textInput: SearchTextInput,
): Renderable = Renderable.searchableList(this, textInput) {}

@Deprecated("Use Renderable.searchableList with a config block instead")
fun List<Searchable>.buildSearchableScrollable(
    height: Int,
    textInput: SearchTextInput,
    scrollValue: ScrollValue = ScrollValue(),
    velocity: Double = 2.0,
): Renderable = Renderable.searchableList(this, textInput) {
    this.height = height
    this.scrollValue = scrollValue
    this.velocity = velocity
}

fun Map<List<Renderable>, String>.buildSearchableTable(textInput: SearchTextInput): Renderable {
    val key = 0
    return Renderable.searchBox(
        Renderable.searchableTable(toMap(), textInput = textInput, key = key + 1),
        SEARCH_PREFIX,
        onUpdateSize = {},
        textInput = textInput,
        key = key,
    )
}
