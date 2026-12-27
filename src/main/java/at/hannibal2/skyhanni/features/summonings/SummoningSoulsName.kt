package at.hannibal2.skyhanni.features.summonings

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.EntityUtils.getNameTagWith
import at.hannibal2.skyhanni.utils.EntityUtils.wearingSkullTexture
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.SkullTextureHolder
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sorted
import at.hannibal2.skyhanni.utils.collection.TimeLimitedCache
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration.Companion.minutes

// TODO: optimize this to not use EntityUtils.getEntities()
@SkyHanniModule
object SummoningSoulsName {

    private val SUMMONING_SOUL_TEXTURE by SkullTextureHolder.texture("SUMMONING_SOUL")
    private val souls = mutableMapOf<ArmorStand, String>()
    private val mobsLastLocation = TimeLimitedCache<Int, LorenzVec>(6.minutes)
    private val mobsName = TimeLimitedCache<Int, String>(6.minutes)

    @OptIn(PollingHandler::class)
    @HandleEvent
    private fun onTick() {
        if (!isEnabled()) return

        // TODO use packets instead of this
        check()
    }

    // This needs to get optimized to  not use this
    @OptIn(AllEntitiesGetter::class)
    private fun check() {
        for (entity in EntityUtils.getEntities<ArmorStand>()) {
            if (entity in souls) continue

            if (!entity.wearingSkullTexture(SUMMONING_SOUL_TEXTURE)) continue
            val soulLocation = entity.getLorenzVec()

            val map = mutableMapOf<Int, Double>()
            for ([mob, loc] in mobsLastLocation) {
                val distance = loc.distance(soulLocation)
                map[mob] = distance
            }
            val nearestMob = map.sorted().firstNotNullOfOrNull { it.key }
            if (nearestMob != null) {
                souls[entity] = mobsName[nearestMob] ?: continue
            }
        }

        for (entity in EntityUtils.getEntities<Mob>()) {
            val id = entity.id
            val consumer = entity.getNameTagWith(2, "§c❤")
            if (consumer != null && !consumer.name.formattedTextCompatLessResets().contains("§e0")) {
                mobsLastLocation[id] = entity.getLorenzVec()
                mobsName[id] = consumer.name.formattedTextCompatLessResets()
            }
        }

        val entityList = EntityUtils.getEntities<ArmorStand>()
        souls.keys.removeIf { it !in entityList }
        // TODO fix overhead!
//        mobs.keys.removeIf { it !in world.loadedEntityList }
    }

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return

        for ([entity, name] in souls) {
            val vec = entity.getLorenzVec()
            event.drawString(vec.up(2.5), name)
        }
    }

    @HandleEvent
    fun onWorldChange() {
        souls.clear()
        mobsLastLocation.clear()
        mobsName.clear()
    }

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && SkyHanniMod.feature.combat.summonings.summoningSoulDisplay
}
