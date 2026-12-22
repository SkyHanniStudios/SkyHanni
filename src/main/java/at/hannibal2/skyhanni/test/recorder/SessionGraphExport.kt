package at.hannibal2.skyhanni.test.recorder

/**
 * Writes a recorder session as a Graphviz graph: one box per menu, one edge per click that opened a menu.
 */
object SessionGraphExport {

    fun toDot(session: RecorderSession): String = buildString {
        val ids = session.nodes.keys.withIndex().associate { (index, key) -> key to "n$index" }
        appendLine("digraph recorder {")
        appendLine("    rankdir=LR;")
        appendLine("    node [shape=box];")
        for ((key, node) in session.nodes) {
            val items = node.first.count { !it.filler }
            val label = "${escape(node.title)}\\n${node.menuType}, $items items, ${node.changeCount} changes"
            appendLine("    ${ids[key]} [label=\"$label\"];")
        }
        for (transition in session.transitions) {
            val from = ids[transition.from] ?: continue
            val to = ids[transition.to] ?: continue
            val item = transition.item?.cleanName?.takeIf { it.isNotBlank() } ?: "slot ${transition.slot}"
            val label = escape("$item, ${transition.clickType}, slot ${transition.slot}")
            appendLine("    $from -> $to [label=\"$label\"];")
        }
        appendLine("}")
    }

    private fun escape(text: String): String = text.replace("\\", "\\\\").replace("\"", "\\\"")
}
