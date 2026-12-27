package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.features.fishing.IsFishingDetection.isFishing
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.itemNameWithoutColor
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalNames
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.StringUtils.createCommaSeparatedList
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object ChargeBottleNotification {

    private val config get() = SkyHanniMod.feature.misc

    private val emptyBottles = setOf(
        "THUNDER_IN_A_BOTTLE_EMPTY",
        "STORM_IN_A_BOTTLE_EMPTY",
        "HURRICANE_IN_A_BOTTLE_EMPTY",
    ).toInternalNames()

    private val bottles = setOf(
        "THUNDER_IN_A_BOTTLE",
        "STORM_IN_A_BOTTLE",
        "HURRICANE_IN_A_BOTTLE",
    ).toInternalNames()

    private var lastChecked = SimpleTimeMark.farPast()

    @OptIn(PollingHandler::class)
    @HandleEvent
    private fun onSecondPassed(event: SecondPassedEvent) {
        if (!isEnabled()) return
        if (lastChecked.passedSince() < 10.seconds) return

        lastChecked = SimpleTimeMark.now()
        if (!isFishing) return
        if (emptyBottles.any { InventoryUtils.isItemInInventory(it) }) return
        val bottlesInInventory = bottles.filter { InventoryUtils.isItemInInventory(it) }
            .map { it.itemNameWithoutColor }
        if (bottlesInInventory.isEmpty()) return
        val size = bottlesInInventory.size

        ChatUtils.notifyOrDisable(
            "You are currently fishing, but " +
                "${bottlesInInventory.createCommaSeparatedList()} ${StringUtils.pluralize(size, "is", "are")} full",
            config::chargeBottleNotification,
        )
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(76, "misc.thunderBottleNotification", "misc.chargeBottleNotification")
    }

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && config.chargeBottleNotification
}
