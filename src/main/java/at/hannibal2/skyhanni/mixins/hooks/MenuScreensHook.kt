package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.features.inventory.wardrobe.CustomWardrobe
import at.hannibal2.skyhanni.features.inventory.wardrobe.CustomWardrobeEditScreen
import at.hannibal2.skyhanni.features.inventory.wardrobe.CustomWardrobeScreen
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.OtherModsSettings
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.unformattedTextCompat
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.MenuType

// Reference: https://github.com/SkyblockerMod/Skyblocker/blob/main/src/main/java/de/hysky/skyblocker/mixins/MenuScreensConstructorMixin.java
object MenuScreensHook {
    @JvmStatic
    fun <T : AbstractContainerMenu> openCustomMenu(
        name: Component,
        type: MenuType<T>,
        client: Minecraft,
        id: Int,
    ): Boolean {
        if (!SkyBlockUtils.inSkyBlock) return false

        val player = client.player ?: return false
        val inventory = player.inventory
        val inventoryName = name.unformattedTextCompat()

        if (openCustomWardrobe(inventoryName, name, type, client, id, inventory)) {
            return true
        }

        return false
    }

    private fun <T : AbstractContainerMenu> openCustomWardrobe(
        inventoryName: String,
        name: Component,
        type: MenuType<T>,
        client: Minecraft,
        id: Int,
        inventory: Inventory,
    ): Boolean {
        if (!CustomWardrobe.shouldReplace(inventoryName)) return false

        val menu = type.create(id, inventory) as? ChestMenu ?: return false

        warnSkyCubedWardrobe()

        client.player?.containerMenu = menu

        when (val screen = MinecraftCompat.screen) {
            is CustomWardrobeScreen -> screen.changeHandler(menu, name)
            is CustomWardrobeEditScreen ->
                MinecraftCompat.screen = CustomWardrobeEditScreen(menu, inventory, name)
            else ->
                MinecraftCompat.screen = CustomWardrobeScreen(menu, name)
        }

        return true
    }

    private fun warnSkyCubedWardrobe() {
        if (
            !PlatformUtils.isModInstalled("skycubed") ||
            !OtherModsSettings.skycubed.isEnabled("screens.wardrobe.enabled")
        ) return

        ChatUtils.clickToActionOrDisable(
            "SkyHanni's wardrobe breaks with SkyCubed's wardrobe",
            CustomWardrobe.config::enabled,
            "turn off SkyCubed's wardrobe",
            { removeSkyCubedWardrobe() },
        )
    }

    private fun removeSkyCubedWardrobe() {
        val skycubed = OtherModsSettings.skycubed
        if (skycubed.isEnabled("screens.wardrobe.enabled")) {
            skycubed.setBoolean("screens.wardrobe.enabled", false)
            ChatUtils.chat("§aDisabled SkyCubed's wardrobe!")
        } else {
            ChatUtils.userError("SkyCubed's wardrobe is already disabled!")
        }
    }
}
