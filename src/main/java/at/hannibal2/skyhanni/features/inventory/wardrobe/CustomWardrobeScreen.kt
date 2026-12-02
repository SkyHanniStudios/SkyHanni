package at.hannibal2.skyhanni.features.inventory.wardrobe

import at.hannibal2.skyhanni.utils.AbstractCustomMenuScreen
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.SafeItemStack
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.network.chat.Component
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ChestMenu

class CustomWardrobeScreen(
    menu: ChestMenu,
    title: Component,
) : AbstractCustomMenuScreen(menu, title) {
    private var updateScheduled = false

    override fun getRectangle(): ScreenRectangle = ScreenRectangle(
        CustomWardrobe.renderableTopCorner.first,
        CustomWardrobe.renderableTopCorner.second,
        CustomWardrobe.renderableDimensions.first,
        CustomWardrobe.renderableDimensions.second,
    )

    override fun shouldShowItemList(): Boolean = CustomWardrobe.config.showReiItems.get()

    override fun isSwitchingScreens(): Boolean = CustomWardrobe.switchingScreens

    override fun onInitGui() {
        CustomWardrobe.switchingScreens = false
        CustomWardrobe.updateScreenSize(width to height)
        // slotChanged is called when a screen is opened, so no need to call CustomWardrobe.onInventoryUpdate() here
    }

    override fun onDrawScreen(mouseX: Int, mouseY: Int, partialTicks: Float) {
        CustomWardrobe.renderWardrobeOverlay(this.width, this.height)
    }

    override fun slotChanged(container: AbstractContainerMenu, slotId: Int, stack: SafeItemStack) {
        if (updateScheduled) return
        updateScheduled = true

        DelayedRun.runNextTick {
            updateScheduled = false
            CustomWardrobe.onInventoryUpdate()
        }
    }

    override fun onKeyTyped(typedChar: Char?, key: InputConstants.Key?) {
        CustomWardrobeKeybinds.handlePress()
    }

    override fun onMouseClicked(originalMouseX: Int, originalMouseY: Int, mouseButton: InputConstants.Key) {
        CustomWardrobeKeybinds.handlePress()
    }
}
