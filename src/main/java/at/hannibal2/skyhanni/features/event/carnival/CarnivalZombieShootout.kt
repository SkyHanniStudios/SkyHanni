package at.hannibal2.skyhanni.features.event.carnival

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.ServerBlockChangeEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.update.EntityEquipmentUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ItemUtils.takeUnlessEmpty
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.itemType
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawHitbox
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawLineToCrosshair
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.monster.zombie.Zombie
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import java.awt.Color
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

@SkyHanniModule
object CarnivalZombieShootout {

    private val config get() = SkyHanniMod.feature.event.carnival.zombieShootout

    private data class ShootoutLamp(var pos: LorenzVec, var time: SimpleTimeMark)
    private data class ShootoutZombie(val type: ZombieType, val spawnTime: SimpleTimeMark = SimpleTimeMark.now())

    private val zombies = mutableMapOf<Zombie, ShootoutZombie>()
    private var lamp: ShootoutLamp? = null
    private var started = false

    private val patternGroup = RepoPattern.group("event.carnival")

    /**
     * REGEX-TEST: [NPC] Carnival Cowboy: Good luck, pal!
     */
    private val startPattern by patternGroup.pattern(
        "shootout.start",
        "\\[NPC] Carnival Cowboy: Good luck, pal!",
    )

    /**
     * WRAPPED-REGEX-TEST: "                             Zombie Shootout"
     */
    private val endPattern by patternGroup.pattern(
        "shootout.end",
        " {29}Zombie Shootout",
    )

    enum class ZombieType(val points: Int, val helmet: Item, val color: Color, val lifetime: Duration) {
        LEATHER(30, Items.LEATHER_HELMET, Color(165, 42, 42), 8.seconds), // Brown
        IRON(50, Items.IRON_HELMET, Color(192, 192, 192), 7.seconds), // Silver
        GOLD(80, Items.GOLDEN_HELMET, Color(255, 215, 0), 6.seconds), // Gold
        DIAMOND(120, Items.DIAMOND_HELMET, Color(44, 214, 250), 5.seconds), // Diamond
    }

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return

        if (config.zombieTimer) event.renderZombieTimer()
        if (config.coloredHitboxes) event.renderHitBoxes()
        if (config.coloredLines) event.renderLines()
    }

    private fun getShownZombies(): Map<Zombie, ShootoutZombie> {
        val nearby = zombies.filterKeys { it.isAlive && it.distanceToPlayer() < 50 }
        if (!config.highestOnly) return nearby
        val maxType = nearby.values.maxByOrNull { it.type.points }?.type
        return nearby.filterValues { it.type == maxType }
    }

    private fun SkyHanniRenderWorldEvent.renderZombieTimer() {
        for ([entity, zombie] in getShownZombies()) {
            val lifetime = zombie.type.lifetime
            val timer = lifetime - zombie.spawnTime.passedSince()
            if (timer.isNegative()) continue

            val skips = lifetime / 3
            val prefix = determinePrefix(timer, lifetime, lifetime - skips, lifetime - skips * 2)
            val height = if (entity.isBaby) entity.bbHeight / 2 else entity.bbHeight

            drawDynamicText(
                entity.getLorenzVec().add(-0.5, height + 0.5, -0.5),
                "$prefix${timer.toString(DurationUnit.SECONDS, 1)}",
                scaleMultiplier = 1.25,
            )
        }
    }

    private fun SkyHanniRenderWorldEvent.renderHitBoxes() {
        lamp?.let {
            drawWaypointFilled(it.pos, Color.RED, minimumAlpha = 1.0f)
        }

        for ([entity, zombie] in getShownZombies()) {
            drawHitbox(
                entity.boundingBox.inflate(0.1, 0.05, 0.0).move(0.0, 0.05, 0.0),
                zombie.type.color,
                lineWidth = 3,
                depth = false,
            )
        }
    }

    private fun SkyHanniRenderWorldEvent.renderLines() = lamp?.let {
        drawLineToCrosshair(
            it.pos.add(0.5, 0.5, 0.5),
            Color.RED,
            3,
            false,
        )
    }

    @HandleEvent
    private fun onGuiRenderOverlay() {
        if (!isEnabled() || !config.lampTimer) return

        val lampTime = lamp?.time ?: return
        config.lampPosition.renderRenderable(createLampContent(lampTime), posLabel = "Lantern Timer")
    }

    @HandleEvent
    private fun onServerBlockChange(event: ServerBlockChangeEvent) {
        if (!isEnabled()) return

        val blockOld = event.old
        val blockNew = event.new
        if (blockOld == "redstone_lamp" && blockNew == "redstone_lamp") {
            val old = event.oldState.getValue(BlockStateProperties.LIT)
            val new = event.newState.getValue(BlockStateProperties.LIT)
            lamp = when {
                !old && new -> ShootoutLamp(event.location, SimpleTimeMark.now())
                old && !new -> null
                else -> lamp
            }
        }
    }

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!config.enabled || !CarnivalAPI.inCarnivalArea) return

        val message = event.cleanMessage

        if (startPattern.matches(message)) {
            started = true
        } else if (endPattern.matches(message)) {
            started = false
            zombies.clear()
        }
    }

    @HandleEvent
    private fun onEntityEquipmentUpdate(event: EntityEquipmentUpdateEvent<Zombie>) {
        if (!CarnivalAPI.inCarnivalArea || !event.isHead) return
        val helmet = event.newItemStack?.takeUnlessEmpty() ?: return
        val type = toType(helmet) ?: run {
            if (isEnabled()) ErrorManager.logErrorStateWithData(
                "Could not identify Zombie Shootout type",
                "zombie type for zombie entity helmet is null",
                "helmet" to helmet,
                "helmet.displayName" to helmet.hoverName.formattedTextCompatLeadingWhiteLessResets(),
                "helmet.item" to helmet.itemType,
                "helmet.unlocalizedName" to helmet.itemType.descriptionId,
            )
            return
        }
        if (zombies[event.entity]?.type != type) zombies[event.entity] = ShootoutZombie(type)
    }

    @HandleEvent
    private fun onWorldChange() = zombies.clear()

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<Zombie>) {
        zombies -= event.entity
    }

    private fun createLampContent(time: SimpleTimeMark): Renderable {
        val timer = 6.seconds - time.passedSince()
        val prefix = determinePrefix(timer, 6.seconds, 4.seconds, 2.seconds)

        return Renderable.horizontal(
            Renderable.item(SafeItemStack(Blocks.REDSTONE_LAMP)),
            Renderable.text("§6Disappears in $prefix$timer"),
            spacing = 1,
            verticalAlign = RenderUtils.VerticalAlignment.CENTER,
        )
    }

    private fun determinePrefix(timer: Duration, good: Duration, mid: Duration, bad: Duration) =
        when (timer) {
            in mid..good -> "§a"
            in bad..mid -> "§e"
            else -> "§c"
        }

    private fun toType(item: SafeItemStack) = ZombieType.entries.find { item.`is`(it.helmet) }

    private fun isEnabled() = config.enabled && CarnivalAPI.inCarnivalArea && started
}
