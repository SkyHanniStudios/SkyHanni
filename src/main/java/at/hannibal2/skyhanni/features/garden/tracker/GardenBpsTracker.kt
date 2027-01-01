package at.hannibal2.skyhanni.features.garden.tracker

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.garden.GardenBpsTrackerConfig.GardenUptimeDisplayText
import at.hannibal2.skyhanni.events.garden.farming.CropClickEvent
import at.hannibal2.skyhanni.features.garden.GardenApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils.afterChange
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.TimeUtils.ticks
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.Searchable
import at.hannibal2.skyhanni.utils.renderables.primitives.StringRenderable
import at.hannibal2.skyhanni.utils.renderables.primitives.live
import at.hannibal2.skyhanni.utils.renderables.toSearchable
import at.hannibal2.skyhanni.utils.tracker.SessionUptime
import at.hannibal2.skyhanni.utils.tracker.SkyhanniTimedTracker
import at.hannibal2.skyhanni.utils.tracker.TimedTrackerData
import at.hannibal2.skyhanni.utils.tracker.TrackerData
import com.google.gson.annotations.Expose
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GardenBpsTracker {
    private val config get() = GardenApi.config.gardenBpsTracker

    val tracker = SkyhanniTimedTracker(
        "Garden Block Break Tracker",
        { Data() },
        { it.garden.gardenBpsTracker },
        { drawDisplay(it) },
        customUptimeControl = true,
        trackerConfig = { config.perTrackerConfig },
    )

    class TimedData : TimedTrackerData<Data>({ Data() })

    class Data : TrackerData<SessionUptime.Garden>(SessionUptime.Garden::class) {
        @Expose
        var blocksBroken: Int = 0

        fun getBps(): Double {
            val uptime = getTotalUptime()
            // impossible bps amounts when under a second
            return if (uptime > 1.seconds) blocksBroken.toDouble() / uptime.inWholeSeconds else 0.0
        }
    }

    @HandleEvent
    fun onCropBreak(event: CropClickEvent) {
        if (blockBreaksLastFiveTicks == 0) DelayedRun.runDelayed(5.ticks, "garden bps block breaks") { addBlockBreaks() }
        blockBreaksLastFiveTicks++
    }

    private fun addBlockBreaks() {
        tracker.modify { it.blocksBroken += blockBreaksLastFiveTicks }
        blockBreaksLastFiveTicks = 0
    }

    @HandleEvent
    fun onGuiRenderOverlay() {
        if (!isEnabled()) return
        tracker.renderDisplay(config.pos)
    }

    @HandleEvent
    fun onConfigLoad() {
        config.uptimeDisplayText.afterChange {
            tracker.update()
        }
    }

    private var blockBreaksLastFiveTicks = 0
    var storage = GardenApi.storage

    private fun drawDisplay(data: Data): List<Searchable> = buildList {
        val lineMap = mutableMapOf<GardenUptimeDisplayText, Searchable>()
        lineMap[GardenUptimeDisplayText.TITLE] = StringRenderable("§6Crop Break Tracker").toSearchable()

        if (data.getBps() > 0) {
            lineMap[GardenUptimeDisplayText.BPS] =
                Renderable.live { StringRenderable("§7Blocks/Second: §e${data.getBps().roundTo(2)}") }.toSearchable()
        }

        lineMap[GardenUptimeDisplayText.BLOCKS_BROKEN] =
            StringRenderable("§7Blocks Broken: §e${data.blocksBroken.addSeparators()}").toSearchable()

        return formatDisplay(lineMap)
    }

    private fun formatDisplay(lineMap: MutableMap<GardenUptimeDisplayText, Searchable>): List<Searchable> {
        val newList = mutableListOf<Searchable>()
        newList.addAll(config.uptimeDisplayText.get().mapNotNull { lineMap[it] })
        return newList
    }

    private fun isEnabled() = GardenApi.inGarden() && config.showDisplay
}
