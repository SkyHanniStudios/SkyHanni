package at.hannibal2.skyhanni.features.itemabilities.abilitycooldown

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemAbilityJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemAbilityTriggerType
import at.hannibal2.skyhanni.events.ActionBarUpdateEvent
import at.hannibal2.skyhanni.events.ItemClickEvent
import at.hannibal2.skyhanni.events.PlaySoundEvent
import at.hannibal2.skyhanni.events.RenderGuiItemOverlayEvent
import at.hannibal2.skyhanni.events.RenderItemTipEvent
import at.hannibal2.skyhanni.events.RenderObject
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniTickEvent
import at.hannibal2.skyhanni.features.nether.ashfang.AshfangFreezeCooldown
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.CachedItemData.Companion.cachedData
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getAbilityScrolls
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getItemId
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getItemUuid
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.mapKeysNotNull
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object ItemAbilityCooldown {

    private val config get() = SkyHanniMod.feature.inventory.itemAbilities

    private val repoReloadCoroutine = CoroutineSettings("item ability cooldown repo reload")

    private val WITHER_SCROLL_IDS = setOf("WITHER_SHIELD_SCROLL", "SHADOW_WARP_SCROLL", "IMPLOSION_SCROLL")
    private const val WITHER_IMPACT_ID = "WITHER_IMPACT"

    private var abilities = emptyList<ItemAbility>()
    private var items = emptyMap<String, List<ItemText>>()
    private var abilityItems = emptyMap<SafeItemStack, List<ItemAbility>>()

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) = repoReloadCoroutine.launch {
        val data = event.getConstantAsync<Map<String, ItemAbilityJson>>("ItemAbilities")
        DelayedRun.runOrNextTick {
            abilities = ItemAbility.fromRepo(data, abilities)
            abilityItems = emptyMap()
        }
    }

    @HandleEvent
    fun onPlaySound(event: PlaySoundEvent) {
        if (!isEnabled()) return
        for (ability in abilities) {
            val trigger = ability.soundTriggers.firstOrNull { it.sound?.matches(event) == true } ?: continue
            if (trigger.requiresClick && !ability.wasRecentlyClicked()) continue
            ability.activate(trigger.activation)
        }
    }

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        val message = event.cleanMessage
        for (ability in abilities) {
            val trigger = ability.textTriggers.firstOrNull { it.matches(ItemAbilityTriggerType.CHAT, message) } ?: continue
            if (trigger.requiresClick && !ability.wasRecentlyClicked()) continue
            ability.activate(trigger.activation)
        }
    }

    @HandleEvent
    fun onActionBarUpdate(event: ActionBarUpdateEvent) {
        if (!isEnabled()) return
        val message = event.actionBar.removeColor()
        for (ability in abilities) {
            val trigger = ability.textTriggers.firstOrNull { it.matches(ItemAbilityTriggerType.ACTION_BAR, message) }
            val changed = trigger !== ability.lastActionBarTrigger
            ability.lastActionBarTrigger = trigger
            if (trigger == null || !changed) continue
            if (trigger.requiresClick && !ability.wasRecentlyClicked()) continue
            ability.activate(trigger.activation)
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onItemClick(event: ItemClickEvent) {
        if (!isEnabled() || AshfangFreezeCooldown.isCurrentlyFrozen()) return
        val itemInHand = event.itemInHand ?: return
        for (ability in getAbilities(itemInHand)) {
            ability.setItemClick()
        }
    }

    @HandleEvent
    fun onWorldChange() {
        for (ability in abilities) {
            ability.reset()
        }
    }

    private fun isEnabled(): Boolean = SkyBlockUtils.inSkyBlock && config.itemAbilityCooldown

    @HandleEvent
    fun onTick(event: SkyHanniTickEvent) {
        if (!isEnabled()) return

        checkHotBar(event.isMod(10))
    }

    private fun checkHotBar(recheckInventorySlots: Boolean = false) {
        if (recheckInventorySlots || abilityItems.isEmpty()) {
            abilityItems = ItemUtils.getItemsInInventory(true).associateWith { getAbilities(it) }
        }

        items = abilityItems.entries.associateByTo(
            mutableMapOf(),
            { it.key.getIdentifier() },
            { kp -> kp.value.map { createItemText(it) } },
        ).mapKeysNotNull { it.key }
    }

    private fun createItemText(ability: ItemAbility): ItemText {
        if (!ability.isActive()) {
            val readyText = if (config.itemAbilityShowWhenReady) "R" else ""
            return ItemText(LorenzColor.GREEN, readyText, false, ability.alternativePosition)
        }
        val color = ability.timerColor ?: if (ability.remaining() < 600.milliseconds) LorenzColor.RED else LorenzColor.YELLOW
        return ItemText(color, ability.getDurationText(), true, ability.alternativePosition)
    }

    @HandleEvent
    fun onRenderItemTip(event: RenderItemTipEvent) {
        if (!isEnabled()) return

        val stack = event.stack

        val guiOpen = MinecraftCompat.screen != null
        val uuid = stack.getIdentifier() ?: return
        val list = items[uuid] ?: return

        for (itemText in list) {
            if (guiOpen && !itemText.active) continue
            val color = itemText.color
            val renderObject = RenderObject(color.getChatColor() + itemText.text)
            if (itemText.alternativePosition) {
                renderObject.offsetX = -8
                renderObject.offsetY = -10
            }
            event.renderObjects.add(renderObject)
        }
    }

    @HandleEvent
    fun onRenderItem(event: RenderGuiItemOverlayEvent) {
        if (!isEnabled()) return
        if (!config.itemAbilityCooldownBackground) return

        val guiOpen = MinecraftCompat.screen != null
        val stack = event.stack

        val uuid = stack?.getIdentifier() ?: return
        val list = items[uuid] ?: return

        for (itemText in list) {
            if (guiOpen && !itemText.active) continue
            val color = itemText.color

            // fix multiple problems when having multiple abilities
            var opacity = 130
            if (color == LorenzColor.GREEN) {
                opacity = 80
                if (!config.itemAbilityShowWhenReady) return
            }
            event.highlight(color.addOpacity(opacity))
        }
    }

    private fun SafeItemStack.getIdentifier(): String? =
        cachedData.identifier ?: fetchIdentifier().also { cachedData.identifier = it }

    private fun SafeItemStack.fetchIdentifier() = getItemUuid() ?: getItemId()

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(31, "itemAbilities", "inventory.itemAbilities")
    }

    private fun getAbilities(stack: SafeItemStack): List<ItemAbility> {
        val internalName = stack.getInternalName()
        return getScrollAbilities(stack) + abilities.filter { internalName in it.internalNames }
    }

    private fun getScrollAbilities(stack: SafeItemStack): List<ItemAbility> {
        val scrolls = stack.getAbilityScrolls()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val found = abilities.filter { ability -> ability.internalNames.any { it in scrolls } }
        if (found.count { it.id in WITHER_SCROLL_IDS } == WITHER_SCROLL_IDS.size) {
            return abilities.filter { it.id == WITHER_IMPACT_ID }
        }
        return found
    }

    class ItemText(
        val color: LorenzColor,
        val text: String,
        val active: Boolean,
        val alternativePosition: Boolean,
    )
}
