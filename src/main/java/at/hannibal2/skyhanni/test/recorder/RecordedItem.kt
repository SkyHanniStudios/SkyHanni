package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.utils.ItemUtils.extraAttributes
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullOwner
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullSignature
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.ItemUtils.toSingleLineLore
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getMinecraftId
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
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
        fun from(slot: Int, stack: SafeItemStack) = RecordedItem(
            slot = slot,
            minecraftId = stack.getMinecraftId().toString(),
            displayName = stack.hoverName.formattedTextCompatLeadingWhiteLessResets(),
            lore = stack.getLoreComponent().map { it.formattedTextCompatLessResets() },
            cleanLore = stack.getCleanLore().toSingleLineLore(),
            internalName = stack.getInternalNameOrNull()?.asString(),
            count = stack.count,
            extraAttributes = stack.extraAttributes.flatten(),
            head = RecordedHeadItem.from(stack),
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

/**
 * A menu item with a copy of its stack. Two are equal when their recorded data is equal.
 */
class MenuItem(slot: Int, val stack: SafeItemStack) {
    val recorded = RecordedItem.from(slot, stack)

    override fun equals(other: Any?): Boolean = other is MenuItem && other.recorded == recorded
    override fun hashCode(): Int = recorded.hashCode()
}

class OpenMenu(val id: Int, val title: String, val slotCount: Int, val items: Map<Int, MenuItem>) {
    val recordedItems: List<RecordedItem> get() = items.values.map { it.recorded }
}
