package at.hannibal2.skyhanni.features.mining

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.features.mining.GemstoneMoneyPerHourConfig
import at.hannibal2.skyhanni.data.IslandTypeTag
import at.hannibal2.skyhanni.events.SackChangeEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getNpcPrice
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemUtils.readableInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.Stopwatch
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.inPartialSeconds
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.addRenderableButton
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import kotlin.math.pow
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GemstoneMoneyPerHour {

    /**
     * REGEX-TEST: §d§lPRISTINE! §r§fYou found §r§a☘ Flawed Jade Gemstone §r§8x20§r§f!
     * REGEX-TEST: §d§lPRISTINE! §r§fYou found §r§a❈ Flawed Amethyst Gemstone §r§8x16§r§f!
     */
    private val pristineMessagePattern by RepoPattern.pattern(
        "mining.pristine",
        "§d§lPRISTINE! §r§fYou found §r§a. Flawed (?<gemstone>\\w+) Gemstone §r§8x(?<amount>\\d+)§r§f!",
    )

    /**
     * REGEX-TEST: rough jade gem
     */
    private val roughGemstoneNamePattern by RepoPattern.pattern(
        "mining.roughgemstone",
        "rough (?<gemstone>\\w+) gem",
    )

    private val config get() = SkyHanniMod.feature.mining.gemstoneMoneyPerHour

    private var gemstoneName = ""
    private var gemstonePrice = 0
    private var buttons = emptyList<Renderable>()
    private var start = SimpleTimeMark.farPast()
    private var lastMined = SimpleTimeMark.farPast()
    private var coins = 0
    private var lastGemstone: String = ""
    private var useNextSackChange = false
    private val uptime = Stopwatch()

    @HandleEvent(onlyOnSkyblock = true)
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        pristineMessagePattern.matchMatcher(event.message) {
            if (start.isFarPast()) start = SimpleTimeMark.now()
            uptime.start()
            useNextSackChange = true
            val mined = SimpleTimeMark.now()
            lastMined = mined
            DelayedRun.runDelayed(config.timeoutTime.toInt().seconds) { if (lastMined == mined) onTimeout() }
            val gemstone = group("gemstone")
            lastGemstone = gemstone
            updateGemstone()
            val configGemstonePrice = getPrice(convertToInternalName(lastGemstone))
            val delta = group("amount").toDouble() * getFraction(2) * configGemstonePrice
            coins += delta.toInt()
        }
    }

    @HandleEvent
    fun onSackChange(event: SackChangeEvent) {
        if (!isEnabled() || !useNextSackChange) return
        useNextSackChange = false

        for (change in event.sackChanges) {
            if (change.delta < 0) continue

            roughGemstoneNamePattern.matchMatcher(change.internalName.readableInternalName) {
                val gemstone = group("gemstone")
                val configGemstonePrice = getPrice(convertToInternalName(gemstone))
                val delta = change.delta.toDouble() * getFraction(1) * configGemstonePrice
                coins += delta.toInt()
            }
        }
    }

    private fun convertToInternalName(name: String): NeuInternalName {
        return "${config.gemstoneType.displayName}_${name}_GEM".toInternalName()
    }

    private fun getPrice(gemstone: NeuInternalName): Double {
        return if (config.forceNPC) gemstone.getNpcPrice()
        else maxOf(gemstone.getNpcPrice(), gemstone.getPrice())
    }

    // Finds number of gemstones needed to craft config.gemstoneType from type
    private fun getFraction(type: Int): Double {
        return (80.0).pow(type - toNum(config.gemstoneType))
    }

    private fun toNum(type: GemstoneMoneyPerHourConfig.GemstoneType): Int {
        return when (type) {
            GemstoneMoneyPerHourConfig.GemstoneType.ROUGH -> 1
            GemstoneMoneyPerHourConfig.GemstoneType.FLAWED -> 2
            GemstoneMoneyPerHourConfig.GemstoneType.FINE -> 3
            GemstoneMoneyPerHourConfig.GemstoneType.FLAWLESS -> 4
        }
    }

    @HandleEvent
    private fun onConfigLoad() = refresh()

    @HandleEvent
    private fun onInventoryClose() = DelayedRun.runOrNextTick(::refresh)

    @HandleEvent
    private fun onItemPricesUpdate() = updateGemstone()

    private fun refresh() {
        updateGemstone()
        buttons = createButtons()
    }

    private fun updateGemstone() {
        if (lastGemstone.isEmpty()) return
        val internalName = convertToInternalName(lastGemstone)
        gemstoneName = internalName.repoItemName.removeSuffix(" Gemstone")
        gemstonePrice = getPrice(internalName).toInt()
    }

    private fun createDisplay(): List<Renderable> = buildList {
        if (start.isFarPast()) return@buildList
        if (lastGemstone.isEmpty()) return@buildList
        val duration = uptime.getDuration()
        val moneyPerHour = coins / maxOf(duration.inPartialSeconds, 1.0) * 3600
        val pausedText = if (uptime.isPaused()) " §c(PAUSED)"
        else ""

        addString("§d§lGemstone Money per Hour")
        addString("§aSelling $gemstoneName §afor §6${gemstonePrice.shortFormat()} §aeach")
        addString("§aCoins/hr: §6${moneyPerHour.toInt().shortFormat()}")
        addString("§aCoins made: §6${coins.shortFormat()}")
        addString("§aUptime: §b${duration.format()}$pausedText")
        if (InventoryUtils.inAnyInventory()) addAll(buttons)
    }

    private fun createButtons(): List<Renderable> = buildList {
        addRenderableButton<GemstoneMoneyPerHourConfig.GemstoneType>(
            label = "Gemstone Type",
            current = config.gemstoneType,
            getName = { it.displayName },
            onChange = {
                config.gemstoneType = it
                refresh()
            },
        )

        addRenderableButton(
            label = "Use NPC Price",
            config = config::forceNPC,
            enabled = "Use NPC Price",
            disabled = "Use bazaar Price",
            onChange = ::refresh,
        )

        addRenderableButton(
            label = "Pause Tracker when not mining",
            config = config::shouldPause,
            enabled = "Pause when not mining",
            disabled = "Reset when not mining",
            onChange = ::refresh,
        )
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onGuiRenderTop() {
        if (!isEnabled()) return
        val display = createDisplay()
        if (display.isNotEmpty()) {
            config.position.renderRenderables(
                display,
                extraSpace = 2,
                posLabel = "Gemstone Money per Hour Display",
            )
        }
    }

    private fun onTimeout() {
        if (config.shouldPause) uptime.pause() else reset()
    }

    @HandleEvent
    fun onIslandJoin() {
        if (!uptime.isPaused()) return
        if (!isEnabled() || !IslandTypeTag.MINING.isInIsland()) reset()
    }

    private fun reset() {
        start = SimpleTimeMark.farPast()
        lastMined = SimpleTimeMark.farPast()
        uptime.reset()
        coins = 0
        lastGemstone = ""
    }

    @HandleEvent
    fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shresetgemstone") {
            description = "Resets the gemstone money per hour display."
            category = CommandCategory.USERS_RESET
            simpleCallback {
                reset()
                ChatUtils.chat("Reset gemstone money per hour display!")
            }
        }
    }

    private fun isEnabled() = config.enabled
}
