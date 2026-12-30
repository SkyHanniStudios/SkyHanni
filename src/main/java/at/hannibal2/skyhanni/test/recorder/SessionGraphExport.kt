package at.hannibal2.skyhanni.test.recorder

/**
 * Writes a recorder session as a Graphviz graph: one box per menu, one edge per click that opened a menu.
 */
object SessionGraphExport {

    fun toDot(session: RecorderSession): String = buildString {
        val ids = session.nodes.keys.withIndex().associate { [index, key] -> key to "n$index" }
        appendLine("digraph recorder {")
        appendLine("    rankdir=LR;")
        appendLine("    node [shape=box];")
        for ([key, node] in session.nodes) {
            val items = node.first.count { !it.filler }
            val label = "${escape(node.title)}\\n${node.slotCount} slots, $items items, ${node.changeCount} changes"
            appendLine("    ${ids[key]} [label=\"$label\"];")
        }
        for ((val from, val slot, val clickType, val to, val item) in session.transitions) {
            val from = ids[from] ?: continue
            val to = ids[to] ?: continue
            val itemName = item?.cleanName?.takeIf { it.isNotBlank() } ?: "slot $slot"
            appendLine("    $from -> $to [label=\"${escape("$itemName, $clickType, slot $slot")}\"];")
        }
        appendLine("}")
    }

    private fun escape(text: String): String = text.replace("\\", "\\\\").replace("\"", "\\\"")
}
