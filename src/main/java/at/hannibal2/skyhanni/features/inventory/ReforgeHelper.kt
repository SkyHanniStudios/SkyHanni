package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.ReforgeApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.data.model.SkyblockStatList
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemRarityOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NumberUtil.toStringWithPlus
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.drawSlotText
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getReforgeModifier
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.TimeUtils.ticks
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.table.TableRenderable.Companion.table
import at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background
import at.hannibal2.skyhanni.utils.renderables.primitives.WrappedStringRenderable.Companion.wrappedText
import at.hannibal2.skyhanni.utils.renderables.primitives.emptyText
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.item.Items
import java.awt.Color
import java.util.concurrent.atomic.AtomicBoolean

@SkyHanniModule
object ReforgeHelper {
    private val config get() = SkyHanniMod.feature.inventory.helper.reforge

    private val patternGroup = RepoPattern.group("reforge")

    // <editor-fold desc="Patterns">
    private val reforgeMenuPattern by patternGroup.pattern(
        "menu.blacksmith",
        "Reforge Item",
    )

    private val reforgeHexMenuPattern by patternGroup.pattern(
        "menu.hex",
        "The Hex ➜ Reforges",
    )

    private val clickToReforgePattern by patternGroup.pattern(
        "lore.click-to-reforge",
        "Click to reforge!",
    )

    /**
     * REGEX-TEST: You reforged your Gentle Dreadlord Sword into a Heroic Dreadlord Sword!
     * REGEX-TEST: You applied a Recombobulator 3000 to your Heroic Dreadlord Sword!
     */
    private val reforgeChatSuccessPattern by patternGroup.pattern(
        "chat.success.colorless",
        "You reforged your .+ into an? .+!|You applied an? .+ to your .+!",
    )

    /**
     * REGEX-TEST: Wait a moment before reforging again!
     * REGEX-TEST: Whoa! Slow down there!
     */
    private val reforgeChatFailPattern by patternGroup.pattern(
        "chat.fail.colorless",
        "Wait a moment before reforging again!|Whoa! Slow down there!",
    )
    // </editor-fold>

    private var isInReforgeMenu = false
    private var isInHexReforgeMenu = false
    private var rareReforgeBlocked = false

    private fun isReforgeMenu(chestName: String) = reforgeMenuPattern.matches(chestName)
    private fun isHexReforgeMenu(chestName: String) = reforgeHexMenuPattern.matches(chestName)

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && config.enabled && isInReforgeMenu

    private var itemToReforge: SafeItemStack? = null
    private var inventoryContainer: AbstractContainerMenu? = null

    private var currentReforge: ReforgeApi.Reforge? = null
    private var reforgeToSearch: ReforgeApi.Reforge? = null

    private var hoveredReforge: ReforgeApi.Reforge? = null

    private val reforgeItem get() = if (isInHexReforgeMenu) 19 else 13
    private val reforgeButton get() = if (isInHexReforgeMenu) 48 else 22

    private const val HEX_REFORGE_NEXT_DOWN_BUTTON = 35
    private const val HEX_REFORGE_NEXT_UP_BUTTON = 17

    private const val EXIT_BUTTON = 40

    private val waitForChat = AtomicBoolean(false)

    /** Gatekeeps instant double switches of the state */
    private var waitDelay = false

    private var sortAfter: SkyblockStat? = null

    private var display: List<Renderable> = generateDisplay()

    private val hoverColor = LorenzColor.GOLD.addOpacity(50)
    private val selectedColor = LorenzColor.BLUE.addOpacity(100)
    private val finishedColor = LorenzColor.GREEN.addOpacity(75)

    private fun itemUpdate() {
        val newItem = inventoryContainer?.getSlot(reforgeItem)?.item
        if (newItem?.getInternalName() != itemToReforge?.getInternalName()) {
            reforgeToSearch = null
        }
        itemToReforge = newItem
        val newReforgeName = itemToReforge?.getReforgeModifier().orEmpty()
        if (newReforgeName == currentReforge?.nbtModifier) return
        currentReforge = ReforgeApi.reforges.firstOrNull { it.nbtModifier == newReforgeName }
        updateDisplay()
    }

    @HandleEvent
    fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!isEnabled()) return
        rareReforgeBlocked = false

        if (event.slotId == reforgeButton) {
            val lastLine = event.item?.getLoreComponent()?.lastOrNull()?.string
            if (!clickToReforgePattern.matches(lastLine)) return
            if (handleNonBasicReforgeBlock(event)) return
            if (handleReforgeButtonClick(event)) return
        }

        DelayedRun.runNextTick {
            itemUpdate()
        }
    }

    private fun handleReforgeButtonClick(event: GuiContainerEvent.SlotClickEvent): Boolean {
        if (reforgeToSearch == null) return false
        if (currentReforge == reforgeToSearch) {
            event.cancel()
            waitForChat.set(false)
            SoundUtils.playBeepSound()
        } else if (waitForChat.get()) {
            waitDelay = true
            event.cancel()
        } else {
            if (event.mouseType.isMiddleClick()) return true
            if (waitDelay) {
                waitDelay = false
            } else {
                waitForChat.set(true)
            }
        }
        return false
    }

    private fun handleNonBasicReforgeBlock(event: GuiContainerEvent.SlotClickEvent): Boolean {
        if (!config.blockNonBasicReforge) return false
        val current = currentReforge ?: return false
        if (current in ReforgeApi.basicReforges) return false
        if (KeyboardManager.isModifierKeyDown()) return false

        rareReforgeBlocked = true
        SoundUtils.playBeepSound()
        event.cancel()
        return true
    }

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        val message = event.cleanMessage
        when {
            reforgeChatSuccessPattern.matches(message) -> {
                DelayedRun.runDelayed(2.ticks) {
                    itemUpdate()
                    waitForChat.set(false)
                }
                if (config.hideChat) {
                    event.blockedReason = "reforge_hide"
                }
            }

            reforgeChatFailPattern.matches(message) -> {
                DelayedRun.runDelayed(2.ticks) {
                    waitForChat.set(false)
                }
                if (config.hideChat) {
                    event.blockedReason = "reforge_hide"
                }
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        when {
            isHexReforgeMenu(event.inventoryName) -> {
                isInHexReforgeMenu = true
                DelayedRun.runDelayed(2.ticks) {
                    itemUpdate() // update since an item must already be in place
                }
            }

            isReforgeMenu(event.inventoryName) -> {
                itemToReforge = null
                currentReforge = null
            }

            else -> return
        }
        isInReforgeMenu = true
        waitForChat.set(false)
        DelayedRun.runNextTick {
            inventoryContainer = MinecraftCompat.localPlayerOrThrow.containerMenu
        }
    }

    @HandleEvent
    fun onInventoryClose() {
        if (!isInReforgeMenu) return
        isInReforgeMenu = false
        isInHexReforgeMenu = false
        reforgeToSearch = null
        currentReforge = null
        hoveredReforge = null
        sortAfter = null
        itemToReforge = null
        display = emptyList()
        rareReforgeBlocked = false
    }

    private fun updateDisplay() {
        display = generateDisplay()
    }

    private fun generateDisplay() = buildList {
        addString("§6Reforge Overlay")

        val item = itemToReforge ?: run {
            reforgeToSearch = null
            return@buildList
        }

        val internalName = item.getInternalName()
        val itemType = item.getItemCategoryOrNull()
        val itemRarity = item.getItemRarityOrNull() ?: return@buildList

        val rawReforgeList =
            if (!isInHexReforgeMenu && config.reforgeStonesOnlyHex) ReforgeApi.basicReforges else ReforgeApi.reforges
        val reforgeList = rawReforgeList.filter { it.isValid(itemType, internalName) }

        val statTypes = reforgeList.mapNotNull { it.stats[itemRarity]?.keys }.flatten().toSet()

        val statTypeButtons = (listOf(getStatButton(null)) + statTypes.map { getStatButton(it) }).chunked(9)
        this.add(Renderable.table(statTypeButtons, xSpacing = 3, ySpacing = 2))

        val list = reforgeList.sortedWith(getSortSelector(itemRarity, sortAfter)).map(getReforgeView(itemRarity))
        this.addAll(list)
    }

    private fun getReforgeColor(reforge: ReforgeApi.Reforge) = when {
        currentReforge == reforge -> "§6"
        reforgeToSearch == reforge -> "§3"
        reforge.isReforgeStone -> "§9"
        else -> "§7"
    }

    private fun getReforgeView(itemRarity: LorenzRarity): (ReforgeApi.Reforge) -> Renderable = { reforge ->
        val text = getReforgeColor(reforge) + reforge.name
        val tips = getReforgeTips(reforge, itemRarity)
        val onHover = if (!isInHexReforgeMenu) {
            {}
        } else {
            { hoveredReforge = reforge }
        }

        Renderable.clickable(
            text,
            tips = tips,
            onLeftClick = {
                SoundUtils.playClickSound()
                reforgeToSearch = reforge
                updateDisplay()
            },
            onHover = onHover,
        )
    }

    private fun getReforgeTips(
        reforge: ReforgeApi.Reforge,
        itemRarity: LorenzRarity,
    ): List<Renderable> {
        val stats: List<Renderable>
        val removedEffect: List<Renderable>
        val addEffectText: String
        val clickToApply: List<Renderable>
        if (currentReforge == reforge) {
            stats = currentReforge?.stats?.get(itemRarity)?.print().orEmpty()
            removedEffect = emptyList()
            addEffectText = "§aEffect:"
            clickToApply = listOf(
                Renderable.emptyText(),
                Renderable.text("§3Reforge is currently applied!"),
            )
        } else {
            stats = reforge.stats[itemRarity]?.print(currentReforge?.stats?.get(itemRarity)).orEmpty()
            removedEffect = getReforgeEffect(
                currentReforge,
                itemRarity,
            )?.let { listOf(Renderable.text("§cRemoves Effect:")) + it }?.takeIf { config.showDiff }.orEmpty()
            addEffectText = "§aAdds Effect:"
            clickToApply = if (reforgeToSearch != reforge) {
                listOf(
                    Renderable.emptyText(),
                    Renderable.text("§eClick to select!"),
                )
            } else emptyList()
        }

        val addedEffect = getReforgeEffect(reforge, itemRarity)?.let {
            listOf(Renderable.text(addEffectText)) + it
        }.orEmpty()

        return listOf(Renderable.text("§6Reforge Stats")) + stats + removedEffect + addedEffect + clickToApply
    }

    private fun getReforgeEffect(reforge: ReforgeApi.Reforge?, rarity: LorenzRarity) =
        reforge?.reforgeAbility?.get(rarity)?.let {
            Renderable.wrappedText(
                it,
                190,
                color = LorenzColor.GRAY.toColor(),
            )
        }

    private fun getSortSelector(
        itemRarity: LorenzRarity,
        sorting: SkyblockStat?,
    ): Comparator<ReforgeApi.Reforge> =
        if (sorting != null) {
            Comparator.comparing<ReforgeApi.Reforge, Double> { it.stats[itemRarity]?.get(sorting) ?: 0.0 }.reversed()
        } else {
            Comparator.comparing { it.isReforgeStone }
        }

    private fun getStatButton(stat: SkyblockStat?): Renderable {
        val icon: String
        val tip: String
        if (stat == null) {
            icon = "§7D"
            tip = "§7Default"
        } else {
            icon = stat.icon
            tip = stat.iconWithName
        }

        val alreadySelected = sortAfter == stat
        val fieldColor = if (alreadySelected) LorenzColor.GRAY else LorenzColor.DARK_GRAY

        val tips = if (alreadySelected) {
            listOf("§6Sort by", tip)
        } else {
            listOf("§6Sort by", tip, "", "§eClick to apply sorting!")
        }
        val sortField =
            Renderable.background(
                Renderable.hoverTips(
                    Renderable.fixedSizeLine(
                        Renderable.text(icon, horizontalAlign = RenderUtils.HorizontalAlignment.CENTER),
                        SkyblockStat.fontSizeOfLargestIcon,
                    ),
                    tips,
                ),
            ) {
                padding = 1
                radius = 15
                fill(fieldColor.toColor())
            }
        return if (alreadySelected) {
            sortField
        } else {
            Renderable.clickable(
                sortField,
                {
                    sortAfter = stat
                    updateDisplay()
                },
            )
        }
    }

    @HandleEvent
    fun onChestGuiRender() {
        if (!isEnabled()) return
        config.position.renderRenderables(display, posLabel = "Reforge Overlay")
    }

    @HandleEvent
    fun onForegroundDrawn(event: GuiContainerEvent.ForegroundDrawnEvent) {
        if (!isEnabled()) return
        if (currentReforge == null) return

        if (rareReforgeBlocked) {
            inventoryContainer?.getSlot(reforgeButton)?.let {
                val modifier = KeyboardManager.getModifierKeyName(true)
                event.drawSlotText(
                    it.x - 55, it.y + 20,
                    "§cThis item has a non-Blacksmith reforge! ($modifier to bypass)",
                    1f
                )
            }
        }

        inventoryContainer?.getSlot(reforgeItem)?.let {
            event.drawSlotText(it.x - 5, it.y, "§e${currentReforge?.name}", 1f)
        }
    }

    @HandleEvent
    fun onBackgroundDrawn() {
        if (hoveredReforge != null && isInHexReforgeMenu) {
            if (hoveredReforge != currentReforge) {
                colorReforgeStone(
                    hoverColor,
                    hoveredReforge?.rawReforgeStoneName ?: "Random Basic Reforge",
                )
            } else {
                inventoryContainer?.getSlot(reforgeItem)?.highlight(hoverColor)
            }
            hoveredReforge = null
        }

        if (reforgeToSearch == null) return
        if (reforgeToSearch != currentReforge) {
            colorSelected()
        } else {
            inventoryContainer?.getSlot(reforgeItem)?.highlight(finishedColor)
        }
    }

    private fun colorSelected() = if (reforgeToSearch?.isReforgeStone == true) {
        if (isInHexReforgeMenu) {
            colorReforgeStone(selectedColor, reforgeToSearch?.rawReforgeStoneName)
        } else {
            inventoryContainer?.getSlot(EXIT_BUTTON)?.highlight(selectedColor)
        }
    } else {
        inventoryContainer?.getSlot(reforgeButton)?.highlight(selectedColor)
    }

    private fun colorReforgeStone(color: Color, reforgeStone: String?) {
        val inventory = inventoryContainer?.slots ?: return
        val slot = inventory.firstOrNull { it?.item?.cleanName == reforgeStone }
        if (slot != null) {
            slot.highlight(color)
        } else {
            inventory[HEX_REFORGE_NEXT_DOWN_BUTTON].takeIf { it.item.`is`(Items.PLAYER_HEAD) }?.highlight(color)
            inventory[HEX_REFORGE_NEXT_UP_BUTTON].takeIf { it.item.`is`(Items.PLAYER_HEAD) }?.highlight(color)
        }
    }

    private fun SkyblockStatList.print(appliedReforge: SkyblockStatList? = null): List<Renderable> {
        val diff = appliedReforge?.takeIf { config.showDiff }?.let { this - it }
        val main = (
            (diff ?: this).mapNotNull {
                val key = it.key
                val value = this[key] ?: 0.0
                buildList {
                    val valueFormat = "§9${value.toStringWithPlus().removeSuffix(".0")}"
                    add(Renderable.text(valueFormat))
                    diff?.get(key)?.let { diffKey ->
                        val diffFormat = (if (diffKey < 0) "§c" else "§a") + diffKey.toStringWithPlus().removeSuffix(".0")
                        add(Renderable.text(diffFormat))
                    }
                    add(Renderable.text(key.iconWithName))
                }
            }
            )
        val table = Renderable.table(main, 5)
        return listOf(table)
    }
}
