package at.hannibal2.skyhanni.features.gui.customscoreboard

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.enums.OutsideSBFeature
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ScoreboardData
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.GuiPositionMovedEvent
import at.hannibal2.skyhanni.events.IslandChangeEvent
import at.hannibal2.skyhanni.events.ScoreboardUpdateEvent
import at.hannibal2.skyhanni.events.hypixel.HypixelJoinEvent
import at.hannibal2.skyhanni.features.gui.customscoreboard.ScoreboardLine.Companion.align
import at.hannibal2.skyhanni.features.gui.customscoreboard.elements.ScoreboardElement
import at.hannibal2.skyhanni.features.gui.customscoreboard.elements.ScoreboardElementTitle
import at.hannibal2.skyhanni.features.gui.customscoreboard.events.ScoreboardEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun.runDelayed
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.firstLetterUppercase
import at.hannibal2.skyhanni.utils.TabListData
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import java.util.regex.Pattern
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * TODO LIST
 *  - countdown events like fishing festival + fiesta when its not on tablist
 *  - choose the amount of decimal places in shorten nums
 *  - heavily optimize elements and events by only updating them when absolutely needed
 */
@SkyHanniModule
object CustomScoreboard {

    private var display: Renderable? = null
    private var cache: Renderable? = null

    private var currentIslandEntries = emptyList<ScoreboardElement>()
    var currentIslandEvents = emptyList<ScoreboardEvent>()
        private set

    var activePatterns = emptyList<Pattern>()
        private set

    private const val GUI_NAME = "Custom Scoreboard"

    private var nextScoreboardUpdate = SimpleTimeMark.farFuture()

    private var dirty = false

    private var lastLines: List<ScoreboardLine> = emptyList()

    private var warningSilenced = false

    private val customScoreboardModLoaded by lazy {
        PlatformUtils.isModInstalled("customscoreboard")
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onGuiRenderOverlay() {
        if (!isEnabled()) return
        display ?: return

        val render = cache?.let {
            if (!TabListData.fullyLoaded && displayConfig.cacheScoreboardOnIslandSwitch) it
            else null
        } ?: display ?: return

        // We want to update the background every time, so we can have a smooth transition when using chroma as the color
        val finalRenderable = RenderBackground.addBackground(render)

        RenderBackground.updatePosition(finalRenderable)

        config.position.renderRenderable(finalRenderable, posLabel = GUI_NAME)
    }

    @HandleEvent
    private fun onGuiPositionMoved(event: GuiPositionMovedEvent) {
        if (event.guiName == GUI_NAME) {
            with(displayConfig.alignment) {
                if (horizontalAlignment != HorizontalAlignment.DONT_ALIGN || verticalAlignment != VerticalAlignment.DONT_ALIGN) {
                    val tempHori = horizontalAlignment
                    val tempVert = verticalAlignment

                    horizontalAlignment = HorizontalAlignment.DONT_ALIGN
                    verticalAlignment = VerticalAlignment.DONT_ALIGN
                    ChatUtils.clickableChat(
                        "Disabled Custom Scoreboard auto-alignment. Click here to undo this action!",
                        oneTimeClick = true,
                        onClick = {
                            horizontalAlignment = tempHori
                            verticalAlignment = tempVert
                            ChatUtils.chat("Enabled Custom Scoreboard auto-alignment.")
                        },
                    )
                }
            }
        }
    }

    @HandleEvent
    private fun onTick() {
        if (!isEnabled()) return

        if (dirty || nextScoreboardUpdate.isInPast()) {
            nextScoreboardUpdate = 250.milliseconds.fromNow()
            dirty = false
            val newLines = createLines().removeEmptyLinesFromEdges()
            if (newLines != lastLines) {
                lastLines = newLines
                display = newLines.createRenderable()
                if (TabListData.fullyLoaded) {
                    cache = display
                }
            }
        }

        // Remove Known Lines, so we can get the unknown ones
        if (SkyBlockUtils.inSkyBlock && displayConfig.useCustomLines && SkyBlockUtils.lastWorldSwitch.passedSince() > 7.seconds)
            UnknownLinesHandler.handleUnknownLines()
    }

    @HandleEvent(ScoreboardUpdateEvent::class)
    private fun onScoreboardChange() {
        dirty = true
    }

    internal val config get() = SkyHanniMod.feature.gui.customScoreboard
    internal val displayConfig get() = config.display
    internal val informationFilteringConfig get() = config.informationFiltering
    private val eventsConfig get() = displayConfig.events

    private fun createLines() = when {
        !SkyBlockUtils.inSkyBlock -> addAllNonSkyBlockLines()
        !displayConfig.useCustomLines -> addDefaultSkyBlockLines()
        else -> addCustomSkyBlockLines()
    }

    private fun addAllNonSkyBlockLines() = buildList {
        addAll(ScoreboardElementTitle.getLines())
        addAll(ScoreboardData.sidebarLinesFormatted.map { it.align() })
    }

    private fun addDefaultSkyBlockLines() = buildList {
        add(ScoreboardData.objectiveTitle align displayConfig.titleAndFooter.alignTitle)
        addAll(ScoreboardData.sidebarLinesFormatted.map { it.align() })
    }

    private fun addCustomSkyBlockLines() = buildList<ScoreboardLine> {
        for (element in currentIslandEntries) {
            val lines = element.getLines()
            if (lines.isEmpty()) continue

            if (
                informationFilteringConfig.hideConsecutiveEmptyLines &&
                lines.first().display.isEmpty() &&
                lastOrNull()?.display?.isEmpty() == true
            ) {
                continue
            }

            addAll(lines)
        }
    }

    private fun List<ScoreboardLine>.createRenderable() = Renderable.vertical(
        map { Renderable.text(it.display, horizontalAlign = it.alignment) },
        displayConfig.lineSpacing - 10,
        horizontalAlign = HorizontalAlignment.CENTER,
        verticalAlign = VerticalAlignment.CENTER,
    )

    private fun List<ScoreboardLine>.removeEmptyLinesFromEdges(): List<ScoreboardLine> =
        takeIf { !informationFilteringConfig.hideEmptyLinesAtTopAndBottom }
            ?: dropWhile { it.display.isBlank() }.dropLastWhile { it.display.isBlank() }

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(
            config.scoreboardEntries,
            eventsConfig.eventEntries,
        ) {
            updateIslandEntries()
        }
        // For some reason using ConditionalUtils.onEnable makes it call this callback 3 times
        config.enabled.whenChanged { old, new ->
            if (old == new || !new) return@whenChanged
            showDeprecatedWarning()
        }
    }

    @HandleEvent(HypixelJoinEvent::class)
    private fun onHypixelJoin() {
        updateAllIslandEntries()
        showDeprecatedWarning()
    }

    @HandleEvent
    private fun onWorldChange() {
        runDelayed(2.seconds) {
            if (!SkyBlockUtils.inSkyBlock || !(SkyBlockUtils.onHypixel && OutsideSBFeature.CUSTOM_SCOREBOARD.isSelected())) dirty = true
        }
    }

    @HandleEvent
    private fun onIslandChange(event: IslandChangeEvent) {
        if (event.newIsland == IslandType.NONE) updateAllIslandEntries()
        else updateIslandEntries()

        showDeprecatedWarning()
    }

    private fun showDeprecatedWarning() {
        if (!isEnabled() || warningSilenced) return

        // Nothing to advertise if the replacement is already installed.
        // It can override this scoreboard itself and offers a side by side comparison, so we leave it enabled.
        if (customScoreboardModLoaded) return

        ChatUtils.clickableLinkChat(
            message = "Custom Scoreboard is deprecated and no longer supported.\n" +
                "Please switch to §bSkyBlock Custom Scoreboard§c, a standalone replacement\n" +
                "created and maintained by a trusted former SkyHanni contributor.\n" +
                "§e[Click here to open it on Modrinth]",
            url = "https://modrinth.com/mod/skyblock-custom-scoreboard",
            prefixColor = "§c",
            replaceSameMessage = true,
            hover = """
            §eWhy use the replacement?

            §7• §a100% feature parity with SkyHanni's Custom Scoreboard
            §7• §aWorks identically by default
            §7• §aBug fixes and improvements released independently
            §7• §aAdditional features not available in SkyHanni
            §7• §aConfig migration from SkyHanni is supported
            §7• §aMaintained by a trusted former SkyHanni contributor
            """.trimIndent(),
        )

        ChatUtils.clickableChat(
            message = "§2§l[I GET IT]",
            prefix = false,
            replaceSameMessage = true,
            oneTimeClick = true,
            onClick = {
                warningSilenced = true
                ChatUtils.chat(
                    message = "§eSkyHanni's §aCustom Scoreboard is still deprecated...\n" +
                        "§aBut you will no longer be bothered about it this session!",
                    prefix = false,
                )
            },
        )
    }

    private fun updateIslandEntries() {
        currentIslandEntries = config.scoreboardEntries.get().map { it.element }.filter { it.showIsland() }
        currentIslandEvents = eventsConfig.eventEntries.get().map { it.event }.filter { it.showIsland() }

        activePatterns = (ScoreboardConfigElement.getElements() + ScoreboardConfigEventElement.getEvents())
            .filter { it.showIsland() }
            .flatMap { it.elementPatterns }
            .distinct()
        activePatterns += ScoreboardPattern.brokenPatterns
    }

    private fun updateAllIslandEntries() {
        currentIslandEntries = config.scoreboardEntries.get().map { it.element }
        currentIslandEvents = eventsConfig.eventEntries.get().map { it.event }

        activePatterns = ScoreboardConfigElement.getElements()
            .flatMap { it.elementPatterns }
            .distinct()
        activePatterns += ScoreboardPattern.brokenPatterns
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Custom Scoreboard")
        event.addIrrelevant {
            if (!config.enabled.get()) {
                add("Custom Scoreboard disabled.")
            } else {
                add("Custom Scoreboard Lines:")
                addAll(formatEntriesDebug(config.scoreboardEntries.get().map { it.name to it.element }, currentIslandEntries))

                add("Custom Scoreboard Events:")
                addAll(formatEntriesDebug(eventsConfig.eventEntries.get().map { it.name to it.event }, currentIslandEvents))

                add("Active Patterns (${activePatterns.size}):")
                activePatterns.forEach { add("   $it") }

                allUnknownLines.takeIfNotEmpty()?.let { set ->
                    add("Recent Unknown Lines:")
                    set.forEach { add("   ${it.line}") }
                }
            }
        }
    }

    private fun formatEntriesDebug(entries: List<Pair<String, ScoreboardElement>>, currentIslandList: List<ScoreboardElement>) =
        entries.map { (name, element) ->
            val lines = element.getLines().takeIf { it.isNotEmpty() }?.joinToString(", ") { it.display } ?: "No lines to display"
            "   ${name.firstLetterUppercase()} - " +
                "island: ${element.showIsland()} - " +
                "in Island: ${element in currentIslandList} - " +
                "show: ${element.showWhen()} - " +
                lines
        }

    @JvmStatic
    fun resetAppearance() {
        with(config.scoreboardEntries) {
            get().clear()
            get().addAll(ScoreboardConfigElement.defaultOptions)
            notifyObservers()
        }
    }

    private fun isEnabled() =
        (SkyBlockUtils.inSkyBlock || (OutsideSBFeature.CUSTOM_SCOREBOARD.isSelected() && SkyBlockUtils.onHypixel)) && config.enabled.get()

    @JvmStatic
    fun isHideVanillaScoreboardEnabled() = isEnabled() && displayConfig.hideVanillaScoreboard.get()
}
