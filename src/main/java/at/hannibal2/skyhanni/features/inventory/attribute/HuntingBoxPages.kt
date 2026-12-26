package at.hannibal2.skyhanni.features.inventory.attribute

import at.hannibal2.skyhanni.utils.NeuInternalName

internal class HuntingBoxPages {
    private val pages = mutableMapOf<Int, Set<NeuInternalName>>()
    private var pageCount = 0

    fun clear() = pages.clear()

    fun update(page: Int, total: Int, shards: Set<NeuInternalName>): Set<NeuInternalName>? {
        if (page !in 1..total) return null
        if (page == 1 || total != pageCount) clear()
        pageCount = total
        pages[page] = shards
        if (pages.size < total) return null
        return if (total == 1) shards else pages.values.flatMapTo(mutableSetOf()) { it }
    }
}
