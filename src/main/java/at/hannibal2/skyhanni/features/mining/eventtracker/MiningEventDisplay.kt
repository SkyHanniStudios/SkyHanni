package at.hannibal2.skyhanni.features.mining.eventtracker

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.enums.OutsideSBFeature
import at.hannibal2.skyhanni.config.features.mining.MiningEventConfig
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.features.mining.eventtracker.MiningEventType.Companion.CompressFormat
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.asTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.text

@SkyHanniModule
object MiningEventDisplay {
    private val config get() = SkyHanniMod.feature.mining.miningEvent
    private var display = emptyList<Renderable>()
    private var nextEventEnd = SimpleTimeMark.farPast()

    private val islandEventData = mutableMapOf<IslandType, MiningIslandEventInfo>()

    @HandleEvent
    private fun onConfigLoad() = with(config) {
        ConditionalUtils.onToggle(showType, compressedFormat, islandAsIcon, passedEvents) { update() }
    }

    @HandleEvent
    private fun onIslandChange() = update()

    fun update() = DelayedRun.runOrNextTick(::updateDisplay)

    private fun updateDisplay() {
        display = updateEvents()
        val nextEnd = islandEventData.values.flatMap { it.islandEvents }
            .map { it.endsAt.asTimeMark() }
            .filter { it.isInFuture() }
            .minOrNull() ?: return
        if (nextEnd == nextEventEnd) return
        nextEventEnd = nextEnd
        DelayedRun.runDelayed(nextEnd.timeUntil(), ::updateDisplay)
    }

    @HandleEvent(onlyOnSkyblockOrFeatures = [OutsideSBFeature.MINING_EVENT_DISPLAY])
    private fun onGuiRenderOverlay() {
        val shouldDisplay = if (SkyBlockUtils.inSkyBlock) {
            MiningEventTracker.isMiningIsland() || config.outsideMining
        } else {
            // The @HandleEvent predicate already ensures the OutsideSBFeature is enabled, so always show.
            true
        }
        if (!config.enabled || !shouldDisplay) return

        config.position.renderRenderables(display, posLabel = "Mining Event Tracker")
    }

    private fun MiningIslandEventInfo.updateLastEvent() {
        val firstEvent = islandEvents.firstOrNull() ?: return
        if (firstEvent.endsAt.asTimeMark().isInPast()) lastEvent = firstEvent.event
    }

    private fun updateEvents(): List<Renderable> = buildList {
        if (MiningEventTracker.apiError) {
            val count = MiningEventTracker.apiErrorCount
            addString("§cMining Event API Error! ($count)")
            addString("§cSwap servers to try again!")
        }

        val sortedIslandEventData = islandEventData.entries
            .sortedBy { entry ->
                when (entry.key) {
                    IslandType.DWARVEN_MINES -> 0
                    IslandType.CRYSTAL_HOLLOWS -> 1
                    else -> Int.MAX_VALUE
                }
            }
            .associate { it.key to it.value }

        for ([islandType, eventDetails] in sortedIslandEventData) {
            val shouldShow = when (config.showType.get()) {
                MiningEventConfig.ShowType.DWARVEN -> islandType == IslandType.DWARVEN_MINES
                MiningEventConfig.ShowType.CRYSTAL -> islandType == IslandType.CRYSTAL_HOLLOWS
                MiningEventConfig.ShowType.CURRENT -> islandType.isInIsland()
                else -> true
            }

            eventDetails.updateLastEvent()

            if (!shouldShow) continue
            val upcomingEvents = formatUpcomingEvents(eventDetails.islandEvents, eventDetails.lastEvent)
            val islandName = if (config.islandAsIcon.get()) {
                Renderable.horizontal(getIslandIcon(islandType))
            } else {
                Renderable.text("§a${islandType.displayName}§8:")
            }
            add(Renderable.horizontal(listOf(islandName) + upcomingEvents, 3))
        }
    }

    private val mithrilOre = "MITHRIL_ORE".toInternalName()
    private val perfRuby = "PERFECT_RUBY_GEM".toInternalName()
    private fun getIslandIcon(islandType: IslandType) = listOf(
        when (islandType) {
            IslandType.DWARVEN_MINES -> Renderable.item(mithrilOre)
            IslandType.CRYSTAL_HOLLOWS -> Renderable.item(perfRuby)
            else -> unknownDisplay
        },
        Renderable.text("§8:"),
    )

    private val unknownDisplay = Renderable.text("§7???")
    private val transitionDisplay = Renderable.text("§8->")

    private fun formatUpcomingEvents(events: List<RunningEventType>, lastEvent: MiningEventType?): Array<Renderable> {
        val upcoming = events.filter { !it.endsAt.asTimeMark().isInPast() }
            .flatMap {
                if (it.isDoubleEvent) listOf(it.event, it.event) else listOf(it.event)
                /* if (it.isDoubleEvent) "${it.event} §8-> ${it.event}" else it.event.toString() */
            }.map { it.getRenderable() }.toMutableList()

        if (upcoming.isEmpty()) upcoming.add(unknownDisplay)
        if (config.passedEvents.get() && upcoming.size < 4) lastEvent?.let { upcoming.add(0, it.getRenderableAsPast()) }
        return upcoming.flatMap { listOf(it, transitionDisplay) }.dropLast(1).toTypedArray()
        /* return upcoming.joinToString(" §8-> ") */
    }

    fun updateData(eventData: MiningEventData) {
        for ([islandType, events] in eventData.runningEvents) {
            // we now ignore mineshaft events.
            if (islandType == IslandType.MINESHAFT) continue
            val sorted = events.filter { islandType == IslandType.DWARVEN_MINES || !it.event.dwarvenSpecific }
                .sortedBy { it.endsAt - it.event.defaultLength.inWholeMilliseconds }

            val oldData = islandEventData[islandType]
            if (oldData == null) {
                if (sorted.isNotEmpty()) {
                    islandEventData[islandType] = MiningIslandEventInfo(sorted)
                }
            } else {
                oldData.updateLastEvent()
                oldData.islandEvents = sorted
            }
        }
        update()
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.transform(46, "mining.miningEvent.compressedFormat") {
            ConfigUtils.migrateBooleanToEnum(it, CompressFormat.COMPACT_TEXT, CompressFormat.DEFAULT)
        }
    }
}

private class MiningIslandEventInfo(var islandEvents: List<RunningEventType>, var lastEvent: MiningEventType? = null)
