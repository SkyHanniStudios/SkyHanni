package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.data.menu.MenuChangeRecord
import at.hannibal2.skyhanni.data.menu.RecordedItem
import at.hannibal2.skyhanni.utils.KSerializable

/**
 * One opening of a menu as data: its first content and every change record after it.
 */
@KSerializable
data class MenuStream(
    val title: String,
    val menuType: String,
    val slotCount: Int,
    val first: List<RecordedItem>,
    val records: List<MenuChangeRecord<RecordedItem>>,
)
