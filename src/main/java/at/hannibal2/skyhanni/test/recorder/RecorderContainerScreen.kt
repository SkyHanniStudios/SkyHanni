package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.utils.compat.SkyHanniContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.ChestMenu

/**
 * The chest screen while the recorder is on. It draws the recorder panel.
 */
class RecorderContainerScreen(
    menu: ChestMenu,
    inventory: Inventory,
    title: Component,
) : SkyHanniContainerScreen(menu, inventory, title) {

    override fun onDrawScreen(mouseX: Int, mouseY: Int, partialTicks: Float) = RecorderPanel.render(maxHeight = height - MARGIN * 2)

    companion object {
        private const val MARGIN = 8
    }
}
