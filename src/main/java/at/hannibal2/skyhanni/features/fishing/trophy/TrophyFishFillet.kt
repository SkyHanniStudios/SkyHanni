package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import org.lwjgl.glfw.GLFW

@SkyHanniModule
object TrophyFishFillet {

    private val MAGMA_FISH = "MAGMA_FISH".toInternalName()

    @HandleEvent
    fun onToolTip(event: ToolTipTextEvent) {
        if (!isEnabled()) return
        if (InventoryUtils.openInventoryName().contains("Sack")) return

        val internalName = event.itemStack.getInternalName()
        val (trophyFish, trophyRarity) = TrophyFish.getRarityPairOrNull(internalName) ?: return
        val baseFilletValue = trophyFish.fillets[trophyRarity] ?: return

        val multiplier = if (GLFW.GLFW_KEY_LEFT_SHIFT.isKeyHeld()) event.itemStack.count else 1
        val filletPrice = multiplier * baseFilletValue * MAGMA_FISH.getPrice()

        event.toolTip.add("§7Fillet: §8${baseFilletValue.addSeparators()} Magmafish §7(§6${filletPrice.shortFormat()}§7)")
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(2, "fishing.trophyFilletTooltip", "fishing.trophyFishing.filletTooltip")
    }

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && SkyHanniMod.feature.fishing.trophyFishing.filletTooltip
}
