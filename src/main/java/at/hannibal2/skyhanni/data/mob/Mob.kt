package at.hannibal2.skyhanni.data.mob

import at.hannibal2.skyhanni.data.mob.MobFilter.summonOwnerPattern
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.EntityUtils.baseMaxHealth
import at.hannibal2.skyhanni.utils.EntityUtils.canBeSeen
import at.hannibal2.skyhanni.utils.EntityUtils.cleanName
import at.hannibal2.skyhanni.utils.EntityUtils.getEntitiesNearby
import at.hannibal2.skyhanni.utils.EntityUtils.isCorrupted
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LocationUtils.getBoxCenter
import at.hannibal2.skyhanni.utils.LocationUtils.union
import at.hannibal2.skyhanni.utils.MobUtils
import at.hannibal2.skyhanni.utils.MobUtils.mob
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.compat.EntityCompat.findHealthReal
import at.hannibal2.skyhanni.utils.compat.EntityCompat.getAllEquipment
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
import at.hannibal2.skyhanni.utils.getLorenzVec
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.observer.Property
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.monster.zombie.Zombie
import net.minecraft.world.phys.AABB
import java.awt.Color
import java.util.UUID

/**
 * Represents a Mob in Hypixel Skyblock.
 *
 * @property baseEntity The main entity representing the Mob.
 *
 * Avoid caching, as it may change without notice.
 * @property category The category of the Mob.
 * @property armorStand The armor stand entity associated with the Mob, if it has one.
 *
 * Avoid caching, as it may change without notice.
 * @property name The name of the Mob.
 * @property extraEntities Additional entities associated with the Mob.
 *
 * Avoid caching, as they may change without notice.
 * @property owner Valid for: [MobCategory.SUMMON], [MobCategory.SLAYER]
 *
 * The owner of the Mob.
 * @property hasStar Valid for: [MobCategory.DUNGEON]
 *
 * Indicates whether the Mob has a star.
 * @property attribute Valid for: [MobCategory.DUNGEON]
 *
 * The attribute of the Mob.
 * @property levelOrTier Valid for: [MobCategory.BASIC], [MobCategory.SLAYER]
 *
 * The level or tier of the Mob.
 * @property hologram1 Valid for: [MobCategory.BASIC], [MobCategory.SLAYER]
 *
 * Gives back the first additional armor stand.
 *
 *   (should be called in the [MobEvent.Spawn] since it is a lazy)
 * @property hologram2 Valid for: [MobCategory.BASIC], [MobCategory.SLAYER]
 *
 * Gives back the second additional armor stand.
 *
 *   (should be called in the [MobEvent.Spawn] since it is a lazy)
 * @property uniqueId Unique identifier for each Mob instance
 *
 * @property hypixelTypes The types hypixel has assigned for that mob as the icons
 */
@Suppress("TooManyFunctions")
class Mob(
    var baseEntity: LivingEntity,
    val category: MobCategory,
    var armorStand: ArmorStand? = null,
    val name: String = "",
    additionalEntities: List<LivingEntity>? = null,
    ownerName: String? = null,
    val hasStar: Boolean = false,
    val attribute: MobFilter.DungeonAttribute? = null,
    val levelOrTier: Int = -1,
    val hypixelTypes: String = "",
) {

    private val uniqueId: UUID = UUID.randomUUID()
    val id = baseEntity.id

    var owner: MobUtils.Ownership? = ownerName?.let { MobUtils.Ownership(it) }
        private set

    val ownerNameOrEmpty: String get() = owner?.ownerName.orEmpty()

    companion object {

        fun Entity?.belongsToPlayer(): Boolean = this?.mob.belongsToPlayer()
        fun Mob?.belongsToPlayer(): Boolean = this?.owner?.equals(PlayerUtils.getName()) ?: false
    }

    val hologram1Delegate = lazy { MobUtils.getArmorStand(armorStand ?: baseEntity, 1) }
    val hologram2Delegate = lazy { MobUtils.getArmorStand(armorStand ?: baseEntity, 2) }

    val hologram1 by hologram1Delegate
    val hologram2 by hologram2Delegate

    private val extraEntitiesList = additionalEntities?.toMutableList() ?: mutableListOf()
    private var relativeBoundingBox: AABB?

    val extraEntities: List<LivingEntity> = extraEntitiesList

    /**
     * @property isCorrupted can change.
     */
    val isCorrupted get() = !RiftApi.inRift() && baseEntity.isCorrupted()

    // TODO use component style
    /**
     * @property isRunic does not change.
     */
    val isRunic = !RiftApi.inRift() &&
        armorStand?.name.formattedTextCompatLessResets().startsWith("§5") &&
        category == MobCategory.BASIC

    fun isInRender() = baseEntity.distanceToPlayer() < MobData.ENTITY_RENDER_RANGE_IN_BLOCKS

    fun canBeSeen(viewDistance: Number = 150) = baseEntity.canBeSeen(viewDistance)

    fun isInvisible() = baseEntity !is Zombie &&
        baseEntity.isInvisible &&
        baseEntity.getAllEquipment().isEmpty()

    private var highlightColor: Color? = null
    private var condition: () -> Boolean = { true }

    /** If [color] has no alpha or alpha is set to 255 it will set the alpha to 127*/
    fun highlight(color: ChromaColour) {
        highlight(color.toColor())
    }

    fun removeHighlight() {
        internalRemoveColor()
        highlightColor = null
    }

    fun highlight(color: Color) {
        if (color == highlightColor) return
        highlightColor = color.takeIf { it.alpha == 255 }?.addAlpha(127) ?: color
        internalHighlight()
    }

    fun highlight(color: Property<ChromaColour>, condition: () -> Boolean) {
        highlight(color.get(), condition)
    }

    fun highlight(color: ChromaColour, condition: () -> Boolean) {
        highlight(color.toColor(), condition)
    }

    fun highlight(color: Color, condition: () -> Boolean) {
        highlightColor = color.takeIf { it.alpha == 255 }?.addAlpha(127) ?: color
        this.condition = condition
        internalHighlight()
    }

    private fun internalHighlight() {
        highlightColor?.let { color ->
            RenderLivingEntityHelper.setEntityColor(baseEntity, color) { !isInvisible() && condition() }
            extraEntities.forEach {
                RenderLivingEntityHelper.setEntityColor(it, color) { !isInvisible() && condition() }
            }
        }
    }

    private fun internalRemoveColor() {
        if (highlightColor == null) return
        RenderLivingEntityHelper.removeEntityColor(baseEntity)
        extraEntities.forEach {
            RenderLivingEntityHelper.removeEntityColor(it)
        }
    }

    val boundingBox: AABB
        get() = relativeBoundingBox?.move(
            baseEntity.position().x,
            baseEntity.position().y,
            baseEntity.position().z,
        ) ?: baseEntity.boundingBox

    val health: Float get() = baseEntity.findHealthReal()
    val maxHealth: Int get() = baseEntity.baseMaxHealth

    init {
        removeExtraEntitiesFromChecking()
        // Inlined updateBoundingBox()
        relativeBoundingBox = if (extraEntities.isNotEmpty()) makeRelativeBoundingBox() else null

        if (category == MobCategory.SLAYER) findSlayerOwner()
    }

    // public so features can retry, Hypixel can spawn the owner stand after the mob
    fun findSlayerOwner() {
        if (baseEntity.isCurrentlyGlowing) {
            owner = MobUtils.Ownership(PlayerUtils.getName())
            return
        }
        val nameStand = armorStand?.getLorenzVec()
        val ownerStands = listOfNotNull(hologram2) +
            nameStand?.getEntitiesNearby<ArmorStand>(1.0)?.sortedBy { it.getLorenzVec().distance(nameStand) }.orEmpty()
        owner = ownerStands.firstNotNullOfOrNull { stand ->
            summonOwnerPattern.matchMatcher(stand.cleanName) { group("name") }
        }?.let { MobUtils.Ownership(it) }
    }

    private fun removeExtraEntitiesFromChecking() =
        extraEntities.count { MobData.retries[it.id] != null }.also {
            MobData.externRemoveOfRetryAmount += it
        }

    private fun updateBoundingBox() {
        relativeBoundingBox = if (extraEntities.isNotEmpty()) makeRelativeBoundingBox() else null
    }

    private fun makeRelativeBoundingBox() = baseEntity.boundingBox.union(
        extraEntities.filter { it !is ArmorStand }
            .mapNotNull { it.boundingBox },
    )?.move(-baseEntity.position().x, -baseEntity.position().y, -baseEntity.position().z)

    fun fullEntityList() = buildList {
        add(baseEntity)
        armorStand?.let { add(it) }
        addAll(extraEntities)
    }

    fun makeEntityToMobAssociation() =
        fullEntityList().associateWith { this }

    internal fun internalAddEntity(entity: LivingEntity) {
        internalRemoveColor()
        if (baseEntity.id > entity.id) {
            extraEntitiesList.add(0, baseEntity)
            baseEntity = entity
        } else {
            extraEntitiesList.add(extraEntitiesList.lastIndex + 1, entity)
        }
        internalHighlight()
        updateBoundingBox()
        MobData.entityToMob[entity] = this
    }

    internal fun internalAddEntity(entities: Collection<LivingEntity>) {
        val list = entities.drop(1).toMutableList().apply { add(baseEntity) }
        internalRemoveColor()
        extraEntitiesList.addAll(0, list)
        baseEntity = entities.first()
        internalHighlight()
        updateBoundingBox()
        removeExtraEntitiesFromChecking()
        MobData.entityToMob.putAll(entities.associateWith { this })
    }

    internal fun internalUpdateOfEntity(entity: LivingEntity) {
        internalRemoveColor()
        when (entity.id) {
            baseEntity.id -> baseEntity = entity
            armorStand?.id ?: Int.MIN_VALUE -> armorStand = entity as ArmorStand
            else -> {
                extraEntitiesList.remove(entity)
                extraEntitiesList.add(entity)
            }
        }
        internalHighlight()
    }

    val centerCords get() = boundingBox.getBoxCenter()

    override fun hashCode() = uniqueId.hashCode()

    override fun toString(): String = "$name - ${baseEntity.id}"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Mob) return false

        return uniqueId == other.uniqueId
    }

    // TODO add max distance
    fun lineToPlayer(
        color: ChromaColour,
        lineWidth: Int = 2,
        depth: Boolean = true,
        condition: () -> Boolean,
    ) =
        LineToMobHandler.register(this, color, lineWidth, depth, condition)

    fun distanceToPlayer(): Double = baseEntity.distanceToPlayer()

    val isAlive: Boolean get() = baseEntity.isAlive

    fun getLorenzVec() = baseEntity.getLorenzVec()
}

enum class MobCategory {
    DISPLAY_NPC,
    SUMMON,
    BASIC,
    DUNGEON,
    BOSS,
    SLAYER,
    PLAYER,
    PROJECTILE,
    SPECIAL,
    ;

    fun isSkyblockMob() = when (this) {
        BASIC, DUNGEON, BOSS, SLAYER -> true
        else -> false
    }
}
