package at.hannibal2.skyhanni.features.garden.pests

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.garden.pests.PestTrapConfig
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.GuiKeyPressEvent
import at.hannibal2.skyhanni.events.garden.pests.PestTrapDataEvent
import at.hannibal2.skyhanni.features.garden.pests.PestTrapApi.fullTraps
import at.hannibal2.skyhanni.features.garden.pests.PestTrapApi.maxTraps
import at.hannibal2.skyhanni.features.garden.pests.PestTrapApi.noBaitTraps
import at.hannibal2.skyhanni.features.garden.pests.PestTrapApi.trapsPlaced
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.SoundUtils.playSound
import at.hannibal2.skyhanni.utils.StringUtils
import io.github.notenoughupdates.moulconfig.observer.Property
import net.minecraft.client.resources.sounds.SoundInstance
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds

private typealias WarningReason = PestTrapConfig.WarningConfig.WarningReason
private typealias WarningDisplayType = PestTrapConfig.WarningConfig.WarningDisplayType

@SkyHanniModule
object PestTrapFeatures {
    private val config get() = SkyHanniMod.feature.garden.pests.pestTrap
    private val enabledTypes: WarningDisplayType get() = config.warningConfig.warningDisplayType.get()
    private val userEnabledWarnings: List<WarningReason> get() = config.warningConfig.enabledWarnings.get()
    private val chatWarnEnabled: Boolean
        get() = enabledTypes in listOf(
            WarningDisplayType.CHAT,
            WarningDisplayType.BOTH,
        )
    private val titleWarnEnabled: Boolean
        get() = enabledTypes in listOf(
            WarningDisplayType.TITLE,
            WarningDisplayType.BOTH,
        )

    private val allActiveWarnings: MutableList<WarningReason> = mutableListOf()
    private val reminderInterval: Property<Int> get() = config.warningConfig.warningIntervalSeconds
    private val virtualReminderInterval get() = max(10, reminderInterval.get()).seconds
    private var nextWarningMark: SimpleTimeMark = SimpleTimeMark.farPast()
    private val soundString get(): String = config.warningConfig.warningSound.get()
    private var warningSound: SoundInstance? = refreshSound()

    private fun getNextWarningMark() = SimpleTimeMark.now() + virtualReminderInterval
    private fun refreshSound() =
        soundString.takeIf(String::isNotEmpty)?.let { SoundUtils.createSound(it, 1f, isWarning = true) }

    @HandleEvent
    private fun onKeybind(event: GuiKeyPressEvent) {
        if (!PestTrapApi.inInventory) return
        if (!config.releaseHotkey.isKeyHeld()) return
        InventoryUtils.clickSlot(16)
    }

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(config.warningConfig.warningSound) {
            warningSound = refreshSound()
        }
        ConditionalUtils.onToggle(reminderInterval) {
            nextWarningMark = getNextWarningMark()
            scheduleWarning()
        }
        ConditionalUtils.onToggle(config.warningConfig.warningDisplayType) {
            nextWarningMark = SimpleTimeMark.now() + 5.seconds
            scheduleWarning()
        }
        ConditionalUtils.onToggle(config.warningConfig.enabledWarnings, observer = ::scheduleWarning)
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onIslandJoin() = scheduleWarning()

    private val warningTask = ScheduledTask("pest trap warning") { warn() }

    private fun scheduleWarning() {
        if (applicableWarnings().isEmpty()) warningTask.cancel() else warningTask.schedule(nextWarningMark)
    }

    private fun applicableWarnings() = allActiveWarnings.filter { it in userEnabledWarnings }

    private fun WarningReason.getDescriptiveWarning(): String = when (this) {
        WarningReason.TRAP_FULL -> {
            val trapsFull = fullTraps?.size ?: 3
            val trapsFormatting = StringUtils.pluralize(trapsFull, "Trap")
            "§cFull $trapsFormatting: §f${fullTraps?.joinToString("§7, ") { "§a#$it" }}"
        }

        WarningReason.NO_BAIT -> {
            val trapsNoBait = noBaitTraps?.size ?: 3
            val trapsFormatting = StringUtils.pluralize(trapsNoBait, "Trap")
            "§cNo Bait $trapsFormatting: §f${noBaitTraps?.joinToString("§7, ") { "§a#$it" }}"
        }

        WarningReason.UNPLACED_TRAPS -> {
            val trapsLeft = maxTraps - (trapsPlaced ?: 0)
            val unPlacedTrapFormatting = StringUtils.pluralize(trapsLeft, "Trap")
            val placedTrapFormatting = StringUtils.pluralize((trapsPlaced ?: 0), "Trap")
            "§aUnplaced $unPlacedTrapFormatting: §c$trapsPlaced§4/§c$maxTraps §a$placedTrapFormatting Placed"
        }
    }

    @HandleEvent
    private fun onPestTrapDataUpdate(event: PestTrapDataEvent) {
        allActiveWarnings.clear()
        if (event.trapsPlaced < maxTraps) allActiveWarnings.add(WarningReason.UNPLACED_TRAPS)
        if (event.fullTraps.isNotEmpty()) allActiveWarnings.add(WarningReason.TRAP_FULL)
        if (event.noBaitTraps.isNotEmpty()) allActiveWarnings.add(WarningReason.NO_BAIT)
        scheduleWarning()
    }

    private fun warn() {
        if (!IslandType.GARDEN.isInIsland()) return
        val activeWarnings = applicableWarnings().map { it.getDescriptiveWarning() }

        warningSound?.playSound()
        if (titleWarnEnabled) TitleManager.sendTitle(activeWarnings.first())
        if (chatWarnEnabled) activeWarnings.forEach { ChatUtils.chat(it, replaceSameMessage = true) }

        nextWarningMark = getNextWarningMark()
        scheduleWarning()
    }
}
