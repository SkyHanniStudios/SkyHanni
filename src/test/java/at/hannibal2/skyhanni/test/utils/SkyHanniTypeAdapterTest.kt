package at.hannibal2.skyhanni.test.utils

import at.hannibal2.skyhanni.config.commands.brigadier.arguments.ComponentArgumentType
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteLeaderboardMode
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteLeaderboardType
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.FarmingWeight
import at.hannibal2.skyhanni.data.jsonobjects.other.NbtBoolean
import at.hannibal2.skyhanni.data.jsonobjects.other.HypixelApiTrophyFish
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.recipe.NeuRecipeComponent
import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFish
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.recipe.NeuRecipeComponent
import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.features.garden.CropType
import at.hannibal2.skyhanni.features.garden.pests.PestType
import at.hannibal2.skyhanni.features.misc.update.ModrinthVersionType
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.Stopwatch
import at.hannibal2.skyhanni.utils.json.BaseGsonBuilder
import at.hannibal2.skyhanni.utils.json.SimpleStringTypeAdapter
import at.hannibal2.skyhanni.utils.system.ModVersion
import com.google.gson.JsonSyntaxException
import com.google.gson.reflect.TypeToken
import com.mojang.brigadier.StringReader
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.seconds

class SkyHanniTypeAdapterTest {

    private val gson = BaseGsonBuilder.gson().create()

    @AfterEach
    fun clearEnumReplacements() {
        SimpleStringTypeAdapter.enumReplacementMap.clear()
    }

    @Test
    fun `modrinth version type reads lowercase api value`() {
        assertEquals(ModrinthVersionType.RELEASE, gson.fromJson("\"release\"", ModrinthVersionType::class.java))
    }

    @Test
    fun `unknown island type is written back unchanged`() {
        val island = gson.fromJson("\"FUTURE_ISLAND\"", IslandType::class.java)

        assertEquals(IslandType.UNKNOWN, island)
        assertEquals("\"FUTURE_ISLAND\"", gson.toJson(island))
    }

    @Test
    fun `trophy rarity reads lowercase elite reward`() {
        assertEquals(TrophyRarity.BRONZE, gson.fromJson("\"bronze\"", TrophyRarity::class.java))
    }

    @Test
    fun `graph reads repo object format`() {
        val graph = gson.fromJson("""{"1":{"Position":"1.0:2.0:3.0"}}""", Graph::class.java)

        assertEquals(LorenzVec(1.0, 2.0, 3.0), graph.single().position)
    }

    @Test
    fun `graph writes as object`() {
        val graph = gson.fromJson("""{"1":{"Position":"1.0:2.0:3.0"}}""", Graph::class.java)

        assertTrue(gson.toJson(graph, Graph::class.java).trimStart().startsWith("{"))
    }

    @Test
    fun `time mark writes as number`() {
        assertEquals("1700000000000", gson.toJson(SimpleTimeMark(1_700_000_000_000), SimpleTimeMark::class.java))
    }

    @Test
    fun `time mark rejects garbage`() {
        assertThrows(NumberFormatException::class.java) {
            val _ = gson.fromJson("\"abc\"", SimpleTimeMark::class.java)
        }
    }

    @Test
    fun `elite leaderboard storage keys round trip`() {
        val stored = mapOf<EliteLeaderboardType, Int>(
            EliteLeaderboardType.Weight(FarmingWeight.FARMING_WEIGHT, EliteLeaderboardMode.ALL_TIME) to 1,
            EliteLeaderboardType.Crop(CropType.WHEAT, EliteLeaderboardMode.MONTHLY) to 2,
            EliteLeaderboardType.Pest(PestType.BEETLE, EliteLeaderboardMode.ALL_TIME) to 3,
            EliteLeaderboardType.Pest(null, EliteLeaderboardMode.MONTHLY) to 4,
        )
        val type = object : TypeToken<Map<EliteLeaderboardType, Int>>() {}.type

        assertEquals(stored, gson.fromJson<Map<EliteLeaderboardType, Int>>(gson.toJson(stored, type), type))
    }

    @Test
    fun `hypixel trophy fish reads api object`() {
        val json = """{"total_caught":5,"blobfish":4,"blobfish_bronze":3,"blobfish_silver":1,"last_caught":"blobfish_bronze"}"""
        val trophyFish = gson.fromJson(json, HypixelApiTrophyFish::class.java)
        val blobfish = trophyFish.caught.getValue(TrophyFish.BLOBFISH)

        assertEquals(5, trophyFish.totalCaught)
        assertEquals(4, blobfish.totalCaught)
        assertEquals(3, blobfish.tierCaught[TrophyRarity.BRONZE])
        assertEquals(1, blobfish.tierCaught[TrophyRarity.SILVER])
    }

    @Test
    fun `component argument parses json`() {
        val component = ComponentArgumentType.component(allowPlainText = true).parse(StringReader("""{"text":"hi","bold":true}"""))

        assertEquals("hi", component.string)
        assertTrue(component.style.isBold)
    }

    @Test
    fun `component argument keeps plain text`() {
        val component = ComponentArgumentType.component(allowPlainText = true).parse(StringReader("hello world"))

        assertEquals("hello world", component.string)
    }

    private inline fun <reified T : Any> assertRoundTrip(json: String, value: T) {
        assertEquals(json, gson.toJson(value, T::class.java))
        assertEquals(value, gson.fromJson(json, T::class.java))
    }

    @Test
    fun `adaptable types round trip`() {
        assertRoundTrip("\"ENCHANTED_DIAMOND\"", "ENCHANTED_DIAMOND".toInternalName())
        assertRoundTrip("\"1.0:2.0:3.0\"", LorenzVec(1.0, 2.0, 3.0))
        assertRoundTrip("\"1.2.3\"", ModVersion(1, 2, 3))
        assertRoundTrip("\"1b\"", NbtBoolean(true))
        assertRoundTrip("\"0b\"", NbtBoolean(false))
    }

    @Test
    fun `internal name works as map key`() {
        val stored = mapOf("ENCHANTED_DIAMOND".toInternalName() to 1)
        val type = object : TypeToken<Map<NeuInternalName, Int>>() {}.type

        assertEquals(stored, gson.fromJson<Map<NeuInternalName, Int>>(gson.toJson(stored, type), type))
    }

    @Test
    fun `stopwatch keeps its duration`() {
        val json = gson.toJson(Stopwatch(5.seconds))

        assertEquals("\"5000\"", json)
        assertEquals(5.seconds, gson.fromJson(json, Stopwatch::class.java).getDuration())
    }

    @Test
    fun `recipe component reads name and count`() {
        assertEquals(
            NeuRecipeComponent("ENCHANTED_DIAMOND".toInternalName(), 3),
            gson.fromJson("\"ENCHANTED_DIAMOND:3\"", NeuRecipeComponent::class.java),
        )
        assertEquals(NeuRecipeComponent(null, 0), gson.fromJson("\"\"", NeuRecipeComponent::class.java))
    }

    @Test
    fun `adaptable types reject objects and arrays`() {
        for (json in listOf("""{"A":1}""", "[1]")) {
            assertThrows(JsonSyntaxException::class.java) {
                val _ = gson.fromJson(json, ModVersion::class.java)
            }
        }
    }
}
