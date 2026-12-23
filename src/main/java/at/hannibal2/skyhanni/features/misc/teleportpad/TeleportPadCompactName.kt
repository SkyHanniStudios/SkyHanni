package at.hannibal2.skyhanni.features.misc.teleportpad

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.entity.EntityNameTagRenderEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.decoration.ArmorStand

@SkyHanniModule
object TeleportPadCompactName {
    private val patternGroup = RepoPattern.group("misc.teleportpad")

    @RegexTest("§a✦ §aWarp To §9Blue")
    private val namePattern by patternGroup.pattern(
        "name",
        "§.✦ §aWarp To (?<name>.*)",
    )

    @RegexTest("§c✦ §cNo Destination")
    private val noNamePattern by patternGroup.pattern(
        "noname",
        "§.✦ §cNo Destination",
    )

    private val config get() = SkyHanniMod.feature.misc.teleportPad

    @HandleEvent(priority = HandleEvent.HIGH, onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onCheckRender(event: EntityRenderCheckEvent<ArmorStand>) {
        if (!config.compactName) return
        if (noNamePattern.matches(event.entity.name.formattedTextCompatLessResets())) event.cancel()
    }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onEntityNameTagRender(event: EntityNameTagRenderEvent<ArmorStand>) {
        if (!config.compactName) return
        namePattern.matchMatcher(event.entity.name.formattedTextCompatLessResets()) {
            event.chatComponent = Component.literal(group("name"))
        }
    }
}
