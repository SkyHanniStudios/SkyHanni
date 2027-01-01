package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.SackApi
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.MessageSendToServerEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.events.minecraft.addAll
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.Calculator
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.isDouble
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.PrimitiveItemStack
import at.hannibal2.skyhanni.utils.PrimitiveItemStack.Companion.makePrimitiveStack
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.collection.TimeLimitedSet
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.inventory.Slot
import java.util.Deque
import java.util.LinkedList
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GetFromSackApi {
    private val config get() = SkyHanniMod.feature.inventory.gfs

    val commands = arrayOf("gfs", "getfromsacks")
    val commandsWithSlash = commands.map { "/$it" }

    private val patternGroup = RepoPattern.group("gfs.chat")

    /**
     * REGEX-TEST: §aMoved §r§e10 Wheat§r§a from your Sacks to your inventory.
     */
    private val fromSacksChatPattern by patternGroup.pattern(
        "from",
        "§aMoved §r§e(?<amount>\\d+) (?<item>.+)§r§a from your Sacks to your inventory.",
    )

    /**
     * REGEX-TEST: §cYou have no Compost in your Sacks!
     */
    private val missingChatPattern by patternGroup.pattern(
        "missing",
        "§cYou have no (?<item>.+) in your Sacks!",
    )

    fun getFromSack(item: NeuInternalName, amount: Int) = getFromSack(item.makePrimitiveStack(amount))

    fun getFromSack(item: PrimitiveItemStack) = getFromSack(listOf(item))

    fun getFromSack(items: List<PrimitiveItemStack>) = addToQueue(items)

    fun getFromChatMessageSackItems(
        item: PrimitiveItemStack,
        text: String = "§lCLICK HERE§r§e to grab §ax${item.amount} §9${item.itemName}§e from sacks!",
        hover: String = "§eClick to get from sacks!",
    ) = ChatUtils.clickableChat(
        text, onClick = { getFromSack(item) }, hover,
    )

    fun getFromSlotClickedSackItems(items: List<PrimitiveItemStack>, slotIndex: Int) = addToInventory(items, slotIndex)

    fun Slot.getFromSackWhenClicked(items: List<PrimitiveItemStack>) = getFromSlotClickedSackItems(items, containerSlot)

    private val minimumDelay = 1.65.seconds

    private val queue: Deque<PrimitiveItemStack> = LinkedList()
    private val inventoryMap = mutableMapOf<Int, List<PrimitiveItemStack>>()

    private var lastTimeOfCommand = SimpleTimeMark.farPast()

    private var lastItemStack: PrimitiveItemStack? = null

    private val sendTask = ScheduledTask("gfs command queue") { sendNextCommand() }

    private fun addToQueue(items: List<PrimitiveItemStack>) = queue.addAll(items).also { scheduleNextCommand() }

    private fun addToInventory(items: List<PrimitiveItemStack>, slotId: Int) = inventoryMap.put(slotId, items)

    private val sentCooldown = 5.seconds

    /** Items a command was sent for, kept until the server has had time to answer. */
    private val recentlySent = TimeLimitedSet<NeuInternalName>(sentCooldown)

    /** Whether a command for this item is still waiting to be sent. */
    fun isQueued(internalName: NeuInternalName): Boolean = queue.any { it.internalName == internalName }

    /** Whether a command for this item went out recently, so the inventory does not reflect it yet. */
    fun wasRecentlySent(internalName: NeuInternalName): Boolean = internalName in recentlySent

    private fun scheduleNextCommand() {
        if (queue.isNotEmpty()) sendTask.schedule(lastTimeOfCommand + minimumDelay)
    }

    @HandleEvent
    private fun onIslandJoin() = scheduleNextCommand()

    private fun sendNextCommand() {
        if (SkyBlockUtils.inSkyBlock) {
            val item = queue.poll() ?: return
            // TODO find a better workaround
            ChatUtils.sendMessageToServer("/gfs ${item.internalName.asString().replace('-', ':')} ${item.amount}")
            recentlySent.add(item.internalName)
            lastTimeOfCommand = ChatUtils.getTimeWhenNewlyQueuedMessageGetsExecuted()
            scheduleNextCommand()
        }
    }

    @HandleEvent
    private fun onInventoryClose() {
        inventoryMap.clear()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!event.mouseType.isRightClick()) return // filter none right clicks
        addToQueue(inventoryMap[event.slotId] ?: return)
        inventoryMap.remove(event.slotId)
        event.cancel()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onToolTip(event: ToolTipTextEvent) {
        event.slot ?: return
        val list = inventoryMap[event.slot.containerSlot] ?: return
        event.toolTip.let { tip ->
            tip.add("")
            tip.add("§ePress right click to get from sack:")
            tip.addAll(list.map { "§ex" + it.amount.toString() + " " + it.internalName.asString() })
        }
    }

    internal fun queuedHandler(event: MessageSendToServerEvent) {
        if (!config.queuedGFS || SkyBlockUtils.isOnAlphaServer) return
        if (event.senderIsSkyhanni()) return

        val [result, stack] = commandValidator(event.splitMessage.drop(1))

        when (result) {
            CommandResult.VALID -> getFromSack(stack ?: return)
            CommandResult.WRONG_ARGUMENT -> ChatUtils.userError("Missing arguments! Usage: /getfromsacks <name/id> [amount]")
            CommandResult.WRONG_IDENTIFIER -> {
                ChatUtils.debug("Couldn't find an item with this name or identifier! ${event.message}")
                return
            }
            CommandResult.WRONG_AMOUNT -> ChatUtils.userError("Invalid amount!")
            CommandResult.INTERNAL_ERROR -> {}
        }
        event.cancel()
    }

    internal fun bazaarHandler(event: MessageSendToServerEvent) {
        if (event.isCancelled) return
        if (!config.bazaarGFS || SkyBlockUtils.noTradeMode) return
        lastItemStack = commandValidator(event.splitMessage.drop(1)).second
    }

    private fun bazaarMessage(item: String, amount: Int, isRemaining: Boolean = false) = ChatUtils.clickableChat(
        "§lCLICK §r§eto get the ${if (isRemaining) "remaining " else ""}§ax$amount §9$item §efrom bazaar",
        onClick = {
            OSUtils.copyToClipboard(amount.toString())
            HypixelCommands.bazaar(item.removeColor())
        },
        "§eClick to find on the bazaar!",
    )

    private fun commandValidator(args: List<String>): Pair<CommandResult, PrimitiveItemStack?> {
        if (args.isEmpty()) return CommandResult.WRONG_ARGUMENT to null

        val preCalc = Calculator.calculateOrNull(args.last())
        val argsNull = preCalc == null
        val arguments = if (argsNull) {
            args + config.defaultAmountGFS.toString()
        } else args

        var amountString = arguments.last()
        amountString = Calculator.calculateOrNull(amountString)?.toString() ?: amountString

        if (!amountString.isDouble()) return CommandResult.WRONG_ARGUMENT to null

        val itemString = arguments.dropLast(1).joinToString(" ").uppercase().replace(':', '-')
        val replacedString = itemString.replace("_", " ")

        val item = when {
            SackApi.sackListInternalNames.contains(itemString) -> itemString.toInternalName()
            SackApi.sackListNames.contains(replacedString) -> NeuInternalName.fromItemNameOrNull(replacedString) ?: run {
                ErrorManager.logErrorStateWithData(
                    "Couldn't resolve item name",
                    "Query failed",
                    "itemName" to itemString,
                )
                return CommandResult.INTERNAL_ERROR to null
            }

            else -> return CommandResult.WRONG_IDENTIFIER to null
        }

        return CommandResult.VALID to PrimitiveItemStack(item, amountString.toDouble().toInt())
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!config.bazaarGFS || SkyBlockUtils.noTradeMode) return
        val stack = lastItemStack ?: return
        val message = event.message
        fromSacksChatPattern.matchMatcher(message) {
            val diff = stack.amount - group("amount").toInt()
            lastItemStack = null
            if (diff <= 0) return
            bazaarMessage(stack.itemName, diff, true)
            return
        }
        missingChatPattern.matchMatcher(message) {
            bazaarMessage(stack.itemName, stack.amount)
            lastItemStack = null
            return
        }
    }

    private enum class CommandResult {
        VALID,
        WRONG_ARGUMENT,
        WRONG_IDENTIFIER,
        WRONG_AMOUNT,
        INTERNAL_ERROR,
    }
}
