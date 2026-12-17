package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.api.enoughupdates.ItemResolutionQuery
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.NeuAttributeShardData
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.NeuAttributeShardJson
import at.hannibal2.skyhanni.features.inventory.attribute.AttributeShardsData
import at.hannibal2.skyhanni.features.inventory.attribute.AttributeShardsData.storageKey
import at.hannibal2.skyhanni.features.inventory.attribute.AttributeShardsData.syphonedAtTier
import at.hannibal2.skyhanni.features.inventory.attribute.HuntingBoxPages
import at.hannibal2.skyhanni.features.inventory.attribute.ShardInventory
import at.hannibal2.skyhanni.features.inventory.attribute.ShardName.Companion.toShardName
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class AttributeShardProgressTest {

    private val costs = listOf(1, 3, 5)

    private val packrat = "ATTRIBUTE_SHARD_FIESTA_FORTUNE;1".toInternalName()
    private val chameleon = "ATTRIBUTE_SHARD_REPTILOID;1".toInternalName()

    private val packratData = NeuAttributeShardData(
        bazaarName = "SHARD_PACKRAT_SKULL".toInternalName(),
        displayName = "Packrat",
        rarity = LorenzRarity.UNCOMMON,
        internalName = packrat,
        abilityName = "Fiesta Fortune",
        family = emptyList(),
        alignment = "Forest",
        shardId = "U73",
    )

    private fun withMenuShards(check: AttributeShardsData.() -> Unit) {
        val chameleonData = packratData.copy(
            bazaarName = "SHARD_CHAMELEON".toInternalName(),
            displayName = "Chameleon",
            internalName = chameleon,
            rarity = LorenzRarity.LEGENDARY,
            abilityName = "Reptiloid",
            shardId = "L4",
        )
        val repo = NeuAttributeShardJson(emptyMap(), listOf("SHARD_CHAMELEON".toInternalName()), listOf(packratData, chameleonData))
        try {
            AttributeShardsData.loadShardData(repo)
            AttributeShardsData.check()
        } finally {
            AttributeShardsData.loadShardData(NeuAttributeShardJson(emptyMap(), emptyList(), emptyList()))
        }
    }

    @Test
    fun `Packrat source ID takes precedence over a different known ability`() = withMenuShards {
        assertEquals(packrat, resolveMenuShardInternalName("Reptiloid I", listOf("Source: Packrat Shard (U73)")))
        assertEquals(packrat, resolveMenuShardInternalName("Reptiloid I", listOf("Source: Chameleon Shard (U73)")))
    }

    @Test
    fun `display and Bazaar names resolve to the same Packrat item`() = withMenuShards {
        assertEquals(packrat, ItemResolutionQuery.attributeNameToInternalName("Packrat".toShardName()))
        assertEquals(packrat, ItemResolutionQuery.attributeNameToInternalName("Packrat Skull".toShardName()))
    }

    @Test
    fun `current inventory only counts shards with levels`() = withMenuShards {
        val items = setOf(packrat, chameleon, "ARROW".toInternalName())
        assertEquals(setOf(packrat), items.filterTo(mutableSetOf(), this::isTrackedShard))
    }

    @Test
    fun `only current inventory uses the latest page even after toggling the filter`() {
        val inventory = ShardInventory()
        inventory.submit(setOf(packrat))
        assertTrue(inventory.poll())
        assertEquals(setOf(packrat), inventory.filter(true))
        assertNull(inventory.filter(false))

        inventory.submit(setOf(packrat))
        inventory.submit(emptySet())
        assertTrue(inventory.poll())
        assertTrue(inventory.filter(true)?.isEmpty() == true)
        assertFalse(inventory.poll())
    }

    @Test
    fun `revisiting a Hunting Box page replaces its previous contents`() {
        val pages = HuntingBoxPages()
        assertNull(pages.update(1, 2, setOf(packrat)))
        assertEquals(setOf(packrat, chameleon), pages.update(2, 2, setOf(chameleon)))
        assertEquals(setOf(packrat), pages.update(2, 2, emptySet()))
        assertNull(pages.update(1, 2, emptySet()))
    }

    @Test
    fun `a search or page count change invalidates earlier Hunting Box pages`() {
        val pages = HuntingBoxPages()
        assertNull(pages.update(1, 2, setOf(packrat)))
        pages.clear()
        assertNull(pages.update(2, 2, emptySet()))
        assertNull(pages.update(1, 3, setOf(packrat)))
        assertNull(pages.update(2, 2, emptySet()))
    }

    @Test
    fun `Hunting Box accepts both tier formats for the matching ability`() {
        val ability = "Diurnal Animal"
        assertEquals(5, AttributeShardsData.readHuntingBoxTier(listOf("Diurnal Animal V (Foraging)"), ability))
        assertEquals(5, AttributeShardsData.readHuntingBoxTier(listOf("Diurnal Animal 5 (Foraging)"), ability))
        assertNull(AttributeShardsData.readHuntingBoxTier(listOf("Something else (Foraging)", "Owned: 1 Shard"), ability))
    }

    @Test
    fun `Packrat before its first syphon is distinct from an entry with no level data`() {
        val ability = "Fiesta Fortune"
        val owned = listOf("Owned: 1 Shard", "Syphon 1 more to level up!")
        assertNull(AttributeShardsData.readHuntingBoxTier(owned, ability))
        assertEquals(0, AttributeShardsData.readHuntingBoxTier(owned + "Fiesta Fortune (Mining)", ability))
    }

    @Test
    fun `an explicit maxed line is enough to identify the last tier`() {
        assertEquals(10, AttributeShardsData.readHuntingBoxTier(listOf("Attribute Maxed!"), "Fiesta Fortune"))
    }

    @Test
    fun `only explicit Yes and No lines change the shard state`() {
        assertEquals(true, AttributeShardsData.readAttributeEnabled(listOf("Fiesta Fortune", "Enabled: Yes")))
        assertEquals(false, AttributeShardsData.readAttributeEnabled(listOf("Enabled: No")))
        assertNull(AttributeShardsData.readAttributeEnabled(listOf("Fiesta Fortune")))
    }

    @Test
    fun `missing progress uses the current tier`() {
        assertEquals(0, syphonedAtTier(costs, 0, null))
        assertEquals(4, syphonedAtTier(costs, 2, null))
    }

    @Test
    fun `remaining shards are subtracted from the next threshold`() {
        assertEquals(6, syphonedAtTier(costs, 2, 3))
        assertEquals(9, syphonedAtTier(costs, 2, 0))
    }

    @Test
    fun `max tier uses the full total`() {
        assertEquals(9, syphonedAtTier(costs, 3, null))
        assertEquals(9, syphonedAtTier(costs, 3, 0))
    }

    @Test
    fun `inconsistent progress is ignored`() {
        assertNull(syphonedAtTier(costs, 4, null))
        assertNull(syphonedAtTier(costs, 2, 6))
    }

    @Test
    fun `Rainbug without a Bazaar name gets a storage key from its display name`() {
        val rainbug = packratData.copy(bazaarName = "".toInternalName(), displayName = "Rainbug")
        assertEquals("SHARD_RAINBUG".toInternalName(), rainbug.storageKey)
    }

    @Test
    fun `Packrat keeps its Bazaar key and unlocks after the first syphon`() {
        val uncommon = listOf(1, 2, 3, 4, 5, 6, 7, 8, 12, 16)
        val bazaarName = "SHARD_PACKRAT_SKULL".toInternalName()
        assertEquals(bazaarName, packratData.storageKey)
        assertEquals(0, syphonedAtTier(uncommon, 0, 1))
        assertEquals(1, syphonedAtTier(uncommon, 1, 2))
    }

    @Test
    fun `Groundhog V with four shards remaining keeps its partial progress`() {
        val common = listOf(1, 3, 5, 6, 7, 8, 10, 14, 18, 24)
        assertEquals(26, syphonedAtTier(common, 5, 4))
        assertEquals(22, syphonedAtTier(common, 5, null))
    }
}
