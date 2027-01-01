package at.hannibal2.skyhanni.features.rift.area.mountaintop

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.rift.area.mountaintop.SunGeckoConfig
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.mob.Mob
import at.hannibal2.skyhanni.events.ActionBarUpdateEvent
import at.hannibal2.skyhanni.events.DataWatcherUpdatedEvent
import at.hannibal2.skyhanni.events.InventoryUpdatedEvent
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.ScoreboardUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.entity.update.EntityMaxHealthUpdateEvent
import at.hannibal2.skyhanni.events.skyblock.ScoreboardAreaChangeEvent
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.RegexUtils.findMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.TimeUtils
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.ColoredBlockCompat
import at.hannibal2.skyhanni.utils.compat.ColoredBlockCompat.Companion.isStainedGlass
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.LivingEntity
import java.awt.Color
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object SunGeckoHelper {
    private val config: SunGeckoConfig get() = SkyHanniMod.feature.rift.area.mountaintop.sunGecko

    private var healthDisplay = emptyList<Renderable>()
    private var modifierDisplay = emptyList<Renderable>()
    private var hasComboManiaTalisman = false
    private val modifiers: MutableSet<Modifiers> = mutableSetOf()
    private val patternGroup = RepoPattern.group("rift.area.mountaintop.sun-gecko")

    /**
     * REGEX-TEST: §a[⬛⬛⬛⬜§c⬜ §e§lx2 §c⬜⬜⬜⬜⬜]
     * REGEX-TEST: §c[⬜⬜⬜⬜⬜ §e§lx1 §c⬜⬜⬜⬜⬜]
     * REGEX-TEST: §a[⬛⬛⬛⬛§c⬛ §e§lx1 §c⬛⬜⬜⬜⬜]
     * REGEX-TEST: §a[⬛⬛⬛⬛⬛ §e§lx1 §a⬛§c⬛⬛⬜⬜]
     * REGEX-TEST: §a[⬛⬛⬛⬛⬛ §e§lx1 §c§c⬛⬛⬜⬜⬜]
     * REGEX-TEST: §a[⬛⬛⬛§c⬛⬛ §e§lx2 §c⬛⬛⬛⬜⬜]
     */
    private val sunGeckoActionBar by patternGroup.pattern(
        "actionbar",
        "(?<firstHalf>§[ac]\\[.*) §e§lx(?<combo>\\d+) (?<secondHalf>§[ac].*)]",
    )

    /**
     * REGEX-TEST: §f                           §r§c§lACTIVE MODIFIERS!
     * REGEX-TEST: §f                           §r§c§lACTIVE MODIFIERS!
     * REGEX-TEST: §f                           §r§c§lACTIVE MODIFIERS!
     * REGEX-TEST: §f                           §r§c§lACTIVE MODIFIERS!
     * REGEX-TEST: §f                           §r§c§lACTIVE MODIFIERS!
     * WRAPPED-REGEX-TEST: "                           §r§c§lACTIVE MODIFIERS!"
     */
    private val sunGeckoActiveModifiers by patternGroup.pattern(
        "modifiers",
        "(?:§.)* {27}§r§c§lACTIVE MODIFIERS!",
    )

    private val sunGeckoChatLine by patternGroup.pattern(
        "chatline",
        "§6§l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬",
    )

    private val COMBO_MANIA_TALISMAN = "COMBO_MANIA_TALISMAN".toInternalName()

    private var healthLeft = 250
    private var totalHealth = 250
    private var actionBarFormatted: String = ""
    private var onFirstPhase = true
    private var timeSliceDuration = Duration.ZERO
    private var timeSinceLastHit = SimpleTimeMark.farPast()
    private var combo = 1
    private var scanningChat = false
    private var inTimeChamber = false
    private var currentBoss: Mob? = null

    private fun reset() {
        healthLeft = 250
        totalHealth = 250
        actionBarFormatted = ""
        onFirstPhase = true
        timeSliceDuration = Duration.ZERO
        timeSinceLastHit = SimpleTimeMark.farPast()
        combo = 1
        inTimeChamber = false
        currentBoss = null
    }

    private fun updateDisplay() {
        healthDisplay = createHealthDisplay()
        modifierDisplay = buildList {
            addString("§6Modifiers:")
            if (modifiers.isEmpty()) addString("§eNone")
            modifiers.forEach { addString("§e${it.formattedName}") }
        }
    }

    private fun createHealthDisplay(): List<Renderable> = buildList {
        var displayHealthLeft = healthLeft
        var displayTotalHealth = totalHealth
        if (Modifiers.REVIVAL in modifiers) {
            if (onFirstPhase) displayHealthLeft += totalHealth
            displayTotalHealth *= 2
        }

        var healthColor = "§a"
        if (displayHealthLeft <= displayTotalHealth / 2) {
            healthColor = "§e"
        }

        val health = "$healthColor$displayHealthLeft§f/§a$displayTotalHealth§c❤"
        addString("§eSun Gecko $health")
        addString("$actionBarFormatted §e§lCombo: x$combo")
    }

    private fun createComboTimer(): Renderable {
        // this is just a total guess, but it looks right enough
        // I think its inconsistent because of how often the action bar updates
        var expiryTime = 4.seconds + 700.milliseconds
        if (hasComboManiaTalisman) {
            expiryTime += 500.milliseconds
        }
        if (modifiers.contains(Modifiers.COLLECTIVE)) {
            expiryTime += (modifiers.size * 200).milliseconds
        }
        val timeLeft = timeSinceLastHit + expiryTime
        val isFull = timeLeft.isInPast() || timeLeft.timeUntil() > expiryTime - 800.milliseconds
        val formattedTimeLeft = if (isFull) expiryTime.format() else timeLeft.timeUntil().format(showMilliSeconds = true)
        return Renderable.text("§aCombo Timer: $formattedTimeLeft/${expiryTime.format()}")
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onMobSpawn(event: MobEvent.Spawn) {
        val mob = event.mob
        val name = mob.name
        if (!name.contains("Sun Gecko")) return
        // TODO config options for colors
        if (name.contains("?")) {
            if (config.highlightFakeBoss) {
                mob.highlight(Color.RED.addAlpha(80))
            }
        } else {
            if (config.highlightRealBoss) {
                mob.highlight(Color.GREEN.addAlpha(80))
            }
            if (currentBoss == null) {
                currentBoss = mob
            } else {
                if (currentBoss?.baseEntity?.isAlive == false ||
                    (currentBoss?.health?.toInt() ?: 0) < 20
                ) {
                    currentBoss = mob
                }
            }
            sampleBoss()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onDataWatcherUpdate(event: DataWatcherUpdatedEvent<LivingEntity>) {
        if (event.entity == currentBoss?.baseEntity) sampleBoss()
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onEntityMaxHealthUpdate(event: EntityMaxHealthUpdateEvent) {
        if (event.entity == currentBoss?.baseEntity) sampleBoss()
    }

    private fun sampleBoss() {
        if (!isEnabled() || !inTimeChamber) return
        if (currentBoss?.baseEntity?.isAlive == false) {
            currentBoss = null
        }

        val boss = currentBoss ?: return

        val health = boss.health.toInt()
        if (health > healthLeft) {
            onFirstPhase = false
            modifiers.add(Modifiers.REVIVAL)
        }
        healthLeft = health
        totalHealth = boss.maxHealth
        updateDisplay()
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onGuiRenderOverlay() {
        if (!isEnabled() || !inTimeChamber) return

        val display = healthDisplay + createComboTimer() + if (config.showModifiers) modifierDisplay else emptyList()
        config.position.renderRenderables(display, 0, "Sun Gecko Helper")
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onOwnInventoryChange() {
        hasComboManiaTalisman = InventoryUtils.isItemInInventory(COMBO_MANIA_TALISMAN)
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onInventoryUpdated(event: InventoryUpdatedEvent) {
        if (!isEnabled()) return
        if (event.inventoryName != "Modifiers") return
        modifiers.clear()

        for (modifier in Modifiers.entries) {
            val slot = modifier.slot
            val stack = event.inventoryItems[slot] ?: continue
            if (!stack.isStainedGlass(ColoredBlockCompat.LIME)) continue
            modifiers.add(modifier)
        }
        updateDisplay()
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onActionBar(event: ActionBarUpdateEvent) {
        if (!isEnabled()) return
        sunGeckoActionBar.findMatcher(event.actionBar) {
            val firstHalf = group("firstHalf")
            val secondHalf = group("secondHalf")
            combo = group("combo")?.toIntOrNull() ?: 1

            val firstHalfFull = firstHalf.count { it == '⬛' }
            val secondHalfFull = secondHalf.count { it == '⬛' }
            var comboHitCount = firstHalfFull + secondHalfFull
            var totalHits = 10

            if (!group().contains("§c")) {
                timeSinceLastHit = SimpleTimeMark.now()
            }

            if (Modifiers.CULMINATION in modifiers) {
                totalHits -= 1
            }
            if (Modifiers.TIME_SLICED in modifiers) {
                if (timeSliceDuration.inWholeSeconds > 150) {
                    totalHits -= 1
                }
            }

            if (comboHitCount == 9 && totalHits == 8) {

                // This is a hypixel bug
                // It goes from 8/8 to 9/8 to 2/8
                // The combo does not go up at 9/8
                // So, I guess the overlay is wrong but whatever
                comboHitCount = 1
            }
            actionBarFormatted = "§a$comboHitCount/$totalHits"
            updateDisplay()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onScoreboardUpdate(event: ScoreboardUpdateEvent) {
        if (!isEnabled()) return
        for (line in event.new) {
            if (line.startsWith(" Big damage in: §d")) {
                modifiers.add(Modifiers.TIME_SLICED)
                timeSliceDuration = TimeUtils.getDuration(line.replace(" Big damage in: §d", ""))
                updateDisplay()
            }
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        if (sunGeckoActiveModifiers.matches(event.message)) {
            scanningChat = true
            modifiers.clear()
        } else if (sunGeckoChatLine.matches(event.message)) {
            scanningChat = false
        }

        if (scanningChat) {
            for (modifier in Modifiers.entries) {
                if (event.message.contains(modifier.formattedName)) {
                    modifiers.add(modifier)
                }
            }
            updateDisplay()
        }
    }

    // Do not use GraphAreaChangeEvent here, Time Chamber has multiple locations
    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onScoreboardAreaChange(event: ScoreboardAreaChangeEvent) {
        if (!isEnabled()) return
        reset()
        inTimeChamber = event.area == "Time Chamber"
        updateDisplay()
    }

    private fun isEnabled() = config.enabled && RiftApi.inMountainTop()

    private enum class Modifiers(val slot: Int, val formattedName: String) {
        REVIVAL(19, "Revival"), // spawns a second dude
        COMBO_MANIC(20, "Combo Manic"),
        TIME_SLICED(21, "Time Sliced"), // reduces combo lvl up by 1 for 30 seconds only
        BUFFANTICS(22, "Buffantics"),
        COLLECTIVE(23, "Collective"), // increase time for combo by 0.2 per modifier
        BRAND_NEW_DANCE(24, "Brand New Dance"),
        CULMINATION(25, "Culmination"), // reduces combo lvl up by 1
    }
}
