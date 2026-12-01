package at.hannibal2.skyhanni.compat

import at.hannibal2.skyhanni.events.GuiKeyPressEvent
import at.hannibal2.skyhanni.features.misc.pathfind.NavigateAllApi
import at.hannibal2.skyhanni.features.misc.pathfind.NavigationHelper
import at.hannibal2.skyhanni.mixins.transformers.compat.RepoLibShopRecipeAccessor
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.itemNameWithoutColor
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.compat.SkyHanniBaseScreen
import at.hannibal2.skyhanni.utils.compat.SkyHanniGuiContainer
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import com.operationpotato.itemlist.api.HoveredItemManager
import com.operationpotato.itemlist.api.Plugin
import com.operationpotato.itemlist.api.RecipeButtonManager
import com.operationpotato.itemlist.api.supportedscreen.ScreenBounds
import com.operationpotato.itemlist.api.supportedscreen.SupportedScreenManager
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.network.chat.Component
import java.util.Optional

@SkyHanniModule
object SkyBlockItemListPlugin : Plugin {

    private val npcNamePattern by RepoPattern.pattern("compat.itemlist.npc_name", "(?<name>.+) (?<category>\\(\\w+\\))")

    override fun registerSupportedScreens(manager: SupportedScreenManager) {
        manager.addProvider(SkyHanniBaseScreen::class.java) { screen, _, _ ->
            if (screen.shouldShowItemList()) {
                return@addProvider Optional.of(ScreenBounds(screen.rectangle.left(), screen.rectangle.right()))
            }
            return@addProvider Optional.empty()
        }
    }

    override fun registerHoveredItems(manager: HoveredItemManager) {
        manager.addConsumer { screen, stack, _ ->
            if (screen !is SkyHanniGuiContainer) return@addConsumer false
            val event = GuiKeyPressEvent.GuiKeyboardKeyPressEvent(screen, stack)
            event.post()
            return@addConsumer event.isCancelled
        }
    }

    override fun registerRecipeButtons(manager: RecipeButtonManager) {
        manager.addProvider { obj, _ ->
            val shopRecipe = obj as? RepoLibShopRecipeAccessor ?: return@addProvider Optional.empty()
            Optional.of(
                Button.builder(Component.literal("N")) {
                    npcNamePattern.matchMatcher(shopRecipe.npc().toInternalName().itemNameWithoutColor) {
                        val fixedName = group("name")
                        // TODO: make this support crossisland pathfinding
                        NavigationHelper.nagivateAsync(fixedName.lowercase())
                    }
                }.apply {
                    tooltip(Tooltip.create(Component.literal("Pathfind to NPC using SkyHanni.")))
                    size(12, 12)
                }.build(),
            )
        }
    }
}
