package at.hannibal2.skyhanni.features.itemabilities.abilitycooldown

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemAbilityActivationJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemAbilityJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemAbilityTriggerJson
import at.hannibal2.skyhanni.features.dungeon.DungeonApi
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.oneDecimal
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.ServerTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.inPartialSeconds
import at.hannibal2.skyhanni.utils.roundedUpSeconds
import kotlin.math.floor
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class ItemAbility(val id: String, private val data: ItemAbilityJson, previous: ItemAbility? = null) {

    val internalNames: List<NeuInternalName> = requireNotNull(data.internalNames)
    val alternativePosition: Boolean get() = data.alternativePosition
    val soundTriggers = data.triggers.filter { it.sound != null }
    val textTriggers = data.triggers.filter { it.text != null }

    private var cooldownEnd: ServerTimeMark = previous?.cooldownEnd ?: ServerTimeMark.farPast()
    private var castEnd: ServerTimeMark = previous?.castEnd ?: ServerTimeMark.farPast()
    private var uptimeEnd: ServerTimeMark = previous?.uptimeEnd ?: ServerTimeMark.farPast()
    private var uptimeColorValue: LorenzColor? = previous?.uptimeColorValue
    private var lastItemClick: SimpleTimeMark = previous?.lastItemClick ?: SimpleTimeMark.farPast()

    var lastActionBarTrigger: ItemAbilityTriggerJson? = textTriggers.firstOrNull { it == previous?.lastActionBarTrigger }

    val timerColor: LorenzColor?
        get() = when {
            isCasting() -> LorenzColor.WHITE
            isInUptime() -> uptimeColorValue
            else -> null
        }

    fun activate(activation: ItemAbilityActivationJson?) {
        val now = ServerTimeMark.now()
        val fixedCooldown = activation?.cooldown
        val castTime = data.castTime ?: Duration.ZERO
        if (castTime.isPositive()) {
            // A fixed cooldown on a cast ability is the penalty for interrupting the cast.
            if (fixedCooldown != null) {
                if (!isCasting()) return
                castEnd = ServerTimeMark.farPast()
                uptimeEnd = ServerTimeMark.farPast()
                cooldownEnd = now + fixedCooldown
                return
            }
            if (isCasting() || isOnCooldown()) return
        }

        castEnd = now + castTime
        uptimeEnd = castEnd + (activation?.uptime ?: data.uptime ?: Duration.ZERO)
        uptimeColorValue = activation?.color ?: data.uptimeColor
        cooldownEnd = now + (fixedCooldown ?: (data.cooldown * getMageMultiplier()))
    }

    fun reset() {
        castEnd = ServerTimeMark.farPast()
        cooldownEnd = ServerTimeMark.farPast()
        uptimeEnd = ServerTimeMark.farPast()
        uptimeColorValue = null
        lastItemClick = SimpleTimeMark.farPast()
        lastActionBarTrigger = null
    }

    fun setItemClick() {
        lastItemClick = SimpleTimeMark.now()
    }

    fun wasRecentlyClicked(): Boolean = lastItemClick.passedSince() < 400.milliseconds

    fun isCasting(): Boolean = castEnd.isInFuture()

    fun isInUptime(): Boolean = !isCasting() && uptimeEnd.isInFuture()

    fun isOnCooldown(): Boolean = cooldownEnd.isInFuture()

    fun isActive(): Boolean = uptimeEnd.isInFuture() || isOnCooldown()

    fun remaining(): Duration = when {
        isCasting() -> castEnd.timeUntil()
        isInUptime() -> uptimeEnd.timeUntil()
        else -> cooldownEnd.timeUntil()
    }

    fun getDurationText(): String {
        val duration = remaining()
        return if (duration < 1.6.seconds) {
            duration.inPartialSeconds.roundTo(1).oneDecimal()
        } else {
            duration.roundedUpSeconds.toString()
        }
    }

    companion object {

        internal fun fromRepo(data: Map<String, ItemAbilityJson>, current: List<ItemAbility>): List<ItemAbility> {
            val previous = current.associateBy { it.id }
            return data.mapNotNull { [id, json] ->
                if (json.internalNames == null) {
                    SkyHanniMod.logger.warn("Skipping item ability '$id' with missing internal_names")
                    return@mapNotNull null
                }
                ItemAbility(id, json, previous[id])
            }
        }

        private fun getMageMultiplier(): Double {
            if (!DungeonApi.inDungeon()) return 1.0
            if (DungeonApi.playerClass != DungeonApi.DungeonClass.MAGE) return 1.0

            var abilityCooldownMultiplier = 1.0
            abilityCooldownMultiplier -= if (DungeonApi.isUniqueClass) {
                0.5 // 50% base reduction at level 0
            } else {
                0.25 // 25% base reduction at level 0
            }

            // 1% ability reduction every other level
            abilityCooldownMultiplier -= 0.01 * floor(DungeonApi.playerClassLevel / 2f)

            return abilityCooldownMultiplier
        }
    }
}
