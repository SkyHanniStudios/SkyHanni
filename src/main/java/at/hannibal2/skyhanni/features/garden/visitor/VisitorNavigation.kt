package at.hannibal2.skyhanni.features.garden.visitor

import at.hannibal2.skyhanni.api.NpcApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierUtils
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.jsonobjects.repo.GardenJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.GardenVisitor
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.features.commands.WikiManager
import at.hannibal2.skyhanni.features.misc.pathfind.CrossIslandNavigation
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils

@SkyHanniModule
object VisitorNavigation {

    private data class VisitorNavigationData(
        val island: IslandType,
        val position: LorenzVec,
        val name: String,
    )

    private var visitors = emptyMap<IslandType, List<VisitorNavigationData>>()
    private var noPositionVisitors = emptySet<String>()

    private val currentIslandVisitors
        get() = visitors[SkyBlockUtils.currentIsland].orEmpty()

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        loadVisitors(event.getConstant<GardenJson>("Garden").visitors)
    }

    private fun loadVisitors(visitorsJson: Map<String, GardenVisitor>) {
        val otherVisitors = mutableSetOf<String>()

        visitors = visitorsJson.entries
            .mapNotNull { [name, visitor] ->
                val island = visitor.mode?.let(IslandType::getByIdOrNull)
                    ?: run {
                        otherVisitors += name
                        return@mapNotNull null
                    }

                val position = NpcApi.getNpcLocation(island, name)
                    ?: run {
                        otherVisitors += name
                        return@mapNotNull null
                    }

                VisitorNavigationData(
                    island = island,
                    position = position,
                    name = name,
                ).let { island to it }
            }
            .groupBy(
                keySelector = { it.first },
                valueTransform = { it.second },
            )

        noPositionVisitors = otherVisitors
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shvisitornav") {
            description = "Navigates to a visitor on the current or another island"
            category = USERS_ACTIVE

            argCallback(
                "visitor",
                BrigadierArguments.greedyString(),
                BrigadierUtils.dynamicSuggestionProvider {
                    currentIslandVisitors.map { it.name }
                },
            ) { name ->
                val visitor = currentIslandVisitors.firstOrNull {
                    it.name.equals(name, ignoreCase = true)
                }

                if (visitor != null) {
                    startNavigation(visitor)
                } else {
                    visitorNotFound(name)
                }
            }
        }

        event.registerBrigadier("shvisitornavall") {
            description = "Navigates to all visitors on the current island"
            category = USERS_ACTIVE

            simpleCallback {
                startAllNavigation()
            }
        }
    }

    private fun visitorNotFound(rawName: String) {
        val visitor = visitors.values
            .flatten()
            .firstOrNull {
                it.name.equals(rawName, ignoreCase = true)
            }

        if (visitor == null) {
            if (noPositionVisitors.none { it.equals(rawName, ignoreCase = true) }) {
                ChatUtils.userError("Visitor §a'$rawName' §ccould not be found.")
                return
            }

            ChatUtils.userError(
                "Visitor §a'$rawName' §cdoes not have a fixed location. " +
                    "Some visitors only appear under specific conditions."
            )
            WikiManager.sendWikiMessage(rawName, autoOpen = false)
            return
        }

        ChatUtils.chat(
            "§7Visitor §a'${visitor.name}' §7is at §a${visitor.island.displayName}§7."
        )

        startNavigation(visitor)
    }

    private fun startNavigation(visitor: VisitorNavigationData) {
        CrossIslandNavigation.navigateTo(
            island = visitor.island,
            position = visitor.position,
            label = visitor.name,
            nodeName = visitor.name,
            color = LorenzColor.DARK_PURPLE.toColor(),
        )
    }

    private fun startAllNavigation() {
        val island = SkyBlockUtils.currentIsland
        val islandVisitors = visitors[island].orEmpty()

        CrossIslandNavigation.navigateAll(
            island = island,
            positions = islandVisitors.map { it.position },
            targetName = "Visitor",
            color = LorenzColor.DARK_PURPLE.toColor(),
            onFinish = {
                ChatUtils.chat(
                    "Reached all ${StringUtils.pluralize(
                        islandVisitors.size,
                        "§aVisitor",
                        withNumber = true,
                    )}§e."
                )
            },
        )
    }
}
