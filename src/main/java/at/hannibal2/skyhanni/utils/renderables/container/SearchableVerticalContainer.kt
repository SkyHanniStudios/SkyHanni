package at.hannibal2.skyhanni.utils.renderables.container

import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable

// TODO
internal class SearchableVerticalContainer(
    content: Map<Renderable, String?>,
    spacing: Int,
    textInput: TextInput,
    key: Int,
    horizontalAlign: RenderUtils.HorizontalAlignment,
    verticalAlign: RenderUtils.VerticalAlignment,
) : VerticalContainerRenderable(
    content.keys,
    spacing,
    horizontalAlign,
    verticalAlign,
) {
    init {
        renderables = Renderable.filterList(content, textInput.textBox)
        textInput.onTextChange(key) {
            // null = ignored, never filtered
            renderables = Renderable.filterList(content, it)
        }
    }
}
