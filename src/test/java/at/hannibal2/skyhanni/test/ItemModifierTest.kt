package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.utils.ItemUtils.extraAttributes
import at.hannibal2.skyhanni.utils.ItemUtils.hasEnchantGlint
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalNames
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getAttributes
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getForagingBoosters
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHotPotatoCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHypixelEnchantments
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getItemUuid
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getReforgeModifier
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getRune
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasArtOfPeace
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasAttributes
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.isRecombobulated
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.Items
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNull
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(BootstrapExtension::class)
class ItemModifierTest {

    @Test
    fun testUpgradeLevelMasterStars() {
        val itemStack = TestExportTools.getTestData(TestExportTools.Item, "10starnecronhead")
        assert(!itemStack.isRecombobulated())
        assert(itemStack.getReforgeModifier() == "ancient")
        assert(itemStack.getItemUuid() == "2810b7fe-33af-4dab-bb41-b4815f5847af")
        assert(itemStack.hasEnchantGlint())
        assert(itemStack.getHotPotatoCount() == 15)
        assert(itemStack.getHypixelEnchantments()?.size == 11)
        assert(itemStack.hasArtOfPeace())
        //assert(itemStack.getDungeonStarCount() == 10)
    }

    @Test
    fun `enchantments are null only without the tag`() {
        assertNull(createStack().getHypixelEnchantments())
        assertEquals(emptyMap<String, Int>(), createStack("enchantments").getHypixelEnchantments())

        val stack = createStack("enchantments", "efficiency" to 5, "champion" to 10)
        assertEquals(mapOf("efficiency" to 5, "champion" to 10), stack.getHypixelEnchantments())
    }

    @Test
    fun `attributes are uppercase and sorted by name`() {
        assertFalse(createStack().hasAttributes())
        assertTrue(createStack("attributes").hasAttributes())

        val stack = createStack("attributes", "veteran" to 1, "mana_pool" to 2)
        assertEquals(listOf("MANA_POOL" to 2, "VETERAN" to 1), stack.getAttributes())
    }

    @Test
    fun `rune is null without an entry`() {
        assertNull(createStack().getRune())
        assertNull(createStack("runes").getRune())

        val stack = createStack("runes", "axe_fading_white" to 1)
        assertEquals("AXE_FADING_WHITE_RUNE;1".toInternalName(), stack.getRune())
    }

    @Test
    fun `foraging boosters contain every tier up to the current one`() {
        assertNull(createStack().getForagingBoosters())
        assertEquals(emptyList<NeuInternalName>(), createStack("booster_tiers").getForagingBoosters())

        val sweep = createStack("booster_tiers", "sweep" to 2)
        assertEquals(listOf("SWEEP_BOOSTER", "SWEEP_BOOSTER_UNCOMMON").toInternalNames(), sweep.getForagingBoosters())

        val huntingWisdom = createStack("booster_tiers", "hunting_wisdom" to 1)
        assertEquals(listOf("HUNTING_WISDOM_BOOSTER_COMMON").toInternalNames(), huntingWisdom.getForagingBoosters())
    }

    private fun createStack(label: String? = null, vararg entries: Pair<String, Int>): SafeItemStack {
        val attributes = CompoundTag()
        if (label != null) {
            val compound = CompoundTag()
            entries.forEach { compound.putInt(it.first, it.second) }
            attributes.put(label, compound)
        }
        return SafeItemStack(Items.STICK).also { it.extraAttributes = attributes }
    }
}
