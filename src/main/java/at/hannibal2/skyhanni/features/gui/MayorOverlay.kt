package at.hannibal2.skyhanni.features.gui

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.enums.OutsideSBFeature
import at.hannibal2.skyhanni.data.ElectionApi
import at.hannibal2.skyhanni.data.Perk
import at.hannibal2.skyhanni.data.Perk.Companion.toPerk
import at.hannibal2.skyhanni.data.model.SkyblockStat.MAGIC_FIND
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.primitives.WrappedStringRenderable.Companion.wrappedText
import at.hannibal2.skyhanni.utils.renderables.primitives.text

private val config get() = SkyHanniMod.feature.gui.mayorOverlay

enum class MayorOverlay(private val configLine: String, private val createLines: () -> Renderable) {
    TITLE(
        "Title",
        { Renderable.text("§6§lMAYOR OVERLAY") },
    ),
    MAYOR(
        "Mayor",
        {
            val currentMayor = ElectionApi.currentMayor
            renderPerson(
                "Mayor",
                currentMayor?.mayorName,
                currentMayor?.activePerks,
            )
        },
    ),
    MINISTER(
        "Minister",
        {
            val currentMinister = ElectionApi.currentMinister
            renderPerson(
                "Minister",
                currentMinister?.mayorName,
                currentMinister?.activePerks,
            )
        },
    ),
    CANDIDATES(
        "Candidates",
        {
            val candidates = ElectionApi.rawMayorData?.current?.candidates.orEmpty()

            Renderable.vertical(
                candidates.map { candidate ->
                    renderPerson(
                        "Candidate",
                        candidate.name,
                        candidate.perks.orEmpty().mapNotNull { it.toPerk() },
                    )
                },
                spacing = config.candidateSpacing.get(),
            )
        },
    ),
    NEW_MAYOR(
        "New Mayor Time",
        {
            Renderable.text("§7New Mayor in: §e${ElectionApi.nextMayorTimestamp.timeUntil().format(showMilliSeconds = false)}")
        },
    ),
    ;

    override fun toString() = configLine

    @SkyHanniModule
    companion object {
        private var electionLines = emptyMap<MayorOverlay, Renderable>()

        private fun updateElectionLines() {
            electionLines = (entries - NEW_MAYOR).associateWith { it.createLines() }
        }

        @HandleEvent
        private fun onElectionUpdate() = updateElectionLines()

        @HandleEvent
        private fun onConfigLoad() {
            ConditionalUtils.onToggle(config.showPerks, config.candidateSpacing) { updateElectionLines() }
            updateElectionLines()
        }

        @HandleEvent(onlyOnSkyblockOrFeatures = [OutsideSBFeature.MAYOR_OVERLAY])
        fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
            if (!config.enabled) return
            val lines = config.mayorOverlay.mapNotNull { if (it == NEW_MAYOR) it.createLines() else electionLines[it] }
            config.position.renderRenderable(Renderable.vertical(lines, spacing = config.spacing), posLabel = "Mayor Overlay")
        }
    }
}

private fun renderPerson(title: String, name: String?, perks: List<Perk>?): Renderable {
    val colorCode = ElectionApi.mayorNameToColorCode(name.orEmpty())
    val perkLines = perks?.takeIf { config.showPerks.get() }?.map { perk ->
        " ${if (perk.minister) "§6${MAGIC_FIND.hypixelIcon} " else ""}§e${perk.perkName}" to "§7${perk.description}"
    }.orEmpty()

    return Renderable.vertical(
        buildMap {
            name?.let { put("$colorCode$title $it", null) }
            putAll(perkLines)
        }.map { (key, value) ->
            value?.let {
                Renderable.hoverTips(
                    Renderable.text(key),
                    listOf(Renderable.wrappedText(it, 200)),
                )
            } ?: Renderable.text(key)
        },
    )
}
