package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.achievements.Achievement
import at.hannibal2.skyhanni.data.hypixel.chat.event.SystemMessageEvent
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.InventoryOpenEvent
import at.hannibal2.skyhanni.events.ItemAddEvent
import at.hannibal2.skyhanni.events.SackChangeEvent
import at.hannibal2.skyhanni.events.achievements.AchievementRegistrationEvent
import at.hannibal2.skyhanni.events.inventory.ItemAddInInventoryEvent
import at.hannibal2.skyhanni.events.item.ShardGainEvent
import at.hannibal2.skyhanni.features.achievements.AchievementManager
import at.hannibal2.skyhanni.features.inventory.SuperCraftFeatures.craftedPattern
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.evictOldestEntry
import at.hannibal2.skyhanni.utils.collection.TimeLimitedSet
import at.hannibal2.skyhanni.utils.compat.append
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.withColor
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.ChatFormatting
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object ItemAddManager {
    enum class Source(val displayName: String) {
        ITEM_ADD("Picked up in inventory"),
        SACKS("Went into Sacks"),
        SHARD("Went into Hunting Box"),
        COMMAND("Invented via command"),
    }

    private val ARCHFIEND_DICE = "ARCHFIEND_DICE".toInternalName()
    private val HIGH_CLASS_ARCHFIEND_DICE = "HIGH_CLASS_ARCHFIEND_DICE".toInternalName()

    /**
     * REGEX-TEST: Your Archfiend Dice rolled a 5! Bonus: +80❤
     */
    @Suppress("MaxLineLength")
    private val diceRollChatPattern by RepoPattern.pattern(
        "data.itemmanager.diceroll.colorless",
        "Your (?:High Class )?Archfiend Dice rolled a (?<number>\\d)! Bonus: (?<hearts>[\\d,.]+)${SkyblockStat.HEALTH.hypixelIcon}",
    )

    private var inSackInventory = false
    private var lastSackInventoryLeave = SimpleTimeMark.farPast()

    @HandleEvent
    private fun onInventoryOpen(event: InventoryOpenEvent) {
        if (event.inventoryName.contains("Sack")) {
            inSackInventory = true
        }
    }

    @HandleEvent
    private fun onInventoryClose() {
        if (inSackInventory) {
            inSackInventory = false
            lastSackInventoryLeave = SimpleTimeMark.now()
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onSackChange(event: SackChangeEvent) {

        if (inSackInventory || lastSackInventoryLeave.passedSince() < 10.seconds) return

        for ((change, internalName) in event.sackChanges) {
            if (change > 0 && internalName !in superCraftedItems) {
                Source.SACKS.addItem(internalName, change)
            }
        }
        superCraftedItems.clear()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onItemAdd(event: ItemAddInInventoryEvent) {

        val internalName = event.internalName
        if (internalName == ARCHFIEND_DICE || internalName == HIGH_CLASS_ARCHFIEND_DICE) {
            if (lastDiceRoll.passedSince() < 500.milliseconds) {
                return
            }
        }

        Source.ITEM_ADD.addItem(internalName, event.amount)
    }

    @HandleEvent
    private fun onShardGain(event: ShardGainEvent) {
        if (event.amount < 0) return
        Source.SHARD.addItem(event.shardInternalName, event.amount)
    }

    private fun Source.addItem(internalName: NeuInternalName, amount: Int) {
        ItemAddEvent(internalName, amount, this).post()
    }

    private val recentItems = mutableMapOf<ItemAddEvent, SimpleTimeMark>()

    @HandleEvent
    private fun onItemAdd(event: ItemAddEvent) {
        recentItems[event] = SimpleTimeMark.now()
        recentItems.evictOldestEntry(15)
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Recent Item Adds")
        if (recentItems.isEmpty()) return event.addIrrelevant("no items added")

        val text = formattedList().map { it.removeColor() }
        if (recentItems.values.max().passedSince() < 20.seconds) {
            event.addData(text)
        } else {
            event.addIrrelevant(text)
        }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shdebugrecentitemadds") {
            description = "Shows recent item additions."
            category = CommandCategory.DEVELOPER_DEBUG
            simpleCallback {
                ChatUtils.clickToClipboard("Recent Item adds", formattedList())
            }
        }
    }

    private fun formattedList() = recentItems.map { [itemAddEvent, time] ->
        val itemName = itemAddEvent.internalName.repoItemName
        val amount = itemAddEvent.amount
        val source = itemAddEvent.source.displayName
        val passedSince = time.passedSince().format()
        "§r$itemName §7(§8x$amount§7) §e$source §b$passedSince ago §7(§b$time§7)"
    }

    private var lastDiceRoll = SimpleTimeMark.farPast()
    private val superCraftedItems = TimeLimitedSet<NeuInternalName>(30.seconds)

    private const val DICE_ACHIEVEMENT = "100 dice rolls"

    @HandleEvent
    private fun onAchievementRegistration(event: AchievementRegistrationEvent) {
        val achievement = Achievement(
            "Professional Gambler".asComponent(),
            componentBuilder {
                append("Spin 100 dice")
                append(" I doubt you make money from this...") {
                    withColor(ChatFormatting.DARK_GRAY)
                }
            },
            7f,
            false,
            listOf(100),
        )
        event.register(achievement, DICE_ACHIEVEMENT)
    }

    @HandleEvent
    private fun onSystemMessage(event: SystemMessageEvent.Allow) {
        if (diceRollChatPattern.matches(event.cleanMessage)) {
            lastDiceRoll = SimpleTimeMark.now()
            val achievement = AchievementManager.getAchievement(DICE_ACHIEVEMENT)
            AchievementManager.updateTieredAchievement(DICE_ACHIEVEMENT, achievement.data.progress + 1)
        }
        craftedPattern.matchMatcher(event.cleanMessage) {
            val internalName = NeuInternalName.fromItemName(group("item"))
            if (!SackApi.sackListInternalNames.contains(internalName.asString())) return@matchMatcher
            superCraftedItems.add(internalName)
        }
    }
}
