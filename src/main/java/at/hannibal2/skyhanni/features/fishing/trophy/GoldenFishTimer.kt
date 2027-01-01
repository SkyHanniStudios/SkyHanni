package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.fishing.trophyfishing.GoldenFishTimerConfig
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.entity.update.EntityMaxHealthUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.fishing.FishingApi
import at.hannibal2.skyhanni.features.fishing.FishingApi.isLavaRod
import at.hannibal2.skyhanni.features.inventory.attribute.AttributeShardsData
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EntityUtils.wearingSkullTexture
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NumberUtil.formatPercentage
import at.hannibal2.skyhanni.utils.RecalculatingValue
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.ServerTimeMark
import at.hannibal2.skyhanni.utils.ServerTimeMark.Companion.fromServerNow
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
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
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GoldenFishTimer {

    private val config get() = SkyHanniMod.feature.fishing.trophyFishing.goldenFishTimer

    private val patternGroup = RepoPattern.group("fishing.goldenfish")

    /**
     * REGEX-TEST: §9You spot a §r§6Golden Fish §r§9surface from beneath the lava!
     */
    private val spawnPattern by patternGroup.pattern(
        "spawn",
        "§9You spot a §r§6Golden Fish §r§9surface from beneath the lava!",
    )

    /**
     * REGEX-TEST: §9The §r§6Golden Fish §r§9escapes your hook but looks weakened.
     */
    private val interactPattern by patternGroup.pattern(
        "interact",
        "§9The §r§6Golden Fish §r§9escapes your hook but looks weakened\\.",
    )

    /**
     * REGEX-TEST: §9The §r§6Golden Fish §r§9is weak!
     */
    private val weakPattern by patternGroup.pattern(
        "weak",
        "§9The §r§6Golden Fish §r§9is weak!",
    )

    /**
     * REGEX-TEST: §9The §r§6Golden Fish §r§9swims back beneath the lava...
     */
    private val despawnPattern by patternGroup.pattern(
        "despawn",
        "§9The §r§6Golden Fish §r§9swims back beneath the lava\\.\\.\\.",
    )

    private const val GOLDFIN_SHARD_ID = "SHARD_GOLDFIN"
    private const val MAX_INTERACTIONS = 3
    private val TIMEOUT = 10.seconds
    private val DESPAWN_TIME = 1.minutes
    private val MAX_ROD_TIME = 3.minutes

    private val goldBaitLevel get() = AttributeShardsData.getActiveLevel(GOLDFIN_SHARD_ID)
    private val minimumSpawnTime get() = 8.minutes - (30.seconds * goldBaitLevel)
    private val maximumSpawnTime get() = 12.minutes - (30.seconds * goldBaitLevel)

    private var lastFishEntity = SimpleTimeMark.farPast()
    private var lastChatMessage = SimpleTimeMark.farPast()

    private var lastGoldenFishTime = ServerTimeMark.farPast()

    private var lastRodThrowTime = ServerTimeMark.farPast()
    private var goldenFishDespawnTimer = ServerTimeMark.farFuture()
    private var timePossibleSpawnBase = ServerTimeMark.farFuture()
    private val timePossibleSpawn by RecalculatingValue(1.seconds) {
        timePossibleSpawnBase + minimumSpawnTime
    }

    private val isFishing get() = FishingApi.isFishing() || lastRodThrowTime.passedSince() < MAX_ROD_TIME
    private var hasLavaRodInInventory = false
    private val rodThrowTask = ScheduledTask("golden fish rod throw") { checkRodThrow() }

    private fun checkGoldenFish(entity: ArmorStand) {
        if (!entity.wearingSkullTexture(GOLDEN_FISH_SKULL_TEXTURE)) return
        possibleGoldenFishEntity = entity
        lastFishEntity = SimpleTimeMark.now()
        handle()
    }

    private val GOLDEN_FISH_SKULL_TEXTURE by SkullTextureHolder.texture("GOLDEN_FISH")
    private val goldenFishSkullItem = ItemUtils.repoSkullProvider(
        displayName = "§6Golden Fish",
        uuid = "b7fdbe67-cd00-4683-b9fa-9e3e17738254",
        repoSkullId = "GOLDEN_FISH",
    )
    private var interactions = 0
    private var goingDownInit = true
    private var goingDownPost = false
    private var hasWarnedRod = false

    private var possibleGoldenFishEntity: LivingEntity? = null
    private var confirmedGoldenFishEntity: LivingEntity? = null

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isActive()) return
        if (spawnPattern.matches(event.message)) {
            lastChatMessage = SimpleTimeMark.now()
            handle()
            return
        }
        if (interactPattern.matches(event.message)) {
            goldenFishDespawnTimer = DESPAWN_TIME.fromServerNow()
            interactions++
            return
        }
        if (weakPattern.matches(event.message)) {
            goldenFishDespawnTimer = DESPAWN_TIME.fromServerNow()
            val entity = confirmedGoldenFishEntity ?: return
            if (config.highlight) RenderLivingEntityHelper.setEntityColor(
                entity,
                LorenzColor.GREEN.toColor().addAlpha(100),
            ) { true }
            return
        }
        if (despawnPattern.matches(event.message)) {
            timePossibleSpawnBase = ServerTimeMark.now()
            checkRodThrow()
            removeGoldenFish()
            return
        }
        TrophyFishMessages.trophyFishPattern.matchMatcher(event.cleanMessage) {
            val internalName = TrophyFishApi.getInternalName(group("displayName"))
            if (internalName != "goldenfish") return@matchMatcher
            timePossibleSpawnBase = ServerTimeMark.now()
            checkRodThrow()
            removeGoldenFish()
            return
        }
    }

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isActive()) return
        if (!config.nametag) return
        val entity = confirmedGoldenFishEntity ?: return

        val location = event.exactLocation(entity).add(y = 2.5)
        if (location.distanceToPlayer() > 20) return
        event.drawString(location.add(y = 0.5), "§b${(goldenFishDespawnTimer + 1.seconds).timeUntil().format()}", false)
        if (interactions >= MAX_INTERACTIONS) event.drawString(location.add(y = 0.25), "§cPULL", false)
        event.drawString(location, "§6Golden Fish §a($interactions/$MAX_INTERACTIONS)", false)
    }

    @HandleEvent
    fun onGuiRenderOverlay() {
        if (!isActive()) return
        buildCurrentDisplay()?.let {
            config.position.renderRenderable(it, posLabel = "Golden Fish Timer")
        }
    }

    private fun buildCurrentDisplay(): Renderable? = when (config.displayDesign) {
        GoldenFishTimerConfig.DesignFormat.COMPACT -> buildCompactDisplay()
        GoldenFishTimerConfig.DesignFormat.DETAILED -> buildDisplay(false)
        GoldenFishTimerConfig.DesignFormat.DETAILED_WITH_ICON -> buildDisplay(true)
        GoldenFishTimerConfig.DesignFormat.OFF -> null
    }

    private fun buildCompactDisplay(): Renderable {
        return Renderable.horizontal {
            add(Renderable.item(goldenFishSkullItem))
            addHorizontalSpacer()
            addString(
                if (isGoldenFishActive()) {
                    "§aSpawned! ${formattedTimeUntilDespawn()}"
                } else if (timePossibleSpawn.isFarFuture() || timePossibleSpawn.isInFuture()) {
                    formattedTimeUntilSpawn()
                } else {
                    "§a${formattedTimeSinceAvailable()} §7(${formattedChance()}§7)"
                },
            )
        }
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
            if (!isGoldenFishActive()) {
                if (lastGoldenFishTime.isFarPast()) {
                    add("§7Last Golden Fish: §cNone this session")
                } else {
                    add("§7Last Golden Fish: §b${lastGoldenFishTime.passedSince().formatTime()}")
                }
                if (lastRodThrowTime.isFarPast()) {
                    add("§7Last Rod Throw: §cNone yet")
                } else {
                    add(
                        "§7Last Rod Throw: §b${lastRodThrowTime.passedSince().formatTime()} " +
                            "§3(${(lastRodThrowTime + MAX_ROD_TIME + 1.seconds).timeUntil().formatTime()})",
                    )
                }
                if (timePossibleSpawn.isFarFuture()) add("§7Can spawn in: §cUnknown")
                else if (timePossibleSpawn.isInFuture()) {
                    add(formattedTimeUntilSpawn())
                } else {
                    add(formattedTimeSinceAvailable())
                    add("§7Chance: ${formattedChance()}")
                }
            } else {
                add("§7Interactions: §b$interactions/$MAX_INTERACTIONS")
                add(formattedTimeUntilDespawn())
            }
        }
        add(
            Renderable.vertical(
                text.map(StringRenderable::from),
                spacing = 1,
                verticalAlign = RenderUtils.VerticalAlignment.CENTER,
            ),
        )
    }


    private fun formattedTimeUntilDespawn(): String =
        "§7Despawns in: §b${(goldenFishDespawnTimer + 1.seconds).timeUntil().formatTime()}"

    private fun formattedTimeUntilSpawn(): String =
        if (!timePossibleSpawn.isFarFuture()) {
            "§7Can spawn in: §b${(timePossibleSpawn + 1.seconds).timeUntil().formatTime()}"
        } else "§cCast rod to start!"

    private fun formattedTimeSinceAvailable(): String =
        "§7Can spawn since: §b${timePossibleSpawn.passedSince().formatTime()}"

    private fun formattedChance(): String {
        val diff = maximumSpawnTime - minimumSpawnTime
        val chance = timePossibleSpawn.passedSince().inWholeSeconds.toDouble() / diff.inWholeSeconds
        return "§b${chance.coerceAtMost(1.0).formatPercentage()}"
    }

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(config.throwRodWarning, config.throwRodWarningTime) { checkRodThrow() }
        ConditionalUtils.onToggle(config.enabled) { updateLavaRod() }
    }

    @HandleEvent
    private fun onOwnInventoryItemUpdate() = updateLavaRod()

    @HandleEvent
    private fun onItemInHandChange() = updateLavaRod()

    @HandleEvent
    private fun onInventoryClose() = updateLavaRod()

    @HandleEvent
    private fun onIslandJoin() = updateLavaRod()

    private fun updateLavaRod() {
        if (!isEnabled()) return
        val hadLavaRod = hasLavaRodInInventory
        hasLavaRodInInventory = InventoryUtils.containsInLowerInventoryInternalName { it.isLavaRod() }
        if (hasLavaRodInInventory && !hadLavaRod) checkRodThrow()
    }

    private fun checkRodThrow() {
        val untilExpiry = (lastRodThrowTime + MAX_ROD_TIME).timeUntil()
        val untilWarning = untilExpiry - config.throwRodWarningTime.get().seconds
        when {
            untilExpiry.isNegative() -> {
                timePossibleSpawnBase = ServerTimeMark.farFuture()
                lastRodThrowTime = ServerTimeMark.farPast()
            }

            untilWarning.isNegative() -> {
                if (isActive()) rodWarning()
                rodThrowTask.schedule(untilExpiry.fromNow())
            }

            else -> rodThrowTask.schedule(untilWarning.fromNow())
        }
    }

    private fun rodWarning() {
        if (!config.throwRodWarning.get() || hasWarnedRod) return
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
        if (bobber.deltaMovement.y > 0 && goingDownInit) goingDownInit = false
        else if (bobber.deltaMovement.y < 0 && !goingDownInit && !goingDownPost) {
            hasWarnedRod = false
            goingDownPost = true
            lastRodThrowTime = ServerTimeMark.now()
            if (timePossibleSpawnBase.isFarFuture()) timePossibleSpawnBase = ServerTimeMark.now()
            checkRodThrow()
        }
    }

    @HandleEvent
    private fun onBobberCast() {
        if (!isActive()) return
        goingDownInit = true
        goingDownPost = false
    }

    @HandleEvent
    fun onEntityHealthUpdate(event: EntityMaxHealthUpdateEvent) {
        if (!isActive()) return
        if (isGoldenFishActive()) return
        val entity = event.entity as? ArmorStand ?: return

        DelayedRun.runDelayed(1.seconds) { checkGoldenFish(entity) }
    }

    @HandleEvent
    fun onWorldChange() {
        lastChatMessage = SimpleTimeMark.farPast()
        lastFishEntity = SimpleTimeMark.farPast()
        lastGoldenFishTime = ServerTimeMark.farPast()
        possibleGoldenFishEntity = null
        lastRodThrowTime = ServerTimeMark.farPast()
        timePossibleSpawnBase = ServerTimeMark.farFuture()
        interactions = 0
        rodThrowTask.cancel()
        removeGoldenFish()
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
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
    fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Golden Fish Timer")
        if (!isEnabled()) {
            event.addIrrelevant("Not Enabled")
        } else {
            event.addIrrelevant {
                add("lastChatMessage: ${lastChatMessage.passedSince().format()}")
                add("lastFishEntity: ${lastFishEntity.passedSince().format()}")
                add("lastGoldenFishTime: ${lastGoldenFishTime.passedSince().format()}")
                add("lastRodThrowTime: ${lastRodThrowTime.passedSince().format()}")
                add("goldenFishDespawnTimer: ${goldenFishDespawnTimer.timeUntil().format()}")
                add("timePossibleSpawn: ${timePossibleSpawn.timeUntil().format()}")
                add("goldBaitLevel: $goldBaitLevel")
                add("interactions: $interactions")
                add("goingDownInit: $goingDownInit")
                add("goingDownPost: $goingDownPost")
                add("hasWarnedRod: $hasWarnedRod")
                add("possibleGoldenFishEntity: $possibleGoldenFishEntity")
                add("confirmedGoldenFishEntity: $confirmedGoldenFishEntity")
            }
        }
    }

    private fun removeGoldenFish() {
        goldenFishDespawnTimer = ServerTimeMark.farFuture()
        confirmedGoldenFishEntity?.let {
            confirmedGoldenFishEntity = null
            RenderLivingEntityHelper.removeEntityColor(it)
        }
    }

    private fun handle() {
        if (lastChatMessage.passedSince() > TIMEOUT || lastFishEntity.passedSince() > TIMEOUT) return
        lastFishEntity = SimpleTimeMark.farPast()
        lastChatMessage = SimpleTimeMark.farPast()
        lastGoldenFishTime = ServerTimeMark.now()
        interactions = 0
        ChatUtils.debug("Found Golden Fish!")
        confirmedGoldenFishEntity = possibleGoldenFishEntity
        possibleGoldenFishEntity = null
        goldenFishDespawnTimer = DESPAWN_TIME.fromServerNow()
    }

    private fun Duration.formatTime(): String {
        val duration = this.inWholeSeconds.seconds // workaround to not show milliseconds under 1s
        return duration.format(showMilliSeconds = false, showSmallerUnits = true)
    }

    private fun isGoldenFishActive() = confirmedGoldenFishEntity != null

    private fun isEnabled() = config.enabled.get() && (IslandType.CRIMSON_ISLE.isInIsland() || SkyBlockUtils.isStrandedProfile)
    private fun isActive() = isEnabled() && isFishing && hasLavaRodInInventory

}
