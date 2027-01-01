package at.hannibal2.skyhanni.features.rift.everywhere

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandGraphs
import at.hannibal2.skyhanni.data.jsonobjects.repo.EnigmaSoulsJson
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.events.render.gui.ReplaceItemEvent
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.features.rift.area.dreadfarm.WoodenButtonsHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.InventoryUtils.getAllItems
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.itemType
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.world.SimpleContainer
import net.minecraft.world.inventory.ChestMenu

@SkyHanniModule
object EnigmaSoulWaypoints {
    private val config get() = RiftApi.config.enigmaSoulWaypoints
    private var inInventory = false
    var soulLocations = emptyMap<String, Map<String, LorenzVec>>()
    private val trackedSouls = mutableMapOf<String, MutableList<String>>()
    private val inventoryUnfound = mutableListOf<String>()
    private var adding = true

    private val item by lazy {
        val neuItem = "SKYBLOCK_ENIGMA_SOUL".toInternalName().getItemStack()
        ItemUtils.createItemStack(
            neuItem.itemType,
            "§5Toggle Missing",
            "§7Click here to toggle",
            "§7the waypoints for each",
            "§7missing souls on this page",
        )
    }

    private val patternGroup = RepoPattern.group("rift.everywhere.enigma-souls")

    /**
     * REGEX-TEST: Enigma: Tough Bark
     * REGEX-TEST: ✔ Enigma: Woods Flower Pot
     */
    private val enigmaTitlePattern by patternGroup.pattern(
        "title",
        "(?:✔ )?Enigma: (?<name>.+)",
    )

    /**
     * REGEX-TEST: ✖ Not completed yet!
     */
    private val notCompletedPattern by patternGroup.pattern(
        "not-completed",
        "✖ Not completed yet!",
    )

    /**
     * REGEX-TEST: To Rift Guide ➜ Wyld Woods
     */
    private val guideAreaPattern by patternGroup.pattern(
        "guide-area",
        "To Rift Guide ➜ (?<area>.+)",
    )

    /**
     * REGEX-TEST: SOUL! You unlocked an Enigma Soul!
     * REGEX-TEST: You have already found that Enigma Soul!
     */
    private val foundPattern by patternGroup.pattern(
        "found",
        "SOUL! You unlocked an Enigma Soul!|You have already found that Enigma Soul!",
    )

    /**
     * REGEX-TEST: Rift Guide ➜ Enigma Souls
     */
    private val inventoryNamePattern by patternGroup.pattern(
        "inventory",
        ".*Enigma Souls$",
    )

    @HandleEvent
    private fun replaceItem(event: ReplaceItemEvent) {
        if (!isEnabled()) return

        if (inventoryUnfound.isEmpty()) return
        if (event.inventory is SimpleContainer && inInventory && event.slot == 31) {
            event.replace(item)
        }
    }

    @HandleEvent
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        inInventory = false
        if (!inventoryNamePattern.matches(event.inventoryName)) return
        inInventory = true

        for (stack in event.inventoryItems.values) {
            stack.getCleanLore().lastOrNull()?.let {
                if (notCompletedPattern.matches(it)) {
                    enigmaTitlePattern.matchMatcher(stack.cleanName) {
                        inventoryUnfound.add(group("name"))
                    }
                }
            }
        }
    }

    @HandleEvent
    private fun onInventoryClose() {
        inInventory = false
        inventoryUnfound.clear()
        adding = true
    }

    private fun toggleButtonTracking() {
        RiftApi.trackingButtons = !RiftApi.trackingButtons
        WoodenButtonsHelper.findClosestSpot()
    }

    @HandleEvent(priority = HandleEvent.HIGH)
    private fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!inInventory || !isEnabled()) return

        val area = getSelectedArea() ?: return

        if (event.slotId == 31 && inventoryUnfound.isNotEmpty()) {
            event.makePickblock()
            if (inventoryUnfound.contains("Buttons")) toggleButtonTracking()
            if (adding) {
                trackedSouls.getOrPut(area) { mutableListOf() }.addAll(inventoryUnfound)
                adding = false
            } else {
                trackedSouls[area]?.removeAll(inventoryUnfound)
                adding = true
            }
        }

        val item = event.item ?: return

        val name = enigmaTitlePattern.matchMatcher(item.cleanName) {
            group("name")
        } ?: return
        event.makePickblock()
        if (soulLocations[area]?.contains(name) != true) return

        if (name == "Buttons") toggleButtonTracking()

        if (trackedSouls[area]?.contains(name) != true) {
            ChatUtils.chat("§5Tracking the $name Enigma Soul!", prefixColor = "§5")
            if (config.showPathFinder) {
                soulLocations[area]?.get(name)?.let {
                    if (!(name == "Buttons" && WoodenButtonsHelper.showButtons())) {
                        IslandGraphs.pathFind(
                            it,
                            "$name Enigma Soul",
                            config.color.toColor(),
                            condition = { config.showPathFinder },
                        )
                    }
                }
            }
            trackedSouls.getOrPut(area) { mutableListOf() }.add(name)
        } else {
            trackedSouls[area]?.remove(name)
            ChatUtils.chat("§5No longer tracking the $name Enigma Soul!", prefixColor = "§5")
            IslandGraphs.stopNavigation()
        }
    }

    @HandleEvent(priority = HandleEvent.LOWEST)
    private fun onBackgroundDrawn(event: GuiContainerEvent.BackgroundDrawnEvent) {
        if (!isEnabled() || !inInventory) return

        if (event.gui !is ContainerScreen) return
        val chest = event.container as ChestMenu

        val area = getSelectedArea() ?: return
        val tracked = trackedSouls[area] ?: return

        for ([slot, stack] in chest.getAllItems()) {
            enigmaTitlePattern.matchMatcher(stack.cleanName) {
                if (group("name") in tracked) {
                    slot.highlight(LorenzColor.DARK_PURPLE)
                }
            }
        }
        if (!adding) {
            chest.slots[31].highlight(LorenzColor.DARK_PURPLE)
        }
    }

    @HandleEvent
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return
        for ([area, souls] in trackedSouls) {
            for (name in souls) {
                soulLocations[area]?.get(name)?.let { position ->
                    event.drawWaypointFilled(position, config.color.toColor(), seeThroughBlocks = true, beacon = true)
                    event.drawDynamicText(position.up(), "§5${name.removeSuffix(" Soul")} Soul", 1.5)
                }
            }
        }
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<EnigmaSoulsJson>("EnigmaSouls")
        val areas = data.areas
        soulLocations = buildMap {
            for ([area, souls] in areas) {
                this[area] = buildMap {
                    for (soul in souls) {
                        this[soul.name] = soul.position
                    }
                }
            }
        }
    }

    @HandleEvent
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        if (foundPattern.matches(event.cleanMessage.trim())) {
            hideClosestSoul()
        }
    }

    private fun getSelectedArea(): String? = InventoryUtils.getSlotAtIndex(39)?.item?.getCleanLore()?.firstOrNull()?.let {
        guideAreaPattern.matchMatcher(it) {
            group("area")
        }
    }

    private fun hideClosestSoul() {
        var closestSoul = ""
        var closestArea = ""
        var closestDistance = 8.0

        for ([area, souls] in soulLocations) {
            for ([name, position] in souls) {
                if (position.distanceToPlayer() < closestDistance) {
                    closestSoul = name
                    closestArea = area
                    closestDistance = position.distanceToPlayer()
                }
            }
        }
        if (trackedSouls[closestArea]?.contains(closestSoul) == true) {
            trackedSouls[closestArea]?.remove(closestSoul)
            ChatUtils.chat("§5Found the $closestSoul Enigma Soul!", prefixColor = "§5")
            if (closestSoul == "Buttons") {
                RiftApi.trackingButtons = false
            }
        }
    }

    fun isEnabled() = RiftApi.inRift() && config.enabled
}
