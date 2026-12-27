package at.hannibal2.skyhanni.features.slayer

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.data.mob.Mob
import at.hannibal2.skyhanni.data.mob.Mob.Companion.belongsToPlayer
import at.hannibal2.skyhanni.data.slayer.SlayerApi
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.events.PlaySoundEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.EntityUtils.canBeSeen
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawLineToCrosshair
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.exactLocation
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object WolfSlayerFeatures {

    private val config get() = SlayerApi.config.wolf

    private val patternGroup = RepoPattern.group("slayer.wolf")

    /**
     * REGEX-TEST: ☠ Packmaster Soul
     */
    private val bossNamePattern by patternGroup.pattern(
        "boss-name",
        "(?:☠ )?Packmaster Soul",
    )

    /**
     * REGEX-TEST: ☠ Warrior Wolf
     * REGEX-TEST: ☠ Ranger Wolf
     * REGEX-TEST: ☠ Howling Wolf
     * REGEX-TEST: ☠ Explosive Wolf
     */
    private val minionNamePattern by patternGroup.pattern(
        "minion-name",
        "(?:☠ )?(?:Warrior|Ranger|Howling|Explosive) Wolf",
    )

    /**
     * The number before the timer is the Bloodfrenzy count.
     * REGEX-TEST: Vulnerable (2s) 1 03:18
     * REGEX-TEST: Vulnerable (5s) Protected (80%) 03:49
     * REGEX-TEST: 03:58
     */
    private val timerStandPattern by patternGroup.pattern(
        "timer-stand",
        ".*?(?:(?<count>\\d+) )?\\d+:\\d+",
    )

    private enum class WolfType(val displayName: String) {
        WARRIOR("Warrior"),
        RANGER("Ranger"),
        HOWLING("Howling"),
        EXPLOSIVE("Explosive"),
    }

    /** Wolves and bosses still waiting for their owner stand, cleared on despawn and world change. */
    private val pending = mutableSetOf<Mob>()
    private var boss: Mob? = null
    private val minions = mutableSetOf<Mob>()
    private var target: Entity? = null

    var possessed: Mob? = null
        private set

    /** How likely each wolf is possessed: grows while it is below the boss name tag or acts possessed, decays every tick. */
    private val evidence = mutableMapOf<Mob, Double>()

    /** Wolves that did something only the possessed wolf does, during the current possession. */
    private val acted = mutableSetOf<Mob>()

    /** Wolves that did something only a normal wolf does, during the current possession. */
    private val ruledOut = mutableSetOf<Mob>()
    private var hiddenTicks = 0
    private val lastPositions = mutableMapOf<Mob, LorenzVec>()
    private val rangerSpits = mutableListOf<SimpleTimeMark>()
    private var explosiveTeleported = false

    /** Phase 1: the wolf the visible boss flew into, leaving a soul trail. */
    private var trailWolf: Mob? = null
    private var lastTrail = SimpleTimeMark.farPast()
    private var bloodfrenzy: Int? = null
    private var bloodfrenzyAlerted = false

    private fun isEnabled() = boss != null && (config.highlight || config.line.line)

    @HandleEvent(onlyOnSkyblock = true)
    private fun onMobSpawn(event: MobEvent.Spawn.SkyblockMob) {
        val name = event.mob.name
        if (!bossNamePattern.matches(name) && !minionNamePattern.matches(name)) return
        pending += event.mob
        claimPending()
    }

    // minions are kept when only the boss despawns, so a re-created boss Mob finds its wolves again
    @HandleEvent
    private fun onMobDespawn(event: MobEvent.DeSpawn.SkyblockMob) {
        pending -= event.mob
        minions -= event.mob
        evidence -= event.mob
        lastPositions -= event.mob
        if (boss === event.mob) resetFight()
    }

    @HandleEvent
    private fun onWorldChange() {
        pending.clear()
        minions.clear()
        resetFight()
    }

    private fun resetFight() {
        boss = null
        target = null
        clearPossession()
        trailWolf = null
        hiddenTicks = 0
        lastPositions.clear()
        bloodfrenzy = null
        bloodfrenzyAlerted = false
    }

    // the owner stand can spawn after the mob, so retry whenever a stand gets its name
    @HandleEvent(onlyOnSkyblock = true)
    private fun onArmorStandName(event: EntityCustomNameUpdateEvent<ArmorStand>) {
        claimPending()
        val name = event.cleanName ?: return
        val nameTag = boss?.armorStand?.getLorenzVec() ?: return
        if (event.entity.getLorenzVec().distance(nameTag) > 1.0) return
        timerStandPattern.matchMatcher(name) { bloodfrenzy = groupOrNull("count")?.toInt() ?: 0 }
    }

    private fun claimPending() {
        pending.removeIf { mob ->
            mob.findSlayerOwner()
            if (mob.owner == null) return@removeIf false
            if (mob.belongsToPlayer()) {
                if (bossNamePattern.matches(mob.name)) boss = mob else minions += mob
                mob.highlight(config.highlightColor.toColor()) { config.highlight && target === mob.baseEntity }
            }
            true
        }
    }

    private fun checkBloodfrenzyAlert() {
        if (!config.bloodfrenzyAlert) return
        val stacks = bloodfrenzy ?: 0
        if (stacks < config.bloodfrenzyAlertStacks) {
            bloodfrenzyAlerted = false
            return
        }
        if (bloodfrenzyAlerted) return
        bloodfrenzyAlerted = true
        TitleManager.sendTitle("§c§lRIGHT CLICK! §7($stacks Bloodfrenzy)", duration = 2.seconds)
        ChatUtils.chat("§cYour boss has §f$stacks §cBloodfrenzy stacks, right click to remove them!")
        SoundUtils.playBeepSound()
    }

    @OptIn(PollingHandler::class)
    @HandleEvent
    private fun onTick() {
        checkBloodfrenzyAlert()
        if (isEnabled()) checkMovement()
        target = findTarget()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onPlaySound(event: PlaySoundEvent) {
        when (event.soundName) {
            "item.trident.riptide_1" -> event.muteWolfRepellent(1.7936507f)
            "entity.generic.extinguish_fire" -> event.muteWolfRepellent(1.5873016f)
            else -> if (isEnabled() && hiddenTicks > 7) event.checkPossessedSound()
        }
    }

    private fun PlaySoundEvent.muteWolfRepellent(pitch: Float) {
        if (config.muteWolfRepellent && this.pitch == pitch) cancel()
    }

    private fun PlaySoundEvent.checkPossessedSound() {
        when (soundName) {
            "entity.evoker_fangs.attack" -> wolf(WolfType.HOWLING)?.let(::markActed)
            "entity.llama.spit" -> {
                rangerSpits.removeIf { it.passedSince() > 2.seconds }
                rangerSpits += SimpleTimeMark.now()
                if (rangerSpits.size >= 3) wolf(WolfType.RANGER)?.let(::markActed)
            }

            "entity.enderman.teleport" -> wolf(WolfType.EXPLOSIVE)?.let {
                explosiveTeleported = true
                markActed(it)
            }

            "entity.generic.explode" -> wolf(WolfType.EXPLOSIVE)?.takeIf {
                !explosiveTeleported && it.baseEntity.getLorenzVec().distance(location) < 4
            }?.let(::ruleOut)
        }
    }

    private fun wolf(type: WolfType) = minions.firstOrNull { it.name.contains(type.displayName) }

    private fun checkMovement() {
        hiddenTicks = if (boss?.baseEntity?.isInvisible == true) hiddenTicks + 1 else 0
        for (wolf in minions) {
            val position = wolf.baseEntity.getLorenzVec()
            val last = lastPositions.put(wolf, position) ?: continue
            if (hiddenTicks > 7 && wolf.baseEntity.hurtTime == 0 && last.distanceIgnoreY(position) > 0.4) markActed(wolf)
        }
    }

    private fun markActed(wolf: Mob) {
        if (wolf in ruledOut || !acted.add(wolf)) return
        evidence[wolf] = evidence.getOrDefault(wolf, 0.0) + 10.0
    }

    private fun ruleOut(wolf: Mob) {
        ruledOut += wolf
        evidence -= wolf
    }

    private fun clearPossession() {
        possessed = null
        evidence.clear()
        acted.clear()
        ruledOut.clear()
        rangerSpits.clear()
        explosiveTeleported = false
    }

    private fun findTarget(): Entity? {
        val bossEntity = boss?.baseEntity ?: return null
        if (!bossEntity.isInvisible) {
            clearPossession()
            return bossEntity
        }
        evidence.replaceAll { _, value -> value * 0.9 }
        trailWolf?.takeIf { lastTrail.passedSince() < 1.seconds }?.let(::markActed)
        trailWolf = null
        boss?.armorStand?.getLorenzVec()?.let { nameTag ->
            addEvidence(1.5, radius = 1.5) { it.baseEntity.getLorenzVec().distanceIgnoreY(nameTag) }
        }
        possessed = selectPossessed()
        return possessed?.takeIf { it in acted || evidence.getOrDefault(it, 0.0) >= 8.0 }?.baseEntity
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onParticle(event: ParticleEvent) {
        if (!isEnabled() || event.type != ParticleTypes.SOUL || event.count != 2) return
        fun distance(wolf: Mob) = wolf.baseEntity.getLorenzVec().up(0.5).distance(event.location)
        if (boss?.baseEntity?.isInvisible == true) {
            addEvidence(4.0, radius = 2.0, ::distance)
            return
        }
        trailWolf = minions.filterNot { it.isStunned() }.firstOrNull { distance(it) <= 1.0 } ?: return
        lastTrail = SimpleTimeMark.now()
    }

    private fun addEvidence(amount: Double, radius: Double, distance: (Mob) -> Double) {
        val wolf = minions.filterNot { it.isStunned() || it in ruledOut }.minByOrNull(distance)?.takeIf { distance(it) <= radius } ?: return
        evidence[wolf] = evidence.getOrDefault(wolf, 0.0) + amount
    }

    private fun Mob.isStunned() = baseEntity.health <= 1f

    private fun selectPossessed(): Mob? {
        val current = possessed?.takeIf { it in minions && !it.isStunned() && it !in ruledOut }
        val [best, score] = evidence.filterKeys { it in minions && !it.isStunned() && it !in ruledOut }.maxByOrNull { it.value }
            ?.takeIf { it.value > 3.0 } ?: return current
        if (current != null && best !== current && score < evidence.getOrDefault(current, 0.0) + 2.0) return current
        return best
    }

    fun isPossessing(entity: Entity) = entity === boss?.baseEntity && entity.isInvisible

    @HandleEvent
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return
        val target = target?.takeIf { it.canBeSeen(30.0) } ?: return
        val location = event.exactLocation(target)
        if (config.highlight && target !== boss?.baseEntity) {
            event.drawDynamicText(location.up(target.bbHeight + 0.5), "§d§lPOSSESSED", 1.0)
        }
        if (config.line.line) {
            event.drawLineToCrosshair(location.up(0.5), config.line.color, config.line.width, true)
        }
    }

    @HandleEvent
    private fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (boss == null || !config.bloodfrenzyDisplay) return
        val stacks = bloodfrenzy ?: return
        config.bloodfrenzyPosition.renderRenderable(Renderable.text("§cBloodfrenzy: §4$stacks"), posLabel = "Bloodfrenzy")
    }
}
