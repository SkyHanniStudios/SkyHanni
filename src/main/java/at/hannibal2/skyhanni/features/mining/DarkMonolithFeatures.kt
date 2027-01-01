package at.hannibal2.skyhanni.features.mining

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.mining.dwarves.DarkMonolithConfig
import at.hannibal2.skyhanni.config.storage.Resettable
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.IslandChangeEvent
import at.hannibal2.skyhanni.events.ServerBlockChangeEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.minecraft.ChunkLoadEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.BlockUtils.getBlockAt
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LocationUtils.maxBox
import at.hannibal2.skyhanni.utils.LocationUtils.minBox
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RenderDisplayHelper
import at.hannibal2.skyhanni.utils.ThrottledRun
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addSearchString
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.expandBlock
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.Searchable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.renderables.toSearchable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import at.hannibal2.skyhanni.utils.tracker.ItemTrackerData
import at.hannibal2.skyhanni.utils.tracker.SessionUptime
import at.hannibal2.skyhanni.utils.tracker.SkyHanniItemTracker
import com.google.gson.annotations.Expose
import net.minecraft.core.Direction
import net.minecraft.world.level.block.Blocks.DRAGON_EGG
import net.minecraft.world.phys.AABB
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object DarkMonolithFeatures {

    class Data : ItemTrackerData<SessionUptime.Normal>(SessionUptime.Normal::class) {
        override fun getDescription(timesGained: Long) = emptyList<String>()
        override fun getCoinName(item: TrackedItem) = "§6Monolith Coins"
        override fun getCoinDescription(item: TrackedItem) = emptyList<String>()

        @Expose
        var monolithsLooted: Long = 0
    }

    private val mithrilPowderItem = "SKYBLOCK_POWDER_MITHRIL".toInternalName()
    private val rockTheFishItem = "ROCK_THE_FISH".toInternalName()

    private val patternGroup = RepoPattern.group("mining.dwarves.darkmonolith")
    private val config get() = SkyHanniMod.feature.mining.darkMonolith
    private val tracker = SkyHanniItemTracker(
        "Dark Monolith Tracker",
        createNewSession = { Data() },
        getStorage = { it.mining.darkMonolithTracker },
        trackerConfig = { config.perTrackerConfig },
    ) { drawDisplay(it) }

    // Todo: need chat pattern for rock the fish drop
    /**
     * REGEX-TEST: MONOLITH! You found a mysterious Dark Monolith and were rewarded 50,000 Coins!
     * REGEX-TEST: MONOLITH! You found a mysterious Dark Monolith and were rewarded 2,500 Coins and 1,000 ᠅ Mithril Powder!
     * REGEX-TEST: MONOLITH! You found a mysterious Dark Monolith and were rewarded 100 ᠅ Mithril Powder!
     * REGEX-TEST: MONOLITH! You found a mysterious Dark Monolith and were rewarded 3,000 ᠅ Mithril Powder!
     */
    private val dropPattern by patternGroup.pattern(
        "drop.chat.colorless",
        "MONOLITH! You.*and were rewarded ?(?:(?<coins>[\\d,]+) Coins ?)?(?:!|and )?(?:(?<powder>[\\d,]+) ᠅ Mithril Powder!)?",
    )

    internal data class DarkMonolithData(
        var foundEggVec: LorenzVec? = null,
        var lastFoundEggVec: LorenzVec? = null,
        var renderBox: AABB? = null,
    ) : Resettable

    internal val data = DarkMonolithData()
    private var knownEggs = emptySet<LorenzVec>()
    private val sightCheck = ThrottledRun(500.milliseconds, ::updateFoundEgg)

    init {
        RenderDisplayHelper(
            outsideInventory = true,
            inOwnInventory = true,
            condition = { config.tracker.get() },
            onlyOnIsland = IslandType.DWARVEN_MINES,
            onRender = {
                tracker.renderDisplay(config.trackerPosition)
            },
        )
    }

    @HandleEvent(onlyOnIsland = IslandType.DWARVEN_MINES)
    fun onChat(event: SkyHanniChatEvent.Allow) {
        dropPattern.matchMatcher(event.chatComponent) {
            data.reset()
            DelayedRun.runNextTickEnd { sightCheck.request() }
            groupOrNull("coins")?.let {
                tracker.addCoins(it.formatInt(), false)
            }
            groupOrNull("powder")?.let {
                tracker.addItem(mithrilPowderItem, it.formatInt(), false)
            }
            groupOrNull("fish")?.let {
                tracker.addItem(rockTheFishItem, 1, false)
            }
            tracker.modify {
                it.monolithsLooted++
            }
        }
    }

    @HandleEvent
    fun onIslandChange(event: IslandChangeEvent) {
        if (event.newIsland == IslandType.DWARVEN_MINES) {
            tracker.firstUpdate()
        }
    }

    @HandleEvent
    private fun onWorldChange() {
        data.reset()
        knownEggs = emptySet()
    }

    @HandleEvent
    private fun onConfigLoad() = with(config) {
        ConditionalUtils.onToggle(beacon.enabled, tracker, highlight.enabled, title.enabled) { sightCheck.request() }
    }

    @HandleEvent(onlyOnIsland = IslandType.DWARVEN_MINES)
    private fun onPlayerEyeMove() {
        if (knownEggs.isNotEmpty()) sightCheck.request()
    }

    @HandleEvent(onlyOnIsland = IslandType.DWARVEN_MINES)
    private fun onChunkLoad(event: ChunkLoadEvent) {
        val eggs = knownEggs.filter { it.getBlockAt() == DRAGON_EGG } + event.findBlocks { it.block == DRAGON_EGG }
        setKnownEggs(eggs.toSet())
    }

    @HandleEvent(onlyOnIsland = IslandType.DWARVEN_MINES)
    private fun onServerBlockChange(event: ServerBlockChangeEvent) {
        if (knownEggs.isEmpty() && event.newState.block != DRAGON_EGG) return
        DelayedRun.runNextTickEnd {
            val location = event.location
            setKnownEggs(if (location.getBlockAt() == DRAGON_EGG) knownEggs + location else knownEggs - location)
            sightCheck.request()
        }
    }

    private fun setKnownEggs(eggs: Set<LorenzVec>) {
        if (eggs == knownEggs) return
        knownEggs = eggs
        sightCheck.request()
    }

    private fun canSeeFaces(vec: LorenzVec): Boolean {
        val aabb = vec.floor().boundingToOffset(1.0, 1.0, 1.0)
        return LocationUtils.canSeeAnyFace(
            min = aabb.minBox(),
            max = aabb.maxBox(),
            stepCount = 4,
            ignoreFaces = listOf(Direction.DOWN).toTypedArray(),
        )
    }

    private fun updateFoundEgg() {
        if (!IslandType.DWARVEN_MINES.isInIsland() || !anyEnabled()) return
        val egg = knownEggs.firstOrNull { it.distanceToPlayer() <= 40 && canSeeFaces(it) }
        data.foundEggVec = egg
        data.checkTitle()
        data.renderBox = egg?.boundingToOffset(1.0, 1.0, 1.0)?.expandBlock() ?: return
    }

    private fun DarkMonolithData.checkTitle() {
        if (foundEggVec == null || foundEggVec == lastFoundEggVec) return
        lastFoundEggVec = foundEggVec
        val titleConfig = config.title
        if (!titleConfig.enabled.get()) return
        val titleText = titleConfig.text.takeIf { it.isNotEmpty() }
            ?: DarkMonolithConfig.DEFAULT_TITLE
        TitleManager.sendTitle(titleText, duration = 3.seconds)
        ChatUtils.notifyOrDisable(titleText, titleConfig::enabled)
    }

    private fun drawDisplay(data: Data): List<Searchable> = buildList {
        addSearchString("Dark Monolith Tracker")
        val profit = tracker.drawItems(data, { true }, this)
        add(Renderable.text("§7Monoliths looted: §d${data.monolithsLooted}").toSearchable())
        addAll(
            tracker.addTotalProfit(profit, data.monolithsLooted, "loot", data.getTotalUptime()),
        )
        tracker.addPriceFromButton(this)
    }

    @HandleEvent(onlyOnIsland = IslandType.DWARVEN_MINES)
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        event.tryHighlight()
        event.tryBeacon()
    }

    private fun SkyHanniRenderWorldEvent.tryBeacon() {
        if (!config.beacon.enabled.get()) return
        val foundVec = data.foundEggVec ?: return
        with(WorldRenderUtils) {
            renderBeaconBeam(foundVec, config.beacon.color.toColor())
        }
    }

    private fun SkyHanniRenderWorldEvent.tryHighlight() {
        if (!config.highlight.enabled.get()) return
        val axis = data.renderBox ?: return
        with(WorldRenderUtils) {
            drawFilledBoundingBox(axis, config.highlight.color.toColor())
        }
    }

    @HandleEvent
    fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Dark Monolith")
        event.addIrrelevant {
            add("knownEggs: ${knownEggs.size}")
            add("knownEggs can be seen: ${knownEggs.count(::canSeeFaces)}")
            add("foundEggVec: ${data.foundEggVec}")
            add("lastFoundEggVec: ${data.lastFoundEggVec}")
            add("renderBox: ${data.renderBox}")
        }
    }

    private fun anyEnabled() = with(config) {
        beacon.enabled.get() || tracker.get() || highlight.enabled.get() || title.enabled.get()
    }
}
