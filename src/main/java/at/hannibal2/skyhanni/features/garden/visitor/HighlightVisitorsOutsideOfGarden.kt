package at.hannibal2.skyhanni.features.garden.visitor

import at.hannibal2.skyhanni.api.NpcApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.garden.visitor.VisitorConfig.VisitorBlockBehaviour
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.jsonobjects.repo.GardenJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.GardenVisitor
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityClickEvent
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.EntityUtils.getEntitiesNearby
import at.hannibal2.skyhanni.utils.EntityUtils.getSkinTexture
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.toLorenzVec
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.player.Player

@SkyHanniModule
object HighlightVisitorsOutsideOfGarden {

    private var visitorJson = emptyMap<IslandType, Map<String, GardenVisitor>>()

    private val config get() = VisitorApi.config

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        visitorJson = event.getConstant<GardenJson>("Garden")
            .visitors
            .entries
            .mapNotNull { [name, visitor] ->
                val island = visitor.mode?.let(IslandType::getByIdOrNull)
                    ?: return@mapNotNull null

                visitor.skinOrType = visitor.skinOrType
                    ?.replace("\\n", "")
                    ?.replace("\n", "")

                island to (name to visitor)
            }
            .groupBy(
                keySelector = { it.first },
                valueTransform = { it.second },
            )
            .mapValues { [_, visitors] ->
                visitors.toMap()
            }
    }

    private fun getSkinOrTypeFor(entity: Entity): String {
        if (entity is Player) {
            return entity.getSkinTexture() ?: "no skin"
        }
        return entity.javaClass.simpleName
    }

    private fun isVisitor(entity: Entity): Boolean {
        val island = SkyBlockUtils.currentIsland
        val possibleVisitors = visitorJson[island] ?: return false
        val skinOrType = getSkinOrTypeFor(entity)
        val entityPosition = entity.blockPosition().toLorenzVec()

        return possibleVisitors.any { [name, visitor] ->
            val position = NpcApi.getNpcLocation(island, name)

            (position == null || position.distance(entityPosition) < 3) &&
                visitor.skinOrType == skinOrType
        }
    }

    // TODO: optimize to not get entities every second
    @OptIn(AllEntitiesGetter::class)
    @HandleEvent
    private fun onSecondPassed() {
        if (!config.highlightVisitors) return
        val color = LorenzColor.DARK_RED.toColor().addAlpha(50)
        EntityUtils.getEntities<LivingEntity>()
            .filter { it !is ArmorStand && isVisitor(it) }
            .forEach {
                RenderLivingEntityHelper.setEntityColor(it, color) { config.highlightVisitors }
            }
    }

    private val shouldBlock
        get() = when (config.blockInteracting) {
            VisitorBlockBehaviour.DONT -> false
            VisitorBlockBehaviour.ALWAYS -> true
            VisitorBlockBehaviour.ONLY_ON_BINGO -> SkyBlockUtils.isBingoProfile
        }

    private fun isVisitorNearby(location: LorenzVec) =
        location.getEntitiesNearby<LivingEntity>(2.0).any { isVisitor(it) }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityClick(event: EntityClickEvent) {
        if (!shouldBlock) return
        if (PlayerUtils.isSneaking()) return
        val entity = event.entity
        if (isVisitor(entity) || (entity is ArmorStand && isVisitorNearby(entity.getLorenzVec()))) {
            ChatUtils.chatAndOpenConfig(
                "Blocked you from interacting with a visitor. Sneak to bypass or click here to change settings.",
                VisitorApi.config::blockInteracting,
            )
            event.cancel()
        }
    }
}
