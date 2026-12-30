package at.hannibal2.skyhanni.data.menu

import at.hannibal2.skyhanni.utils.ItemUtils.extraAttributes
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullOwner
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullSignature
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.ItemUtils.toSingleLineLore
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getMinecraftId
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import net.minecraft.nbt.CompoundTag
import kotlin.jvm.optionals.getOrNull

@KSerializable
data class RecordedHeadItem(val texture: String, val owner: String? = null, val signature: String? = null) {
    companion object {
        fun from(stack: SafeItemStack): RecordedHeadItem? =
            stack.getSkullTexture()?.let { RecordedHeadItem(it, stack.getSkullOwner(), stack.getSkullSignature()) }
    }
}

/**
 * A menu item with a copy of its stack. Two are equal when their recorded data is equal.
 */
class SnapshotItem private constructor(val slot: Int, val stack: SafeItemStack, val internalName: NeuInternalName) {
    val recorded: RecordedItem by lazy { RecordedItem.from(this) }

    override fun equals(other: Any?): Boolean = other is SnapshotItem && other.recorded == recorded
    override fun hashCode(): Int = recorded.hashCode()

    companion object {
        fun from(slot: Int, stack: SafeItemStack): SnapshotItem {
            // The internal name cache works per stack object and can hold a name resolved before the screen was open
            val copy = stack.copy()
            return SnapshotItem(slot, copy, copy.getInternalName())
        }
    }
}

/**
 * One menu item as plain strings and maps, so it can be stored, matched and tested without an item stack.
 */
@KSerializable
data class RecordedItem(
    val slot: Int,
    val minecraftId: String,
    val displayName: String,
    val lore: List<String>,
    val cleanLore: String,
    val internalName: String? = null,
    val count: Int = 1,
    val extraAttributes: Map<String, String> = emptyMap(),
    val head: RecordedHeadItem? = null,
) {
    val cleanName: String get() = displayName.removeColor()
    val filler: Boolean get() = minecraftId.endsWith("glass_pane") && cleanName.isBlank()

    companion object {
        fun from(item: SnapshotItem) = RecordedItem(
            slot = item.slot,
            minecraftId = item.stack.getMinecraftId().toString(),
            displayName = item.stack.hoverName.formattedTextCompatLeadingWhiteLessResets(),
            lore = item.stack.getLoreComponent().map { it.formattedTextCompatLeadingWhiteLessResets() },
            cleanLore = item.stack.getCleanLore().toSingleLineLore(),
            internalName = item.internalName.takeIf { it != NeuInternalName.NONE }?.asString(),
            count = item.stack.count,
            extraAttributes = item.stack.extraAttributes.flatten(),
            head = RecordedHeadItem.from(item.stack),
        )

        private fun CompoundTag.flatten(prefix: String = ""): Map<String, String> = keySet().flatMap { key ->
            when (val tag = get(key)) {
                null -> emptyList()
                is CompoundTag -> tag.flatten("$prefix$key.").toList()
                else -> listOf("$prefix$key" to (tag.asString().getOrNull() ?: tag.toString()))
            }
        }.toMap()
    }
}
