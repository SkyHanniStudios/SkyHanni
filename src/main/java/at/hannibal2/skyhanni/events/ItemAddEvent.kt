package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.EnumTypedSkyHanniEvent
import at.hannibal2.skyhanni.data.ItemAddManager
import at.hannibal2.skyhanni.utils.NeuInternalName

class ItemAddEvent<S : ItemAddManager.Source.Type>(
    private val sourceType: S,
    val internalName: NeuInternalName,
    val amount: Int,
) : EnumTypedSkyHanniEvent<S>(sourceType) {
    val source by lazy { sourceType.entry }
}
