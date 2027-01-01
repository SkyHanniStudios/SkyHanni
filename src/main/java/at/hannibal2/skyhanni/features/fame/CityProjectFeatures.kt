package at.hannibal2.skyhanni.features.fame

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.EntityMovementData
import at.hannibal2.skyhanni.data.IslandGraphs
import at.hannibal2.skyhanni.data.IslandGraphs.pathFind
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.model.graph.GraphNodeTag
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.skyblock.GraphAreaChangeEvent
import at.hannibal2.skyhanni.features.inventory.bazaar.BazaarApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onEnable
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.InventoryUtils.getUpperItems
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.LoreCostUtils.readLoreCosts
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SignUtils
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SkyblockCurrency
import at.hannibal2.skyhanni.utils.TimeUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addItemStack
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.client.gui.screens.inventory.SignEditScreen
import net.minecraft.world.inventory.ChestMenu
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object CityProjectFeatures {

    private val config get() = SkyHanniMod.feature.event.cityProject

    private var display: Renderable? = null
    private var inInventory = false
    private var lastReminderSend = SimpleTimeMark.farPast()

    private val patternGroup = RepoPattern.group("fame.projects")
    private val contributeAgainPattern by patternGroup.pattern(
        "contribute",
        "§7Contribute again: §e(?<time>.*)",
    )
    private val completedPattern by patternGroup.pattern(
        "completed",
        "§aProject is (?:being built|released)!",
    )

    private val reminderTask = ScheduledTask("city project reminder") { remind() }

    private fun scheduleReminder() {
        val participationTime = ProfileStorageData.playerSpecific?.nextCityProjectParticipationTime ?: return
        if (!participationTime.isFarPast()) reminderTask.schedule(maxOf(participationTime, lastReminderSend + 30.seconds))
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.dailyReminder.onEnable(::scheduleReminder)
        scheduleReminder()
    }

    @HandleEvent
    private fun onBusyEnd() = scheduleReminder()

    @HandleEvent
    private fun onAreaChange(event: GraphAreaChangeEvent) {
        if (event.previousArea == "Community Center") scheduleReminder()
    }

    private fun remind() {
        if (!SkyBlockUtils.onHypixel || !config.dailyReminder.get()) return
        if (ReminderUtils.isBusy() || SkyBlockUtils.graphArea == "Community Center") return
        lastReminderSend = SimpleTimeMark.now()
        scheduleReminder()

        ChatUtils.clickToActionOrDisable(
            "Daily City Project Reminder!",
            config::dailyReminder,
            actionName = "warp to Elizabeth",
            action = {
                HypixelCommands.warp("elizabeth")
                EntityMovementData.onNextTeleport(IslandType.HUB) {

                    IslandGraphs.node("City Project", GraphNodeTag.POI).pathFind(
                        label = "§aCity Project",
                        condition = { config.dailyReminder.get() },
                    )
                }
            },
        )
    }

    @HandleEvent
    private fun onInventoryClose() {
        inInventory = false
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {

        inInventory = false
        if (!inCityProject(event.inventoryItems)) return
        inInventory = true

        if (config.showMaterials) {
            // internal name -> amount
            val materials = mutableMapOf<NeuInternalName, Long>()
            for (item in event.inventoryItems.values) {
                if (item.hoverName.string != "Contribute this component!") continue
                fetchMaterials(item, materials)
            }

            display = buildDisplay(materials)
        }

        if (config.showReady) {
            showWhenReady(event.inventoryItems)
        }
    }

    private fun showWhenReady(inventoryItems: Map<Int, SafeItemStack>) {
        var nextTime = SimpleTimeMark.farFuture()
        val now = SimpleTimeMark.now()
        for (item in inventoryItems.values) {

            val lore = item.getLore()
            val completed = lore.lastOrNull()?.let { completedPattern.matches(it) } ?: false
            if (completed) continue
            contributeAgainPattern.firstMatcher(lore) {
                val rawTime = group("time")
                val duration = if (rawTime.contains("Soon!")) {
                    5.seconds
                } else {
                    // hypixel rounds down to the next full minute, it shows "1m" when it is in fact 1-2 minutes, and "0m" for the last 60s
                    TimeUtils.getDuration(rawTime).let {
                        if (it < 1.hours) it + 1.minutes else it
                    }
                }
                val endTime = now + duration
                if (endTime < nextTime) {
                    nextTime = endTime
                }
            }
            if (item.hoverName.string != "Contribute this component!") continue
            nextTime = now
        }
        ProfileStorageData.playerSpecific?.nextCityProjectParticipationTime = nextTime
        scheduleReminder()
    }

    private fun inCityProject(inventoryItems: Map<Int, SafeItemStack>): Boolean {
        val lore = inventoryItems[4]?.getLore() ?: return false
        if (lore.isEmpty()) return false
        if (lore[0] != "§8City Project") return false
        return true
    }

    private fun buildDisplay(materials: Map<NeuInternalName, Long>) = Renderable.vertical {
        addString("§7City Project Materials")

        if (materials.isEmpty()) {
            addString("§cNo Materials to contribute.")
        } else {
            for ([internalName, amount] in materials) {
                add(materialRow(internalName, amount))
            }
        }

    }

    private fun materialRow(internalName: NeuInternalName, amount: Long): Renderable {
        val stack = internalName.getItemStack()
        val price = internalName.getPrice() * amount

        return Renderable.horizontal {
            addString(" §7- ")
            addItemStack(stack)
            add(materialLink(internalName, amount))
            addString(" §7(§6${price.shortFormat()}§7)")
        }
    }

    private fun materialLink(item: NeuInternalName, amount: Long): Renderable = Renderable.optionalLink(
        "${item.repoItemName} §ex${amount.addSeparators()}",
        {
            if (MinecraftCompat.screen is SignEditScreen) {
                SignUtils.setTextIntoSign("$amount")
            } else {
                BazaarApi.searchForBazaarItemOrRecipe(item, amount)
            }
        },
    ) { inInventory }

    private fun fetchMaterials(item: SafeItemStack, materials: MutableMap<NeuInternalName, Long>) {
        val completed = item.getLore().lastOrNull()?.let { completedPattern.matches(it) } ?: false
        if (completed) return

        for ((internalName, amount) in item.readLoreCosts()) {
            if (internalName == SkyblockCurrency.BITS.internalName) continue
            materials.addOrPut(internalName, amount)
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChestGuiRender() {
        if (!config.showMaterials) return
        if (!inInventory) return

        display?.let {
            config.pos.renderRenderable(it, posLabel = "City Project Materials")
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onBackgroundDrawn(event: GuiContainerEvent.BackgroundDrawnEvent) {
        if (!config.showReady) return
        if (!inInventory) return

        if (event.gui !is ContainerScreen) return
        val chest = event.container as ChestMenu

        for ([slot, stack] in chest.getUpperItems()) {
            val lore = stack.getLore()
            if (lore.isEmpty()) continue
            val last = lore.last()
            if (last == "§eClick to contribute!") {
                slot.highlight(LorenzColor.YELLOW)
            }
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(2, "misc.cityProject", "event.cityProject")
    }
}
