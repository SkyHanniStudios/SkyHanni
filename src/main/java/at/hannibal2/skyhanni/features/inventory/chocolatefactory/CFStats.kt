package at.hannibal2.skyhanni.features.inventory.chocolatefactory

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.storage.ProfileSpecificStorage.CFStorage.HitmanStatsStorage
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.features.event.hoppity.HoppityApi
import at.hannibal2.skyhanni.features.event.hoppity.summary.HoppityEventSummary
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.data.ChocolateAmount
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.hitman.HitmanApi.getHitmanTimeToAll
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.hitman.HitmanApi.getOpenSlots
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.hitman.HitmanApi.getTimeToFull
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.toRoman
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.primitives.StringRenderable
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive

@SkyHanniModule
object CFStats {

    private val config get() = CFApi.config
    private val profileStorage get() = CFApi.profileStorage

    private var fixedStats = emptyMap<CFStat, String>()
    private var timedStats = emptyMap<CFStat, () -> String?>()

    @HandleEvent
    fun onChestGuiRender(event: GuiRenderEvent.ChestGuiOverlayRenderEvent) {
        if (!CFApi.inChocolateFactory && !CFApi.chocolateFactoryPaused) return
        if (!config.statsDisplay || fixedStats.isEmpty()) return

        config.position.renderRenderable(buildDisplay(), posLabel = "Chocolate Factory Stats")
    }

    fun updateDisplay() {
        val profileStorage = profileStorage ?: return
        val position = CFApi.leaderboardPosition
        val percentile = CFApi.leaderboardPercentile
        val percentileText = percentile?.let { "§7Top §a$it%" }.orEmpty()
        val leaderboard = "#${position?.addSeparators() ?: "???"} $percentileText"
        CFApi.updatePosition(position, leaderboard)
        HoppityEventSummary.updateCfPosition(position, percentile)

        fixedStats = buildMap {
            put(CFStat.HEADER, "§6§lChocolate Factory ${CFApi.currentPrestige.toRoman()}")

            addProduction()

            put(CFStat.MULTIPLIER, "§eChocolate Multiplier: §6${profileStorage.chocolateMultiplier}")
            put(CFStat.LEADERBOARD_POS, "§ePosition: §b$leaderboard")

            put(CFStat.EMPTY, "")
            put(CFStat.EMPTY_2, "")
            put(CFStat.EMPTY_3, "")
            put(CFStat.EMPTY_4, "")
            put(CFStat.EMPTY_5, "")

            put(
                CFStat.RAW_PER_SECOND,
                "§eRaw Per Second: §6${profileStorage.rawChocPerSecond.addSeparators()}",
            )

            put(CFStat.HITMAN_HEADER, "§c§lRabbit Hitman")
        }
        timedStats = buildMap {
            put(CFStat.CURRENT) {
                val maxSuffix = if (CFApi.isMax()) " §cMax!" else ""
                "§eCurrent Chocolate: §6${ChocolateAmount.CURRENT.formatted}$maxSuffix"
            }
            put(CFStat.THIS_PRESTIGE) { "§eThis Prestige: §6${ChocolateAmount.PRESTIGE.formatted}" }
            put(CFStat.ALL_TIME) { "§eAll-time: §6${ChocolateAmount.ALL_TIME.formatted}" }
            put(CFStat.BARN) { "§eBarn: §6${CFBarnManager.barnStatus()}" }

            addTimeTower()
            addPrestige()

            put(CFStat.TIME_TO_BEST_UPGRADE) {
                "§eBest Upgrade: ${ChocolateAmount.CURRENT.formattedTimeUntilGoal(profileStorage.bestUpgradeCost)}"
            }

            addHitmanTimes(profileStorage.hitmanStats)
        }
    }

    private fun buildDisplay() = createDisplay(
        config.statsDisplayList.filter {
            it.shouldDisplay()
        }.flatMap {
            val text = fixedStats[it] ?: timedStats[it]?.invoke() ?: return@flatMap emptyList()
            CFApi.partyModeReplace(text).split("\n")
        },
    )

    private fun SimpleTimeMark?.formatIfFuture(): String? = this?.takeIf { it.isInFuture() }?.timeUntil()?.format()

    private fun MutableMap<CFStat, () -> String?>.addHitmanTimes(hitmanStats: HitmanStatsStorage) {
        put(CFStat.AVAILABLE_HITMAN_EGGS) {
            val availableHitmanEggs = hitmanStats.availableHitmanEggs.takeIf { it > 0 }?.toString() ?: "§7None"
            "§eAvailable Hitman Eggs: §6$availableHitmanEggs"
        }
        put(CFStat.OPEN_HITMAN_SLOTS) { "§eOpen Hitman Slots: §6${hitmanStats.getOpenSlots()}" }
        put(CFStat.HITMAN_SLOT_COOLDOWN) {
            "§eHitman Slot Cooldown: §b${hitmanStats.singleSlotCooldownMark.formatIfFuture() ?: "§aAll Ready"}"
        }
        put(CFStat.HITMAN_ALL_SLOTS) {
            "§eAll Hitman Slots Cooldown: §b${hitmanStats.allSlotsCooldownMark.formatIfFuture() ?: "§aAll Ready"}"
        }
        put(CFStat.HITMAN_28_SLOTS) {
            if (!HoppityApi.isHoppityEvent()) return@put null
            val [timeToAll, eventInhibited] = hitmanStats.getHitmanTimeToAll()
            val color = if (eventInhibited) "§c" else "§b"
            val claimTime = if (timeToAll.isPositive()) timeToAll.format() else "§aAll Ready"
            "§e${hitmanStats.purchasedHitmanSlots} Hitman Claims: $color$claimTime"
        }
        put(CFStat.HITMAN_FULL_SLOTS) {
            if (!HoppityApi.isHoppityEvent()) return@put null
            val [timeToFull, eventInhibited] = hitmanStats.getTimeToFull()
            val color = if (eventInhibited) "§c" else "§b"
            val fullTime = when {
                hitmanStats.getOpenSlots() == 0 -> "§7Cooldown..."
                timeToFull.isPositive() -> timeToFull.format()
                else -> "§cFull Now"
            }
            "§eFull Hitman Slots: §b$color$fullTime"
        }
    }

    private fun MutableMap<CFStat, () -> String?>.addPrestige() {
        put(CFStat.TIME_TO_PRESTIGE) {
            val allTime = ChocolateAmount.ALL_TIME.chocolate()
            val nextMilestone = CFApi.getNextMilestoneChocolate(allTime)
            when {
                !CFApi.isMaxPrestige() ->
                    "§eTime To Prestige: ${ChocolateAmount.PRESTIGE.formattedTimeUntilGoal(CFApi.chocolateForPrestige)}"

                nextMilestone >= allTime ->
                    "§eTime To Next Milestone: ${ChocolateAmount.ALL_TIME.formattedTimeUntilGoal(nextMilestone)}"

                else -> null
            }
        }
        put(CFStat.CHOCOLATE_UNTIL_PRESTIGE) {
            val allTime = ChocolateAmount.ALL_TIME.chocolate()
            val untilNextMilestone = CFApi.getNextMilestoneChocolate(allTime) - allTime
            val untilPrestige = CFApi.chocolateForPrestige - ChocolateAmount.PRESTIGE.chocolate()
            when {
                !CFApi.isMaxPrestige() -> {
                    val prestigeText = if (untilPrestige <= 0) "§aPrestige Available" else "§6${untilPrestige.addSeparators()}"
                    "§eChocolate To Prestige: §6$prestigeText"
                }

                untilNextMilestone >= 0 -> "§eChocolate To Next Milestone: §6${untilNextMilestone.addSeparators()}"
                else -> null
            }
        }
    }

    private fun MutableMap<CFStat, () -> String?>.addTimeTower() {
        put(CFStat.TIME_TOWER) {
            val timeTowerInfo = if (CFTimeTowerManager.timeTowerActive()) {
                "§d§lActive"
            } else {
                "§6${CFTimeTowerManager.timeTowerCharges()}"
            }
            "§eTime Tower: §6$timeTowerInfo"
        }

        put(CFStat.TIME_TOWER_FULL) {
            val timeTowerFull = CFTimeTowerManager.timeTowerFullTimeMark()
            if (CFTimeTowerManager.timeTowerFull()) {
                "§eFull Tower Charges: §a§lNow\n" + "§eHappens at: §a§lNow"
            } else {
                "§eFull Tower Charges: §b${
                    timeTowerFull.timeUntil().format()
                }\n" + "§eHappens at: §b${timeTowerFull.formattedDate("EEEE, MMM d h:mm a")}"
            }
        }
    }

    private fun createDisplay(text: List<String>) = Renderable.clickable(
        Renderable.vertical(text.map(StringRenderable::from)),
        tips = listOf("§bCopy to Clipboard!"),
        onLeftClick = {
            val list = text.toMutableList()
            list.add(0, "${PlayerUtils.getName()}'s Chocolate Factory Stats")

            ClipboardUtils.copyToClipboard(list.joinToString("\n") { it.removeColor() })
        },
    )

    private fun MutableMap<CFStat, String>.addProduction() {
        val perSecond = CFApi.chocolatePerSecond
        val perMinute = perSecond * 60
        val perHour = perMinute * 60
        val perDay = perHour * 24
        put(CFStat.PER_SECOND, "§ePer Second: §6${perSecond.addSeparators()}")
        put(CFStat.PER_MINUTE, "§ePer Minute: §6${perMinute.addSeparators()}")
        put(CFStat.PER_HOUR, "§ePer Hour: §6${perHour.addSeparators()}")
        put(CFStat.PER_DAY, "§ePer Day: §6${perDay.addSeparators()}")
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.transform(42, "event.chocolateFactory.statsDisplayList") { element ->
            addToDisplayList(element, "TIME_TOWER", "TIME_TO_PRESTIGE")
        }
        event.transform(45, "inventory.chocolateFactory.statsDisplayList") { element ->
            addToDisplayList(element, "TIME_TO_BEST_UPGRADE")
        }
    }

    private fun addToDisplayList(element: JsonElement, vararg toAdd: String): JsonElement {
        val jsonArray = element.asJsonArray
        toAdd.forEach { jsonArray.add(JsonPrimitive(it)) }
        return jsonArray
    }

    enum class CFStat(private val display: String, val shouldDisplay: () -> Boolean = { true }) {
        HEADER("§6§lChocolate Factory Stats"),
        CURRENT("§eCurrent Chocolate: §65,272,230"),
        THIS_PRESTIGE("§eThis Prestige: §6483,023,853", { CFApi.currentPrestige != 1 }),
        ALL_TIME("§eAll-time: §6641,119,115"),
        PER_SECOND("§ePer Second: §63,780.72"),
        PER_MINUTE("§ePer Minute: §6226,843.2"),
        PER_HOUR("§ePer Hour: §613,610,592"),
        PER_DAY("§ePer Day: §6326,654,208"),
        MULTIPLIER("§eChocolate Multiplier: §61.77"),
        BARN("§eBarn: §6171/190 Rabbits"),
        LEADERBOARD_POS("§ePosition: §b#103 §7Top §a0.87%"),
        EMPTY(""),
        EMPTY_2(""),
        EMPTY_3(""),
        EMPTY_4(""),
        EMPTY_5(""),
        TIME_TOWER("§eTime Tower: §62/3 Charges", { CFTimeTowerManager.currentCharges() != -1 }),
        TIME_TOWER_FULL(
            "§eTime Tower Full Charges: §b5h 13m 59s\n§bHappens at: Monday, May 13 5:32 AM",
            { CFTimeTowerManager.currentCharges() != -1 || CFTimeTowerManager.timeTowerFull() },
        ),
        TIME_TO_PRESTIGE("§eTime To Prestige: §b1d 13h 59m 4s"),
        RAW_PER_SECOND("§eRaw Per Second: §62,136"),
        CHOCOLATE_UNTIL_PRESTIGE("§eChocolate To Prestige: §65,851"),
        TIME_TO_BEST_UPGRADE(
            "§eBest Upgrade: §b 59m 4s",
            { CFApi.profileStorage?.bestUpgradeCost != 0L },
        ),
        HITMAN_HEADER("§c§lRabbit Hitman"),
        AVAILABLE_HITMAN_EGGS("§eAvailable Hitman Eggs: §63"),
        OPEN_HITMAN_SLOTS("§eOpen Hitman Slots: §63"),
        HITMAN_SLOT_COOLDOWN("§eHitman Slot Cooldown: §b8m 6s"),
        HITMAN_ALL_SLOTS("§eAll Hitman Slots Cooldown: §b8h 8m 6s"),
        HITMAN_FULL_SLOTS("§eFull Hitman Slots: §b2h 10m"),
        HITMAN_28_SLOTS("§e28 Hitman Claims: §b3h 20m"),
        ;

        override fun toString(): String {
            return display
        }
    }
}
