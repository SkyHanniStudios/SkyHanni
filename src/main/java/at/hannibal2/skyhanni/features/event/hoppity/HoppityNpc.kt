package at.hannibal2.skyhanni.features.event.hoppity

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.EntityMovementData
import at.hannibal2.skyhanni.data.IslandGraphs
import at.hannibal2.skyhanni.data.IslandGraphs.pathFind
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.model.graph.GraphNodeTag
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.InventoryUpdatedEvent
import at.hannibal2.skyhanni.features.fame.ReminderUtils
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onEnable
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object HoppityNpc {

    private val config get() = HoppityEggsManager.config

    private var lastReminderSent = SimpleTimeMark.farPast()
    private var hoppityYearOpened
        get() = CFApi.profileStorage?.hoppityShopYearOpened ?: -1
        set(value) {
            CFApi.profileStorage?.hoppityShopYearOpened = value
        }

    private val slotsToHighlight = mutableSetOf<Int>()
    private var inShop = false

    @HandleEvent
    fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!HoppityApi.hoppityDetector.isInside()) return
        // TODO maybe we could add an annoying chat message that tells you how many years you have skipped
        //  or the last year you have opened the shop before.
        //  that way we verbally punish non active users in a funny and non harmful way
        hoppityYearOpened = SkyBlockTime.now().year
        scheduleReminder()
        inShop = true
    }

    private val reminderTask = ScheduledTask("hoppity shop reminder") { remind() }

    private fun scheduleReminder() {
        val year = SkyBlockTime.now().year
        val shopIsNew = HoppityApi.isHoppityEvent() && hoppityYearOpened != year
        reminderTask.schedule(if (shopIsNew) lastReminderSent + 2.minutes else HoppityApi.getEventStartMark(year + 1) + 1.seconds)
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.hoppityShopReminder.onEnable(::scheduleReminder)
        scheduleReminder()
    }

    @HandleEvent
    private fun onIslandJoin() = scheduleReminder()

    @HandleEvent
    private fun onBusyEnd() = scheduleReminder()

    private fun remind() {
        if (!isReminderEnabled() || ReminderUtils.isBusy() || SkyBlockUtils.isStrandedProfile) return
        if (!HoppityApi.isHoppityEvent() || CFApi.profileStorage == null) return
        ChatUtils.clickToActionOrDisable(
            "New rabbits are available at §aHoppity's Shop§e!",
            config::hoppityShopReminder,
            actionName = "warp to hub",
            action = {
                HypixelCommands.warp("hub")
                EntityMovementData.onNextTeleport(IslandType.HUB) {
                    IslandGraphs.node("Hoppity", GraphNodeTag.NPC).pathFind(
                        label = "§aHoppity's Shop",
                        condition = { config.hoppityShopReminder.get() },
                    )
                }
            },
        )

        lastReminderSent = SimpleTimeMark.now()
        scheduleReminder()
    }

    @HandleEvent
    fun onInventoryClose(event: InventoryCloseEvent) {
        clear()
    }

    @HandleEvent
    fun onWorldChange() {
        clear()
    }

    @HandleEvent
    fun onInventoryUpdated(event: InventoryUpdatedEvent) {
        if (!inShop) return
        slotsToHighlight.clear()
        for ([slot, item] in event.inventoryItems) {
            if (item.getLore().contains("§eClick to trade!")) {
                slotsToHighlight.add(slot)
            }
        }
    }

    @HandleEvent
    fun onBackgroundDrawn(event: GuiContainerEvent.BackgroundDrawnEvent) {
        if (!isHighlightEnabled()) return
        if (!inShop) return
        for (slot in InventoryUtils.getItemsInOpenChest()) {
            if (slot.containerSlot in slotsToHighlight) {
                slot.highlight(LorenzColor.GREEN.addOpacity(200))
            }
        }
    }

    private fun isHighlightEnabled() = SkyBlockUtils.inSkyBlock && config.highlightHoppityShop
    private fun isReminderEnabled() = SkyBlockUtils.inSkyBlock && config.hoppityShopReminder.get()

    private fun clear() {
        inShop = false
        slotsToHighlight.clear()
    }
}
