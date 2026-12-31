package at.hannibal2.skyhanni.features.garden.visitor

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.InventoryOpenEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.features.garden.GardenApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceTo
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Fixing the visitor detection problem with NPCs like Jacob and Jeff, as those are on the garden twice when visiting.
 */
@SkyHanniModule
object NpcVisitorFix {
    // NPC name to a part of the title of the inventory the static NPC opens
    private val staticVisitors = mapOf(
        "Jacob" to "Jacob",
        "Anita" to "Anita",
        "Jeff" to "Manage Chips",
        "Pesthunter Phillip" to "Pesthunter",
        "Pesthunter Pamela" to "Pest Handbook",
        "Sam" to "Sam",
        "Carpenter" to "Carpenter",
    )

    /**
     * REGEX-TEST: §aChanging Barn skin to §r§fDefault§r§a!
     * REGEX-TEST: §aChanging Barn skin to §r§5Mansion Heights§r§a!
     */
    private val barnSkinChangePattern by RepoPattern.pattern(
        "garden.barn.skin.change",
        "§aChanging Barn skin to §r.*",
    )

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    fun onInventoryOpen(event: InventoryOpenEvent) {
        val name = staticVisitors.entries.firstOrNull { event.inventoryName.contains(it.value) }?.key ?: return
        val nearest = findNametags(name).firstOrNull { it.distanceToPlayer() < 3 } ?: return
        DelayedRun.runDelayed(200.milliseconds) {
            saveStaticVisitor(name, nearest)
        }
    }

    private fun saveStaticVisitor(name: String, entity: ArmorStand) {
        if (lastVisitorOpen.passedSince() < 1.seconds) return

        val storage = GardenApi.storage ?: return

        val location = entity.getLorenzVec()
        storage.npcVisitorLocations[name]?.let {
            if (it.distance(location) < 1) return
        }

        storage.npcVisitorLocations[name] = location
        ChatUtils.chat("Saved $name NPC location. Real $name visitors are now getting detected correctly.")
    }

    private var lastVisitorOpen = SimpleTimeMark.farPast()

    @HandleEvent
    private fun onVisitorOpen() {
        lastVisitorOpen = SimpleTimeMark.now()
    }

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        barnSkinChangePattern.matchMatcher(event.message) {
            GardenApi.storage?.npcVisitorLocations?.clear()
        }
    }

    fun findNametag(visitorName: String): ArmorStand? {
        val nametags = findNametags(visitorName)
        if (nametags.isEmpty()) return null

        if (visitorName !in staticVisitors) {
            return nametags[0]
        }

        val staticLocation = GardenApi.storage?.npcVisitorLocations?.get(visitorName) ?: return null

        for (entity in nametags.toMutableList()) {
            val distance = entity.distanceTo(staticLocation)
            if (distance < 3) {
                nametags.remove(entity)
            }
        }

        return nametags.firstOrNull()
    }

    private fun findNametags(visitorName: String): MutableList<ArmorStand> {
        return EntityUtils.getEntitiesInBoundingBox<ArmorStand>(GardenApi.barnArea) {
            it.name.string.removeColor() == visitorName
        }.toMutableList()
    }
}
