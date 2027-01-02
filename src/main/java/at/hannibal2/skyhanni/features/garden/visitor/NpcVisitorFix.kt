package at.hannibal2.skyhanni.features.garden.visitor

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.garden.visitor.VisitorConfig.HighlightMode
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.features.garden.GardenApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.LocationUtils.distanceTo
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Fixing the visitor detection problem with NPCs like Jacob and Jeff, as those are on the garden twice when visiting.
 */
@SkyHanniModule
object NpcVisitorFix {
    private val staticVisitors = setOf("Jacob", "Anita", "Jeff", "Phillip", "Pamela", "Sam")

    /**
     * REGEX-TEST: §aChanging Barn skin to §r§fDefault§r§a!
     * REGEX-TEST: §aChanging Barn skin to §r§5Mansion Heights§r§a!
     */
    private val barnSkinChangePattern by RepoPattern.pattern(
        "garden.barn.skin.change",
        "§aChanging Barn skin to §r.*",
    )

    private data class NametagPosition(val location: LorenzVec, val since: SimpleTimeMark)

    // Name tags that could belong to a permanent NPC, and since when they have not moved
    private val possibleStatic = mutableMapOf<String, NametagPosition>()

    private var lastNoWidgetWarningTime = SimpleTimeMark.farPast()

    /**
     *While no visitor has the same name, the only name tag belongs to the permanent NPC.
     */
    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onSecondPassed() {
        if (!GardenApi.onBarnPlot) {
            possibleStatic.clear()
            return
        }
        // Without the tab list, we don't know which visitors are here
        if (!TabWidget.VISITORS.isActive) {
            possibleStatic.clear()
            warnMissingWidget()
            return
        }

        val visitors = VisitorApi.getVisitors().map { it.visitorName.removeColor() }
        for (name in staticVisitors) {
            val location = findNametags(name).singleOrNull()?.getLorenzVec()
            if (location == null || name in visitors) {
                possibleStatic.remove(name)
                continue
            }

            val position = possibleStatic[name]
            if (position == null || position.location.distance(location) > 1) {
                possibleStatic[name] = NametagPosition(location, SimpleTimeMark.now())
            } else if (position.since.passedSince() > 10.seconds) {
                saveStaticVisitor(name, location)
            }
        }
    }

    private fun warnMissingWidget() {
        if (VisitorApi.config.highlightStatus == HighlightMode.DISABLED) return
        // The widget needs a few seconds to load
        if (SkyBlockUtils.lastWorldSwitch.passedSince() < 10.seconds) return
        if (lastNoWidgetWarningTime.passedSince() < 1.minutes) return
        val name = staticVisitors.firstOrNull { findNametags(it).size > 1 } ?: return

        lastNoWidgetWarningTime = SimpleTimeMark.now()
        ChatUtils.clickableChat(
            "§cCannot tell the visitor $name apart from the permanent NPC! Open /widget and enable the Visitors Widget.",
            onClick = HypixelCommands::widget,
            "§eClick to run /widget!",
            replaceSameMessage = true,
        )
    }

    @HandleEvent
    private fun onWorldChange() {
        possibleStatic.clear()
    }

    private fun saveStaticVisitor(name: String, location: LorenzVec) {
        val storage = GardenApi.storage ?: return

        storage.npcVisitorLocations[name]?.let {
            if (it.distance(location) < 1) return
        }

        storage.npcVisitorLocations[name] = location
        ChatUtils.debug("Saved $name NPC location. Real $name visitors are now getting detected correctly.")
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
