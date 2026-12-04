package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.fishing.trophyfishing.GoldenFishTimerConfig
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.update.EntityEquipmentUpdateEvent
import at.hannibal2.skyhanni.events.fishing.FishingBobberCastEvent
import at.hannibal2.skyhanni.events.fishing.TrophyFishCaughtEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.fishing.FishingApi
import at.hannibal2.skyhanni.features.fishing.FishingApi.isLavaRod
import at.hannibal2.skyhanni.features.inventory.attribute.AttributeShardsData
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.EntityUtils.wearingSkullTexture
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NumberUtil.formatPercentage
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.ServerTimeMark
import at.hannibal2.skyhanni.utils.ServerTimeMark.Companion.fromServerNow
import at.hannibal2.skyhanni.utils.SkullTextureHolder
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addHorizontalSpacer
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.exactLocation
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.StringRenderable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GoldenFishTimer {

    private val config get() = SkyHanniMod.feature.fishing.trophyFishing.goldenFishTimer

    private val patternGroup = RepoPattern.group("fishing.goldenfish")

    /**
     * REGEX-TEST: You spot a Golden Fish surface from beneath the lava!
     */
    private val spawnPattern by patternGroup.pattern(
        "spawn.colorless",
        "You spot a Golden Fish surface from beneath the lava!",
    )

    /**
     * REGEX-TEST: The Golden Fish escapes your hook but looks weakened.
     */
    private val interactPattern by patternGroup.pattern(
        "interact.colorless",
        "The Golden Fish escapes your hook but looks weakened\\.",
    )

    /**
     * REGEX-TEST: The Golden Fish is weak!
     */
    private val weakPattern by patternGroup.pattern(
        "weak.colorless",
        "The Golden Fish is weak!",
    )

    /**
     * REGEX-TEST: The Golden Fish swims back beneath the lava...
     */
    private val despawnPattern by patternGroup.pattern(
        "despawn.colorless",
        "The Golden Fish swims back beneath the lava\\.{3}",
    )

    private const val GOLDFIN_SHARD_ID = "SHARD_GOLDFIN"
    private const val MAX_INTERACTIONS = 3
    private val DESPAWN_TIME = 1.minutes
    private val DESPAWN_GRACE = 10.seconds
    private val MAX_ROD_TIME = 3.minutes

    private val GOLDEN_FISH_SKULL_TEXTURE by SkullTextureHolder.texture("GOLDEN_FISH")
    private val goldenFishSkullItem = ItemUtils.repoSkullProvider(
        displayName = "§6Golden Fish",
        uuid = "b7fdbe67-cd00-4683-b9fa-9e3e17738254",
        repoSkullId = "GOLDEN_FISH",
    )
    private val weakColor = LorenzColor.GREEN.toColor().addAlpha(100)

    private class ActiveFish(var entity: ArmorStand?) {
        var interactions = 0
        var despawnTime = DESPAWN_TIME.fromServerNow()

        val isWeak get() = interactions >= MAX_INTERACTIONS
    }

    private enum class BobberPhase { SINKING, RISING, SETTLED }

    private var activeFish: ActiveFish? = null
    private var lastSeenEntity: ArmorStand? = null
    private var lastGoldenFishTime = ServerTimeMark.farPast()

    private var bobberPhase = BobberPhase.SINKING
    private var lastRodThrowTime = ServerTimeMark.farPast()
    private var timePossibleSpawnBase = ServerTimeMark.farFuture()
    private var hasWarnedRod = false
    private var hasLavaRodInInventory = false

    private var display: Renderable? = null

    private val goldBaitLevel get() = AttributeShardsData.getActiveLevel(GOLDFIN_SHARD_ID)
    private val minimumSpawnTime get() = 8.minutes - (30.seconds * goldBaitLevel)
    private val maximumSpawnTime get() = 12.minutes - (30.seconds * goldBaitLevel)
    private val timePossibleSpawn get() = timePossibleSpawnBase + minimumSpawnTime

    private val isFishing get() = FishingApi.isFishing() || lastRodThrowTime.passedSince() < MAX_ROD_TIME

    @HandleEvent
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        val message = event.cleanMessage
        when {
            spawnPattern.matches(message) -> startFish()
            interactPattern.matches(message) -> (activeFish ?: startFish()).registerInteraction()
            weakPattern.matches(message) -> (activeFish ?: startFish()).registerInteraction(MAX_INTERACTIONS)
            despawnPattern.matches(message) -> endFish()
        }
    }

    @HandleEvent
    private fun onTrophyFishCaught(event: TrophyFishCaughtEvent<TrophyFishType.GoldenFish>) = endFish()

    @HandleEvent
    private fun onEntityEquipmentUpdate(event: EntityEquipmentUpdateEvent<ArmorStand>) {
        if (!isEnabled() || !event.isHead) return
        val entity = event.entity
        if (!entity.wearingSkullTexture(GOLDEN_FISH_SKULL_TEXTURE)) return
        lastSeenEntity = entity
        activeFish?.takeIf { it.entity == null }?.attach(entity)
    }

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<ArmorStand>) {
        val entity = event.entity
        if (lastSeenEntity == entity) lastSeenEntity = null
        val fish = activeFish?.takeIf { it.entity == entity } ?: return
        RenderLivingEntityHelper.removeEntityColor(entity)
        fish.entity = null
    }

    private fun startFish(): ActiveFish = ActiveFish(entity = null).also { fish ->
        endFish()
        activeFish = fish
        lastGoldenFishTime = ServerTimeMark.now()
        lastSeenEntity?.takeIf { it.isAlive }?.let { fish.attach(it) }
        ChatUtils.debug("Found Golden Fish!")
        updateDisplay()
    }

    private fun endFish() {
        val fish = activeFish ?: return
        fish.entity?.let { RenderLivingEntityHelper.removeEntityColor(it) }
        activeFish = null
        lastSeenEntity = null
        timePossibleSpawnBase = ServerTimeMark.now()
        updateDisplay()
    }

    private fun ActiveFish.attach(newEntity: ArmorStand) {
        entity = newEntity
        if (isWeak) highlight()
    }

    private fun ActiveFish.registerInteraction(newInteractions: Int = interactions + 1) {
        interactions = newInteractions.coerceAtMost(MAX_INTERACTIONS)
        despawnTime = DESPAWN_TIME.fromServerNow()
        if (isWeak) highlight()
        updateDisplay()
    }

    private fun ActiveFish.highlight() {
        val entity = entity ?: return
        RenderLivingEntityHelper.setEntityColor(entity, weakColor) { config.highlight }
    }

    @HandleEvent
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isActive() || !config.nametag) return
        val fish = activeFish ?: return
        val entity = fish.entity ?: return

        val location = event.exactLocation(entity).add(y = 2.5)
        if (location.distanceToPlayer() > 20) return
        event.drawString(location.add(y = 0.5), "§b${(fish.despawnTime + 1.seconds).timeUntil().format()}", false)
        if (fish.isWeak) event.drawString(location.add(y = 0.25), "§cPULL", false)
        event.drawString(location, "§6Golden Fish §a(${fish.interactions}/$MAX_INTERACTIONS)", false)
    }

    @HandleEvent
    private fun onGuiRenderOverlay() {
        if (!isActive()) return
        display?.let {
            config.position.renderRenderable(it, posLabel = "Golden Fish Timer")
        }
    }

    private fun updateDisplay() {
        display = when (config.displayDesign) {
            GoldenFishTimerConfig.DesignFormat.COMPACT -> buildCompactDisplay()
            GoldenFishTimerConfig.DesignFormat.DETAILED -> buildDisplay(icon = false)
            GoldenFishTimerConfig.DesignFormat.DETAILED_WITH_ICON -> buildDisplay(icon = true)
            GoldenFishTimerConfig.DesignFormat.OFF -> null
        }
    }

    private fun buildCompactDisplay(): Renderable = Renderable.horizontal {
        add(Renderable.item(goldenFishSkullItem))
        addHorizontalSpacer()
        val fish = activeFish
        addString(
            when {
                fish != null -> "§aSpawned! ${fish.formattedTimeUntilDespawn()}"
                timePossibleSpawn.isFarFuture() -> "§cCast rod to start!"
                timePossibleSpawn.isInFuture() -> formattedTimeUntilSpawn()
                else -> "§a${formattedTimeSinceAvailable()} §7(${formattedChance()}§7)"
            },
        )
    }

    private fun buildDisplay(icon: Boolean): Renderable = Renderable.horizontal {
        if (icon) {
            add(
                Renderable.item(goldenFishSkullItem) {
                    scale = 2.5
                    verticalAlign = RenderUtils.VerticalAlignment.CENTER
                },
            )
        }
        val text = buildList {
            add("§6§lGolden Fish Timer")
            activeFish?.let { addAll(it.activeLines()) } ?: addAll(waitingLines())
        }
        add(
            Renderable.vertical(
                text.map(StringRenderable::from),
                spacing = 1,
                verticalAlign = RenderUtils.VerticalAlignment.CENTER,
            ),
        )
    }

    private fun ActiveFish.activeLines(): List<String> = listOf(
        "§7Interactions: §b$interactions/$MAX_INTERACTIONS",
        formattedTimeUntilDespawn(),
    )

    private fun waitingLines(): List<String> = buildList {
        val lastFish = lastGoldenFishTime.takeIfInitialized()?.let { "§b${it.passedSince().formatTime()}" }
        add("§7Last Golden Fish: ${lastFish ?: "§cNone this session"}")

        val lastThrow = lastRodThrowTime.takeIfInitialized()?.let {
            "§b${it.passedSince().formatTime()} §3(${(it + MAX_ROD_TIME + 1.seconds).timeUntil().formatTime()})"
        }
        add("§7Last Rod Throw: ${lastThrow ?: "§cNone yet"}")

        when {
            timePossibleSpawn.isFarFuture() -> add("§7Can spawn in: §cUnknown")
            timePossibleSpawn.isInFuture() -> add(formattedTimeUntilSpawn())
            else -> {
                add(formattedTimeSinceAvailable())
                add("§7Chance: ${formattedChance()}")
            }
        }
    }

    private fun ActiveFish.formattedTimeUntilDespawn(): String =
        "§7Despawns in: §b${(despawnTime + 1.seconds).timeUntil().formatTime()}"

    private fun formattedTimeUntilSpawn(): String =
        "§7Can spawn in: §b${(timePossibleSpawn + 1.seconds).timeUntil().formatTime()}"

    private fun formattedTimeSinceAvailable(): String =
        "§7Can spawn since: §b${timePossibleSpawn.passedSince().formatTime()}"

    private fun formattedChance(): String {
        val diff = maximumSpawnTime - minimumSpawnTime
        val chance = timePossibleSpawn.passedSince().inWholeSeconds.toDouble() / diff.inWholeSeconds
        return "§b${chance.coerceAtMost(1.0).formatPercentage()}"
    }

    @HandleEvent
    private fun onSecondPassed() {
        if (!isEnabled()) return
        hasLavaRodInInventory = InventoryUtils.containsInLowerInventoryInternalName { it.isLavaRod() }
        if (activeFish?.let { it.despawnTime.passedSince() > DESPAWN_GRACE } == true) endFish()

        if (!isActive()) return

        if (lastRodThrowTime.passedSince() > MAX_ROD_TIME) {
            timePossibleSpawnBase = ServerTimeMark.farFuture()
            lastRodThrowTime = ServerTimeMark.farPast()
        }
        if (!lastRodThrowTime.isFarPast() && (lastRodThrowTime + MAX_ROD_TIME).timeUntil() < config.throwRodWarningTime.seconds) {
            rodWarning()
        }

        updateDisplay()
    }

    private fun rodWarning() {
        if (!config.throwRodWarning || hasWarnedRod) return
        hasWarnedRod = true
        TitleManager.sendTitle("§cThrow your rod!")
        SoundUtils.repeatSound(100, 10, SoundUtils.plingSound)
    }

    @HandleEvent
    private fun onTick() {
        if (!isActive()) return
        // This makes it only count as the rod being throw into lava if the rod goes down, up, and down again.
        // Not confirmed that this is correct, but it's the best solution found.
        val bobber = FishingApi.bobber ?: return
        if (!bobber.isInLava || bobber.tickCount < 5) return
        val verticalMovement = bobber.deltaMovement.y
        when {
            verticalMovement > 0 && bobberPhase == BobberPhase.SINKING -> bobberPhase = BobberPhase.RISING
            verticalMovement < 0 && bobberPhase == BobberPhase.RISING -> {
                bobberPhase = BobberPhase.SETTLED
                hasWarnedRod = false
                lastRodThrowTime = ServerTimeMark.now()
                if (timePossibleSpawnBase.isFarFuture()) timePossibleSpawnBase = ServerTimeMark.now()
            }
        }
    }

    @HandleEvent(FishingBobberCastEvent::class)
    private fun onBobberCast() {
        if (!isActive()) return
        bobberPhase = BobberPhase.SINKING
    }

    @HandleEvent
    private fun onWorldChange() {
        endFish()
        lastSeenEntity = null
        lastGoldenFishTime = ServerTimeMark.farPast()
        lastRodThrowTime = ServerTimeMark.farPast()
        timePossibleSpawnBase = ServerTimeMark.farFuture()
        display = null
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(
            97,
            "fishing.trophyFishing.goldenFishTimer.showHead",
            "fishing.trophyFishing.goldenFishTimer.displayDesign",
        ) {
            ConfigUtils.migrateBooleanToEnum(
                it, GoldenFishTimerConfig.DesignFormat.DETAILED_WITH_ICON, GoldenFishTimerConfig.DesignFormat.DETAILED,
            )
        }
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Golden Fish Timer")
        if (!isEnabled()) {
            event.addIrrelevant("Not Enabled")
            return
        }
        event.addIrrelevant {
            add("lastGoldenFishTime: ${lastGoldenFishTime.passedSince().format()}")
            add("lastRodThrowTime: ${lastRodThrowTime.passedSince().format()}")
            add("timePossibleSpawn: ${timePossibleSpawn.timeUntil().format()}")
            add("goldBaitLevel: $goldBaitLevel")
            add("bobberPhase: $bobberPhase")
            add("hasWarnedRod: $hasWarnedRod")
            add("hasLavaRodInInventory: $hasLavaRodInInventory")
            add("lastSeenEntity: $lastSeenEntity")
            add("activeFish: ${activeFish != null}")
            activeFish?.let {
                add("  entity: ${it.entity}")
                add("  interactions: ${it.interactions}")
                add("  despawnTime: ${it.despawnTime.timeUntil().format()}")
            }
        }
    }

    private fun Duration.formatTime(): String {
        val duration = this.inWholeSeconds.seconds // workaround to not show milliseconds under 1s
        return duration.format(showMilliSeconds = false, showSmallerUnits = true)
    }

    private fun isEnabled() = config.enabled && (IslandType.CRIMSON_ISLE.isInIsland() || SkyBlockUtils.isStrandedProfile)
    private fun isActive() = isEnabled() && isFishing && hasLavaRodInInventory
}
