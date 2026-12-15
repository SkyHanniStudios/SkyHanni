package at.hannibal2.skyhanni.features.skillprogress

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.SkillApi
import at.hannibal2.skyhanni.api.SkillApi.activeSkill
import at.hannibal2.skyhanni.api.SkillApi.lastUpdate
import at.hannibal2.skyhanni.api.SkillApi.oldSkillInfoMap
import at.hannibal2.skyhanni.api.SkillApi.showDisplay
import at.hannibal2.skyhanni.api.SkillApi.skillXPInfoMap
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.config.commands.brigadier.arguments.EnumArgumentType
import at.hannibal2.skyhanni.config.features.skillprogress.SkillProgressConfig
import at.hannibal2.skyhanni.events.ActionBarUpdateEvent
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.events.SkillOverflowLevelUpEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils.chat
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatDouble
import at.hannibal2.skyhanni.utils.NumberUtil.interpolate
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.SoundUtils.playSound
import at.hannibal2.skyhanni.utils.TimeUnit
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addItemStack
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.InventoryGuiScaleCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import kotlin.math.ceil
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object SkillProgress {
    val config get() = SkyHanniMod.feature.skillProgress
    private val barConfig get() = config.skillProgressBarConfig
    private val allSkillConfig get() = config.allSkillDisplayConfig
    private val customGoalConfig get() = config.customGoalConfig
    val etaConfig get() = config.skillETADisplayConfig

    private var skillExpPercentage = 0.0
    private var display = emptyList<Renderable>()
    private var allDisplay = emptyList<Renderable>()
    private var etaDisplay = emptyList<Renderable>()
    private var lastGainUpdate = SimpleTimeMark.farPast()
    private var maxWidth = 182
    var hideInActionBar = emptyList<String>()

    @HandleEvent
    private fun onGuiRenderOverlay() {
        if (!isDisplayEnabled()) return
        if (display.isEmpty()) return

        if (showDisplay) {
            renderDisplay()

            if (barConfig.enabled.get()) {
                renderBar()
            }
        }

        if (etaConfig.enabled.get()) {
            config.etaPosition.renderRenderables(etaDisplay, posLabel = "Skill ETA")
        }
    }

    @HandleEvent
    private fun onChestGuiRender() {
        if (!isDisplayEnabled()) return
        if (display.isEmpty()) return

        if (etaConfig.enabled.get()) {
            config.etaPosition.renderRenderables(etaDisplay, posLabel = "Skill ETA")
        }
    }

    @HandleEvent
    private fun onGuiRenderTop() {
        if (!isDisplayEnabled()) return
        if (display.isEmpty()) return

        if (allSkillConfig.enabled.get()) {
            if (InventoryUtils.inAnyInventory()) {
                InventoryGuiScaleCompat.withOriginalHudScale {
                    renderAllSkillsDisplay()
                }
            } else {
                renderAllSkillsDisplay()
            }
        }
    }

    private fun renderAllSkillsDisplay() {
        config.allSkillPosition.renderRenderables(allDisplay, posLabel = "All Skills Display")
    }

    private fun renderDisplay() {
        when (val textAlignment = config.textAlignmentProperty.get()) {
            SkillProgressConfig.TextAlignment.NONE -> {
                val content = Renderable.horizontal(display)
                config.displayPosition.renderRenderable(content, posLabel = "Skill Progress")
            }

            SkillProgressConfig.TextAlignment.CENTERED,
            SkillProgressConfig.TextAlignment.LEFT,
            SkillProgressConfig.TextAlignment.RIGHT,
            -> {
                val horizontalAlignment = textAlignment.alignment ?: RenderUtils.HorizontalAlignment.LEFT
                val content = Renderable.horizontal(display, horizontalAlign = horizontalAlignment)
                val renderables = listOf(Renderable.fixedSizeLine(content, maxWidth))
                config.displayPosition.renderRenderables(renderables, posLabel = "Skill Progress")
            }

            else -> {}
        }
    }

    private fun useChroma() = barConfig.useChroma.get() && SkyHanniMod.feature.gui.chroma.enabled.get()

    private fun renderBar() {
        val progress = if (barConfig.useTexturedBar.get()) {
            val factor = (skillExpPercentage.toFloat().coerceAtMost(1f)) * 182
            maxWidth = 182
            Renderable.progressBar(
                percent = factor.toDouble(),
                startColor = barConfig.barStartColor.toColor(),
                texture = barConfig.texturedBar.usedTexture.get(),
                useChroma = useChroma(),
            )

        } else {
            maxWidth = barConfig.regularBar.width
            val factor = skillExpPercentage.coerceAtMost(1.0)
            Renderable.progressBar(
                percent = factor,
                startColor = barConfig.barStartColor.toColor(),
                endColor = barConfig.barStartColor.toColor(),
                width = maxWidth,
                height = barConfig.regularBar.height,
                useChroma = useChroma(),
            )
        }

        config.barPosition.renderRenderables(listOf(progress), posLabel = "Skill Progress Bar")
    }

    @HandleEvent
    private fun onProfileJoin() {
        display = emptyList()
        allDisplay = emptyList()
        etaDisplay = emptyList()
        skillExpPercentage = 0.0
    }

    @HandleEvent
    private fun onSecondPassed(event: SecondPassedEvent) {
        if (!isDisplayEnabled()) return
        if (lastUpdate.passedSince() > 3.seconds) showDisplay = config.alwaysShow.get()

        allDisplay = formatAllDisplay(drawAllDisplay())
        etaDisplay = drawETADisplay()

        if (event.repeatSeconds(1)) {
            update()
            updateSkillInfo()
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onLevelUp(event: SkillOverflowLevelUpEvent) {
        if (!config.overflowConfig.enableInChat) return
        val skill = event.skill
        val oldLevel = event.oldLevel
        val newLevel = event.newLevel
        sendOverflowLevelup(skill, oldLevel, newLevel)

    }

    private fun sendOverflowLevelup(skillType: SkillType, oldLevel: Int, newLevel: Int) {
        val skillName = skillType.displayName
        val skill = SkillApi.storage?.get(skillType) ?: return
        val goalReached = newLevel == skill.customGoalLevel && customGoalConfig.enableInChat

        val rewards = buildList {
            add("  §r§7§8+§b1 Flexing Point")
            if (newLevel % 5 == 0)
                add("  §r§7§8+§d50 SkyHanni User Luck")
        }

        val messages = buildList {
            add("§3§l---------------------------------------------")
            add("  §r§b§lSKILL LEVEL UP §3$skillName §8$oldLevel➜§3$newLevel")
            if (goalReached) {
                add("")
                add("  §r§d§lGOAL REACHED!")
                add("")
            }
            add("  §r§a§lREWARDS")
            addAll(rewards)
            add("§3§l---------------------------------------------")
        }

        chat(messages, prefix = false)

        if (goalReached)
            chat("§lYou have reached your goal level of §b§l${skill.customGoalLevel} §e§lin the §b§l$skillName §e§lskill!")

        SoundUtils.createSound("entity.player.levelup", 1f, 1f, isWarning = false).playSound()
    }

    @HandleEvent
    private fun onConfigLoad() {
        onToggle(
            config.enabled,
            config.alwaysShow,
            config.showActionLeft,
            config.useIcon,
            config.usePercentage,
            config.useSkillName,
            config.overflowConfig.enableInDisplay,
            config.overflowConfig.enableInProgressBar,
            config.overflowConfig.enableInEtaDisplay,
            barConfig.enabled,
            barConfig.useChroma,
            barConfig.useTexturedBar,
            allSkillConfig.enabled,
            etaConfig.enabled,
        ) {
            updateDisplay()
            update()
        }
    }

    @HandleEvent(priority = HandleEvent.LOW)
    private fun onActionBar(event: ActionBarUpdateEvent) {
        if (!config.hideInActionBar || !isDisplayEnabled()) return
        var msg = event.actionBar
        for (line in hideInActionBar) {
            msg = msg.replace(Regex("\\s*" + Regex.escape(line)), "")
        }
        msg = msg.trim()

        event.changeActionBar(msg)
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shfakeoverflowskillmessage") {
            description = "sends an overflow skill levelup message"
            category = CommandCategory.DEVELOPER_TEST
            arg("skill", EnumArgumentType.custom<SkillType>({ it.displayName })) { skill ->
                arg("previouslevel", BrigadierArguments.integer()) { previousLevel ->
                    arg("newlevel", BrigadierArguments.integer()) { newLevel ->
                        callback {
                            sendOverflowLevelup(
                                getArg(skill),
                                getArg(previousLevel),
                                getArg(newLevel),
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateDisplay() {
        display = drawDisplay()
    }

    private fun update() {
        lastGainUpdate = SimpleTimeMark.now()
        skillXPInfoMap.forEach {
            it.value.xpGainLast = it.value.xpGainHour
        }
    }

    private fun formatAllDisplay(map: Map<SkillType, Renderable>): List<Renderable> {
        val newList = mutableListOf<Renderable>()
        if (map.isEmpty()) return newList
        for (skillType in allSkillConfig.skillEntryList) {
            map[skillType]?.let {
                newList.add(it)
            }
        }
        return newList
    }

    /**
     * Progress towards [SkillApi.SkillInfo.customGoalLevel], expressed as cumulative XP out of the
     * cumulative XP that goal level requires.
     *
     * [SkillApi.SkillInfo.totalXp] is already cumulative, so it can be compared against
     * [SkillUtil.xpRequiredForLevel] directly. [SkillApi.SkillInfo.overflowTotalXp] can not: it only
     * counts the XP gained past the level cap.
     */
    private fun SkillApi.SkillInfo.customGoalProgress() =
        SkillLevel(overflowLevel, totalXp, SkillUtil.xpRequiredForLevel(customGoalLevel), totalXp)

    private fun drawAllDisplay() = buildMap {
        val skillMap = SkillApi.storage ?: return@buildMap
        val sortedMap = SkillType.entries.filter { it.displayName.isNotEmpty() }.sortedBy { it.displayName.take(2) }

        for (skill in sortedMap) {
            val skillInfo = skillMap[skill] ?: SkillApi.SkillInfo(level = -1, overflowLevel = -1)
            val lockedLevels = skillInfo.overflowCurrentXp > skillInfo.overflowCurrentXpMax
            val useCustomGoalLevel =
                skillInfo.customGoalLevel != 0 && skillInfo.customGoalLevel > skillInfo.overflowLevel && customGoalConfig.enableInAllDisplay
            val (level, currentXP, currentXPMax, totalXP) =
                if (useCustomGoalLevel)
                    skillInfo.customGoalProgress()
                else if (config.overflowConfig.enableInAllDisplay.get() && !lockedLevels)
                    SkillLevel(
                        skillInfo.overflowLevel,
                        skillInfo.overflowCurrentXp,
                        skillInfo.overflowCurrentXpMax,
                        skillInfo.overflowTotalXp,
                    )
                else
                    SkillLevel(skillInfo.level, skillInfo.currentXp, skillInfo.currentXpMax, skillInfo.totalXp)

            this[skill] = if (level == -1) {
                Renderable.clickable(
                    "§cOpen your skills menu!",
                    tips = listOf("§eClick here to execute §6/skills"),
                    onLeftClick = { HypixelCommands.skills() },
                )
            } else {
                val tips = buildList {
                    add("§6Level: §b$level")
                    add("§6Current XP: §b${currentXP.addSeparators()}")
                    add("§6Needed XP: §b${currentXPMax.addSeparators()}")
                    add("§6Total XP: §b${totalXP.addSeparators()}")
                }
                val nameColor = if (skill == activeSkill) "§2" else "§a"
                Renderable.hoverTips(
                    buildString {
                        append("$nameColor${skill.displayName} $level ")
                        append("§7(")
                        append("§b${currentXP.addSeparators()}")
                        if (currentXPMax != 0L) {
                            append("§6/")
                            append("§b${currentXPMax.addSeparators()}")
                        }
                        append("§7)")
                    },
                    tips,
                )
            }
        }
    }

    private fun drawETADisplay() = buildList {
        val activeSkill = activeSkill ?: return@buildList
        val skillInfo = SkillApi.storage?.get(activeSkill) ?: return@buildList
        val xpInfo = skillXPInfoMap[activeSkill] ?: return@buildList
        val skillInfoLast = oldSkillInfoMap[activeSkill] ?: return@buildList
        oldSkillInfoMap[activeSkill] = skillInfo
        val level = if (config.overflowConfig.enableInEtaDisplay.get() || config.customGoalConfig.enableInETADisplay) {
            skillInfo.overflowLevel
        } else {
            skillInfo.level
        }

        val useCustomGoalLevel =
            skillInfo.customGoalLevel != 0 && skillInfo.customGoalLevel > skillInfo.overflowLevel && customGoalConfig.enableInETADisplay
        var targetLevel = if (useCustomGoalLevel) skillInfo.customGoalLevel else level + 1
        if (targetLevel !in (level + 1)..400) targetLevel = (level + 1)

        val need = skillInfo.overflowCurrentXpMax
        val have = skillInfo.overflowCurrentXp

        val currentLevelNeededXP = SkillUtil.xpRequiredForLevel(level) + have
        val targetNeededXP = SkillUtil.xpRequiredForLevel(targetLevel)

        var remaining = if (useCustomGoalLevel) targetNeededXP - currentLevelNeededXP else need - have

        if (!useCustomGoalLevel && have < need) {
            if (skillInfo.overflowCurrentXpMax == skillInfoLast.overflowCurrentXpMax) {
                remaining =
                    interpolate(remaining.toFloat(), (need - have).toFloat(), lastGainUpdate.toMillis()).toLong()
            }
        }

        addString("§6Skill: §a${activeSkill.displayName} §8$level➜§3$targetLevel")

        if (useCustomGoalLevel)
            addString("§7Needed XP: §e${remaining.addSeparators()}")

        var xpInterp = xpInfo.xpGainHour

        if (have > need) {
            addString("§7In §cIncrease level cap!")
        } else if (xpInfo.xpGainHour < 1000) {
            addString("§7In §cN/A")
        } else {
            val duration = ((remaining) * 1000 * 60 * 60 / xpInterp.toLong()).milliseconds
            val format = duration.format(TimeUnit.DAY)
            addString(
                "§7In §b$format " +
                    if (xpInfo.isActive) "" else "§c(PAUSED)",
            )
        }

        if (xpInfo.xpGainLast == xpInfo.xpGainHour && xpInfo.xpGainHour <= 0) {
            addString("§7XP/h: §cN/A")
        } else {
            xpInterp = interpolate(xpInfo.xpGainHour, xpInfo.xpGainLast, lastGainUpdate.toMillis())
            addString(
                "§7XP/h: §e${xpInterp.toLong().addSeparators()} " +
                    if (xpInfo.isActive) "" else "§c(PAUSED)",
            )
        }

        val session = xpInfo.timeActive.seconds.format(TimeUnit.HOUR)
        add(
            Renderable.clickable(
                "§7Session: §e$session ${if (xpInfo.sessionTimerActive) "" else "§c(PAUSED)"}",
                tips = listOf("§eClick to reset!"),
                onLeftClick = {
                    xpInfo.sessionTimerActive = false
                    xpInfo.timeActive = 0L
                    chat("Timer for §b${activeSkill.displayName} §ehas been reset!")
                    updateDisplay()
                    update()
                },
            ),
        )
    }

    private fun drawDisplay() = buildList {
        val activeSkill = activeSkill ?: return@buildList
        val skillMap = SkillApi.storage ?: return@buildList
        val skill = skillMap[activeSkill] ?: return@buildList
        val useCustomGoalLevel = skill.customGoalLevel != 0 && skill.customGoalLevel > skill.overflowLevel

        val (level, currentXP, currentXPMax, _) =
            if (useCustomGoalLevel && customGoalConfig.enableInDisplay)
                skill.customGoalProgress()
            else if (config.overflowConfig.enableInDisplay.get())
                SkillLevel(skill.overflowLevel, skill.overflowCurrentXp, skill.overflowCurrentXpMax, skill.overflowTotalXp)
            else
                SkillLevel(skill.level, skill.currentXp, skill.currentXpMax, skill.totalXp)

        if (config.showLevel.get())
            addString("§9[§d$level§9] ")

        if (config.useIcon.get()) {
            addItemStack(activeSkill.item, scale = 1.0)
        }

        addString(
            buildString {
                append("§b+${skill.lastGain} ")

                if (config.useSkillName.get())
                    append("${activeSkill.displayName} ")

                val (barCurrent, barMax) =
                    if (useCustomGoalLevel && customGoalConfig.enableInProgressBar)
                        Pair(currentXP, currentXPMax)
                    else if (config.overflowConfig.enableInProgressBar.get())
                        Pair(skill.overflowCurrentXp, skill.overflowCurrentXpMax)
                    else
                        Pair(skill.currentXp, skill.currentXpMax)

                val barPercent = if (barMax == 0L) 100F else 100F * barCurrent / barMax
                skillExpPercentage = (barPercent.toDouble() / 100)

                val percent = if (currentXPMax == 0L) 100F else 100F * currentXP / currentXPMax

                if (config.usePercentage.get())
                    append("§7(§6${percent.roundTo(2)}%§7)")
                else {
                    if (currentXPMax == 0L)
                        append("§7(§6${currentXP.addSeparators()}§7)")
                    else
                        append("§7(§6${currentXP.addSeparators()}§7/§6${currentXPMax.addSeparators()}§7)")
                }

                if (config.showActionLeft.get() && percent != 100f) {
                    append(" - " + addActionsLeft(skill, currentXPMax, currentXP))
                }
            },
        )
    }

    private fun addActionsLeft(
        skill: SkillApi.SkillInfo,
        currentXPMax: Long,
        currentXP: Long,
    ): String {
        if (skill.lastGain != "") {
            val gain = skill.lastGain.formatDouble()
            val actionLeft = (ceil(currentXPMax.toDouble() - currentXP) / gain).toLong().plus(1).addSeparators()
            if (skill.lastGain != "" && !actionLeft.contains("-")) {
                return "§6$actionLeft Left"
            }
        }
        return "§6∞ Left"
    }

    private fun updateSkillInfo() {
        val activeSkill = activeSkill ?: return
        val xpInfo = skillXPInfoMap.getOrPut(activeSkill) { SkillApi.SkillXPInfo() }
        val skillInfo = SkillApi.storage?.get(activeSkill) ?: return
        oldSkillInfoMap[activeSkill] = skillInfo

        val totalXP = skillInfo.currentXp

        if (xpInfo.lastTotalXP > 0) {
            val delta = totalXP - xpInfo.lastTotalXP
            if (delta > 0) {
                xpInfo.timer = when (SkillApi.activeSkill) {
                    SkillType.FARMING -> etaConfig.farmingPauseTime
                    SkillType.MINING -> etaConfig.miningPauseTime
                    SkillType.COMBAT -> etaConfig.combatPauseTime
                    SkillType.FORAGING -> etaConfig.foragingPauseTime
                    SkillType.FISHING -> etaConfig.fishingPauseTime
                    else -> 3
                }

                xpInfo.xpGainQueue.add(0, delta)

                calculateXPHour(xpInfo)
            } else if (xpInfo.timer > 0) {
                xpInfo.timer--
                xpInfo.xpGainQueue.add(0, 0f)

                calculateXPHour(xpInfo)
            } else if (delta <= 0) {
                xpInfo.isActive = false
            }
        }
        xpInfo.lastTotalXP = totalXP.toFloat()
    }

    private fun calculateXPHour(xpInfo: SkillApi.SkillXPInfo) {
        while (xpInfo.xpGainQueue.size > 30) {
            xpInfo.xpGainQueue.removeLast()
        }

        val totalGain = xpInfo.xpGainQueue.sum()

        xpInfo.xpGainHour = totalGain * (60 * 60) / xpInfo.xpGainQueue.size
        xpInfo.isActive = true
    }

    private fun isDisplayEnabled() = SkyBlockUtils.inSkyBlock && config.enabled.get()
}
