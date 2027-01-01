package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.misc.frogmask.FrogMaskFeaturesConfig
import at.hannibal2.skyhanni.config.features.misc.frogmask.FrogMaskWarningConfig.WarningType
import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.BlockClickEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.BlockUtils.getBlockAt
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatchGroup
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.ThrottledRun
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.compat.BlockCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object FrogMaskFeatures {
    private val config get() = SkyHanniMod.feature.misc.frogMaskFeatures

    private var helmetRegion: String? = null
    private var wrongRegion: String? = null
    private var isWearingMask = false

    private var lastWarning = SimpleTimeMark.farPast()
    private var lastLogClick = SimpleTimeMark.farPast()

    private val patternGroup = RepoPattern.group("misc.frogmask")

    /**
     * REGEX-TEST: §7Today's region: §aDark Thicket
     */
    private val activeRegionPattern by patternGroup.pattern(
        "description.active",
        "§7Today's region: (?<region>.+)",
    )

    private val FROG_MASK = "FROG_MASK".toInternalName()
    private val frogMaskRenderable = Renderable.item(FROG_MASK)

    @HandleEvent(onlyOnSkyblock = true)
    private fun onGuiRenderOverlay() {
        if (!shouldShowDisplay()) return
        val region = helmetRegion ?: return

        config.position.renderRenderable(createDisplay(region), posLabel = "Frog Mask Display")
    }

    private val maskChecker = ThrottledRun(1.seconds) {
        isWearingMask = InventoryUtils.getHelmet()?.getInternalNameOrNull() == FROG_MASK
        helmetRegion = findFrogMask()?.let { activeRegionPattern.firstMatchGroup(it.getLore(), "region") }
        updateWrongRegion()
    }

    @HandleEvent
    private fun onOwnInventoryChange() = maskChecker.request()

    @HandleEvent
    private fun onConfigLoad() {
        with(config.warning) {
            ConditionalUtils.onToggle(enabled, warningType) { warnWrongRegion() }
            ConditionalUtils.onToggle(cooldown) {
                DelayedRun.runDelayed((lastWarning + cooldown.get().seconds).timeUntil(), ::warnWrongRegion)
            }
        }
    }

    @HandleEvent
    private fun onAreaChange() = updateWrongRegion()

    @HandleEvent
    private fun onIslandJoin() = updateWrongRegion()

    private fun findFrogMask(): SafeItemStack? =
        if (isWearingMask) InventoryUtils.getHelmet()
        else InventoryUtils.getItemsInOwnInventory().firstOrNull { it.getInternalNameOrNull() == FROG_MASK }

    private fun updateWrongRegion() {
        wrongRegion = helmetRegion?.takeIf { IslandType.THE_PARK.isInIsland() && SkyBlockUtils.graphArea != it.removeColor() }
        warnWrongRegion()
    }

    private fun warnWrongRegion() {
        val region = wrongRegion ?: return
        if (!config.warning.enabled.get() || lastWarning.passedSince() < config.warning.cooldown.get().seconds) return

        when (val _: WarningType = config.warning.warningType.get()) {
            WarningType.BEING -> remindWrongRegion(region)
            WarningType.FORAGING -> if (isForaging()) remindWrongRegion(region)
            WarningType.NEVER -> return
        }
    }

    private fun remindWrongRegion(helmetRegion: String) {
        TitleManager.sendTitle("§cWrong Region!")
        ChatUtils.chat("Your Frog Mask currently boosts $helmetRegion§e!")
        lastWarning = SimpleTimeMark.now()
        DelayedRun.runDelayed(config.warning.cooldown.get().seconds, ::warnWrongRegion)
    }

    private fun createDisplay(helmetRegion: String): Renderable {
        val now = SkyBlockTime.now()
        val nextDay = SkyBlockTime(year = now.year, month = now.month, day = now.day + 1).toTimeMark()
        val timeRemaining = nextDay.timeUntil()

        return Renderable.horizontal(
            frogMaskRenderable,
            Renderable.text("§5Frog Mask§6 - $helmetRegion §6for §b${timeRemaining.format()}"),
            spacing = 1,
            verticalAlign = RenderUtils.VerticalAlignment.CENTER,
        )
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(86, "misc.frogMaskDisplay", "misc.frogMaskFeatures.display")
        event.move(86, "misc.frogMaskDisplayPosition", "misc.frogMaskFeatures.position")
        event.transform(97, "misc.frogMaskFeatures.display") {
            ConfigUtils.migrateBooleanToEnum(
                it, FrogMaskFeaturesConfig.FrogMaskCondition.WORN_IN_PARK, FrogMaskFeaturesConfig.FrogMaskCondition.DISABLED,
            )
        }
    }

    private val logTypes = BlockCompat.getAllLogs()

    @HandleEvent(onlyOnIsland = IslandType.THE_PARK)
    fun onBlockClick(event: BlockClickEvent) {
        if (!isEnabled()) return
        if (event.clickType != InteractClickType.LEFT_CLICK) return
        if (event.position.getBlockAt() !in logTypes) return

        lastLogClick = SimpleTimeMark.now()
        warnWrongRegion()
    }

    private fun isForaging() = lastLogClick.passedSince() < 5.seconds

    private fun isEnabled() = config.warning.enabled.get() || shouldShowDisplay()
    private fun shouldShowDisplay(): Boolean = when (config.display) {
        FrogMaskFeaturesConfig.FrogMaskCondition.DISABLED -> false
        FrogMaskFeaturesConfig.FrogMaskCondition.ALWAYS -> true
        FrogMaskFeaturesConfig.FrogMaskCondition.PARK -> IslandType.THE_PARK.isInIsland()
        FrogMaskFeaturesConfig.FrogMaskCondition.WORN -> isWearingMask
        FrogMaskFeaturesConfig.FrogMaskCondition.WORN_IN_PARK -> isWearingMask
    }
}
