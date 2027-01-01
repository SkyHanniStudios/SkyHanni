package at.hannibal2.skyhanni.features.inventory.chocolatefactory

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.data.hypixel.chat.event.SystemMessageEvent
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.features.fame.ReminderUtils
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.data.CFDataLoader
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.data.ChocolateAmount
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.NumberUtil.formatLong
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.TimeUtils.minutes
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object CFCustomReminder {
    private val configReminder get() = CFApi.config.customReminder
    private val configUpgradeWarnings get() = CFApi.config.chocolateUpgradeWarnings

    private var targetGoal: Long?
        get() = CFApi.profileStorage?.targetGoal
        set(value) {
            CFApi.profileStorage?.targetGoal = value
        }
    private var targetName: String?
        get() = CFApi.profileStorage?.targetName
        set(value) {
            CFApi.profileStorage?.targetName = value
        }

    fun isActive() = targetGoal != null && configReminder.enabled.get()

    private var goalReachedAt: SimpleTimeMark? = null
    private var lastUpgradeWarning = SimpleTimeMark.farPast()

    private val reminderTask = ScheduledTask("chocolate custom reminder") { warn() }

    fun updateGoal() {
        goalReachedAt = targetGoal?.let { goal ->
            val duration = ChocolateAmount.CURRENT.timeUntilGoal(goal)
            if (duration.isInfinite()) SimpleTimeMark.farFuture() else duration.fromNow()
        }
        scheduleWarning()
    }

    private fun scheduleWarning() {
        val reachedAt = goalReachedAt?.takeUnless { it.isFarFuture() } ?: return reminderTask.cancel()
        val warnInterval = configUpgradeWarnings.timeBetweenWarnings.get().minutes.coerceAtLeast(1.seconds)
        reminderTask.schedule(maxOf(reachedAt, lastUpgradeWarning + warnInterval))
    }

    @HandleEvent
    private fun onConfigLoad() {
        configReminder.enabled.onToggle(::scheduleWarning)
        configUpgradeWarnings.timeBetweenWarnings.onToggle(::scheduleWarning)
        updateGoal()
    }

    @HandleEvent
    private fun onIslandJoin() = scheduleWarning()

    @HandleEvent
    private fun onBusyEnd() = scheduleWarning()

    @HandleEvent
    private fun onInventoryClose() = scheduleWarning()

    private val patternGroup = RepoPattern.group("inventory.chocolate.factory")

    /**
     * REGEX-TEST: §cRequires 400B all-time Chocolate!
     */
    private val milestoneCostLorePattern by patternGroup.pattern(
        "milestone.cost",
        "§cRequires (?<amount>.*) all-time Chocolate!",
    )

    /**
     * REGEX-TEST: §cYou don't have enough Chocolate!
     * REGEX-TEST: §cYou don't have the required items!
     * REGEX-TEST: §cYou must collect 300B all-time Chocolate!
     */
    private val chatMessagePattern by patternGroup.list(
        "chat.hide",
        "§cYou don't have enough Chocolate!",
        "§cYou don't have the required items!",
        "§cYou must collect (.*) all-time Chocolate!",
    )

    @HandleEvent
    fun onChat(event: SystemMessageEvent.Allow) {
        if (!isEnabled()) return
        if (!CFApi.inChocolateFactory) return
        if (configReminder.hideChat) {
            if (chatMessagePattern.matches(event.message)) {
                event.blockedReason = "custom_reminder"
            }
        }
    }

    @HandleEvent(receiveCancelled = true)
    fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!isEnabled() || !inChocolateMenu()) return
        val item = event.item ?: return
        CFDataLoader.upgradeTierPattern.matchMatcher(item.cleanName) {
            if (group("upgrade") == "Time Tower" && event.mouseType.isRightClick()) return
        }
        val [cost, name] = getCostAndName(item) ?: return
        val duration = ChocolateAmount.CURRENT.timeUntilGoal(cost)

        // the user has enough chocolate, and just bought something
        if (duration.isNegative()) {
            reset()
            return
        }
        setReminder(cost, name)
    }

    // TODO add support for prestige
    private fun getCostAndName(item: SafeItemStack): Pair<Long, String>? {
        val list = item.getLore()
        val cost = CFApi.getChocolateBuyCost(list)
            ?: return milestoneCostLorePattern.firstMatcher(list) {
                // math needed to get from "time until current chocolate" to "time until all time chocolate"
                val amount = group("amount").formatLong()
                val allTime = ChocolateAmount.ALL_TIME.chocolate()
                val missingAllTime = amount - allTime
                val current = ChocolateAmount.CURRENT.chocolate()
                val missing = missingAllTime + current

                missing to "§6${amount.shortFormat()} Chocolate Milestone"
            }

        val nextLevelName = CFApi.getNextLevelName(item) ?: item.hoverName.formattedTextCompatLeadingWhiteLessResets()
        return cost to nextLevelName
    }

    @HandleEvent
    fun onChestGuiRender(event: GuiRenderEvent.ChestGuiOverlayRenderEvent) {
        if (!isEnabled()) return
        if (!inChocolateMenu()) return
        if (ReminderUtils.isBusy()) return

        configReminder.position.renderRenderables(buildDisplay(), posLabel = "Chocolate Factory Custom Reminder")
    }

    @HandleEvent
    fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!isEnabled()) return
        if (!configReminder.always) return
        if (MinecraftCompat.screen is ContainerScreen) return
        if (ReminderUtils.isBusy()) return

        configReminder.position.renderRenderables(buildDisplay(), posLabel = "Chocolate Factory Custom Reminder")
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.transform(72, "inventory.chocolateFactory.customReminder.position", Position::migrate)
    }

    private fun inChocolateMenu() = CFShopPrice.inInventory || CFApi.inChocolateFactory ||
        CFApi.chocolateFactoryPaused

    private fun setReminder(target: Long, name: String) {
        if (targetName == name) {
            reset()
            return
        }
        targetGoal = target
        targetName = name
        updateGoal()
    }

    private fun buildDisplay() = listOfNotNull(
        getTargetDescription()?.let {
            Renderable.clickable(it, tips = listOf("§eClick to remove the goal!"), onLeftClick = ::reset)
        },
    )

    private fun getTargetDescription(): String? {
        val duration = goalReachedAt?.timeUntil() ?: return null
        if (duration.isNegative()) {
            return "§aGoal Reached! §eBuy §f$targetName"
        }
        val format = duration.format(maxUnits = 2)
        return CFApi.partyModeReplace("§f$targetName §ein §b$format")
    }

    private fun warn() {
        if (!isEnabled() || ReminderUtils.isBusy() || inChocolateMenu()) return
        lastUpgradeWarning = SimpleTimeMark.now()
        scheduleWarning()

        if (configUpgradeWarnings.upgradeWarningSound) {
            SoundUtils.playBeepSound()
        }
        ChatUtils.clickToActionOrDisable(
            "You can now purchase §f$targetName §ein Chocolate factory!",
            configReminder::enabled,
            actionName = "open Chocolate Factory",
            action = { HypixelCommands.chocolateFactory() },
        )
    }

    private fun reset() {
        targetGoal = null
        targetName = ""
        updateGoal()
        CFUpgradeWarning.scheduleWarning()
    }

    fun isEnabled() = SkyBlockUtils.inSkyBlock && configReminder.enabled.get()
}
