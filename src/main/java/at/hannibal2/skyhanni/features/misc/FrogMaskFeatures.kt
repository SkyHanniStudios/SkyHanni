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
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.level.block.Blocks
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object FrogMaskFeatures {
    private val config get() = SkyHanniMod.feature.misc.frogMaskFeatures

    private var display: Renderable? = null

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
        if (!isEnabled()) return

        display?.let {
            config.position.renderRenderable(it, posLabel = "Frog Mask Display")
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onSecondPassed() {
        if (!isEnabled()) return
        display = null

        val frogMask = findFrogMask() ?: return
        activeRegionPattern.firstMatcher(frogMask.getLore()) {
            val helmetRegion = group("region")

            if (config.warning.enabled) handleWarning(helmetRegion)
            if (shouldShowDisplay()) handleDisplay(helmetRegion)
        }
    }

    private fun findFrogMask(): SafeItemStack? {
        val helmet = InventoryUtils.getHelmet()
        if (helmet?.getInternalNameOrNull() == FROG_MASK) {
            return helmet
        }
        return InventoryUtils.getItemsInOwnInventory().firstOrNull { it.getInternalNameOrNull() == FROG_MASK }
    }

    private fun handleWarning(helmetRegion: String) {
        if (!IslandType.THE_PARK.isInIsland()) return
        val inWrongArea = SkyBlockUtils.graphArea != helmetRegion.removeColor()
        val timeToWarn = lastWarning.passedSince() > config.warning.cooldown.seconds

        if (!inWrongArea || !timeToWarn) return

        when (config.warning.warningType) {
            WarningType.BEING -> {
                remindWrongRegion(helmetRegion)
                lastWarning = SimpleTimeMark.now()
            }

            WarningType.FORAGING -> {
                if (isForaging()) {
                    remindWrongRegion(helmetRegion)
                    lastWarning = SimpleTimeMark.now()
                }
            }

            WarningType.NEVER -> return
        }
    }

    private fun remindWrongRegion(helmetRegion: String) {
        TitleManager.sendTitle("§cWrong Region!")
        ChatUtils.chat("Your Frog Mask currently boosts $helmetRegion§e!")
    }

    private fun handleDisplay(helmetRegion: String) {
        val now = SkyBlockTime.now()
        val nextDay = SkyBlockTime(year = now.year, month = now.month, day = now.day + 1).toTimeMark()
        updateDisplay(helmetRegion, nextDay)
    }

    private fun updateDisplay(helmetRegion: String, nextDay: SimpleTimeMark) {
        val timeRemaining = nextDay.timeUntil()

        display = Renderable.horizontal(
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

    private val logTypes = setOf(
        Blocks.OAK_LOG,
        Blocks.OAK_WOOD,
        Blocks.SPRUCE_LOG,
        Blocks.SPRUCE_WOOD,
        Blocks.BIRCH_LOG,
        Blocks.BIRCH_WOOD,
        Blocks.JUNGLE_LOG,
        Blocks.JUNGLE_WOOD,
        Blocks.ACACIA_LOG,
        Blocks.ACACIA_WOOD,
        Blocks.DARK_OAK_LOG,
        Blocks.DARK_OAK_WOOD,
        Blocks.WARPED_STEM,
        Blocks.WARPED_HYPHAE,
        Blocks.CRIMSON_STEM,
        Blocks.CRIMSON_HYPHAE,
        Blocks.MANGROVE_LOG,
        Blocks.MANGROVE_WOOD,
        Blocks.CHERRY_LOG,
        Blocks.CHERRY_WOOD,
        Blocks.PALE_OAK_LOG,
        Blocks.PALE_OAK_WOOD,
    )

    @HandleEvent(onlyOnIsland = IslandType.THE_PARK)
    fun onBlockClick(event: BlockClickEvent) {
        if (!isEnabled()) return
        if (event.clickType != InteractClickType.LEFT_CLICK) return
        if (event.position.getBlockAt() !in logTypes) return

        lastLogClick = SimpleTimeMark.now()
    }

    private fun isForaging() = lastLogClick.passedSince() < 5.seconds

    private fun isEnabled() = config.warning.enabled || shouldShowDisplay()
    private fun shouldShowDisplay(): Boolean = when (config.display) {
        FrogMaskFeaturesConfig.FrogMaskCondition.DISABLED -> false
        FrogMaskFeaturesConfig.FrogMaskCondition.ALWAYS -> true
        FrogMaskFeaturesConfig.FrogMaskCondition.PARK -> IslandType.THE_PARK.isInIsland()
        FrogMaskFeaturesConfig.FrogMaskCondition.WORN -> InventoryUtils.getHelmet()?.getInternalName() == FROG_MASK
        FrogMaskFeaturesConfig.FrogMaskCondition.WORN_IN_PARK -> InventoryUtils.getHelmet()?.getInternalName() == FROG_MASK
    }
}
