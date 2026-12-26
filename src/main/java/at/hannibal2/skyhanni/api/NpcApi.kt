package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.IslandTypeTag
import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.data.model.graph.GraphNodeTag
import at.hannibal2.skyhanni.data.repo.SkyHanniRepoManager
import at.hannibal2.skyhanni.events.DialogueResponseSentEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketSentEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket
import net.minecraft.resources.Identifier
import java.util.Optional

@SkyHanniModule
object NpcApi {
    private val patternGroup = RepoPattern.group("npc-api")

    /**
     * REGEX-TEST: skyblock:dialogue_response
     */
    private val dialogueResponseIdPattern by patternGroup.pattern(
        "dialogue.response",
        "skyblock:dialogue_response"
    )

    @HandleEvent(onlyOnSkyblock = true)
    private fun onCustomClickPacketSent(event: PacketSentEvent) {
        val packet = event.packet as? ServerboundCustomClickActionPacket ?: return
        if (!dialogueResponseIdPattern.matches(packet.id().toString())) return

        val [npcId, responseKey] = packet.payload()
            .flatMap { it.asCompound() }
            ?.map {
                it.getString("npcId").orElse(null) to
                    it.getString("responseKey").orElse(null)
            }?.orElse(null) ?: return

        if (npcId == null || responseKey == null) return

        if (DialogueResponseSentEvent(npcId, responseKey).post().isCancelled) {
            event.cancel()
        }
    }

    fun sendNpcResponse(npcId: String, responseKey: String) {
        val optionTag = CompoundTag()
        optionTag.putString("npcId", npcId)
        optionTag.putString("responseKey", responseKey)

        MinecraftCompat.localPlayerOrNull?.connection?.send(
            ServerboundCustomClickActionPacket(Identifier.parse(dialogueResponseIdPattern.toString()), Optional.of(optionTag))
        )
    }

    private var npcRepoData: Map<IslandType, Map<String, LorenzVec>> = emptyMap()

    fun getNpcLocation(island: IslandType, npcName: String): LorenzVec? {
        val npcs = getAllNpcs()
        return npcs[island]?.entries
            ?.firstOrNull { it.key.equals(npcName, ignoreCase = true) }
            ?.value
    }

    fun getAllNpcs(): Map<IslandType, Map<String, LorenzVec>> = npcRepoData

    private val npcLoadCoroutine = CoroutineSettings("repo npc load")

    @HandleEvent(priority = HandleEvent.HIGH)
    private fun onRepoReload() {
        npcLoadCoroutine.launch {
            if (npcRepoData.isNotEmpty()) return@launch
            npcRepoData = loadShNpcs()
        }
    }

    private suspend fun loadShNpcs(): Map<IslandType, Map<String, LorenzVec>> {
        val shNpcs = mutableMapOf<IslandType, MutableMap<String, LorenzVec>>()

        val islands = mutableMapOf<String, IslandType>()
        for (islandType in IslandType.entries) {
            if (islandType in IslandTypeTag.NO_FIXED_NPC_LOCATIONS) continue
            islands[islandType.name] = islandType
        }
        islands["GLACITE_TUNNELS"] = IslandType.DWARVEN_MINES

        for ([name, type] in islands) {
            val graph = runCatching {
                SkyHanniRepoManager.getRepoDataAsync<Graph>(
                    "constants/island_graphs", name, gson = Graph.gson,
                )
            }.getOrElse {
                continue
            }

            val npcs = mutableMapOf<String, LorenzVec>()
            for (node in graph) {
                if (node.hasTag(GraphNodeTag.NPC)) {
                    val name = node.name ?: error("name is null for npc node at ${node.position} in island $name")
                    npcs[name] = node.position
                }
            }
            if (npcs.isNotEmpty()) {
                shNpcs.getOrPut(type) { mutableMapOf() }.putAll(npcs)
            }
        }
        return shNpcs
    }
}
