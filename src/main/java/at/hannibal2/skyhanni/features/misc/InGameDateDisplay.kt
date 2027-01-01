package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.ScoreboardData
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils.formatted
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object InGameDateDisplay {

    private val config get() = SkyHanniMod.feature.gui.inGameDate

    private val patternGroup = RepoPattern.group("misc.ingametime")

    /**
     * REGEX-TEST: Spring 26th
     * REGEX-TEST: Early Winter 1st
     */
    private val monthAndDatePattern by patternGroup.pattern(
        "date",
        ".*(?:(?:Early|Late) )?(?:Winter|Spring|Summer|Autumn) [0-9]{1,2}(?:nd|rd|th|st)?.*",
    )

    /**
     * REGEX-TEST: 8:30am ☀
     * REGEX-TEST: 11:40pm ☽
     */
    private val timeSymbolsPattern by patternGroup.pattern(
        "symbols",
        "[☀☽࿇]",
    )

    private var scoreboardDate: Renderable? = null

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(config.includeSunMoon, config.includeOrdinal) { updateScoreboardDate() }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onScoreboardUpdate() = updateScoreboardDate()

    @HandleEvent
    private fun onIslandJoin() = updateScoreboardDate()

    private fun updateScoreboardDate() {
        // we need this to grab the moon/sun symbol
        val list = ScoreboardData.sidebarLinesFormatted
        var monthAndDate = (list.find { monthAndDatePattern.matches(it) } ?: "??").trim()
        if (monthAndDate.last().isDigit()) {
            monthAndDate = "${monthAndDate}${SkyBlockTime.daySuffix(monthAndDate.takeLast(2).trim().toInt())}"
        }
        val time = list.find { it.lowercase().contains("am ") || it.lowercase().contains("pm ") } ?: "??"
        val date = "$monthAndDate, Year ${SkyBlockTime.now().year} ${time.trim()}".removeColor()
        scoreboardDate = createDisplay(if (config.includeSunMoon.get()) date else timeSymbolsPattern.matcher(date).replaceAll(""))
    }

    private fun createCalculatedDate(): Renderable {
        val seconds = SimpleTimeMark.now().toSeconds()
        val date = SimpleTimeMark.fromUnixSeconds(seconds - seconds % config.refreshSeconds).toSkyBlockTime()
        val symbol = if (date.hour in 6..<17) "☀" else "☽"
        return createDisplay(if (config.includeSunMoon.get()) "${date.formatted()} $symbol" else date.formatted())
    }

    private fun createDisplay(date: String) = Renderable.text(if (config.includeOrdinal.get()) date else date.removeOrdinal())

    private fun String.removeOrdinal() = replace("nd", "").replace("rd", "").replace("st", "").replace("th", "")

    @HandleEvent(onlyOnSkyblock = true)
    fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!config.enabled) return

        val display = (if (config.useScoreboard) scoreboardDate else createCalculatedDate()) ?: return
        config.position.renderRenderable(display, posLabel = "In-game Date Display")
    }

    fun isEnabled() = SkyBlockUtils.inSkyBlock && config.enabled
}
