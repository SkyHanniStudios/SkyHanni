package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.events.MouseClickType
import at.hannibal2.skyhanni.test.RecordedItemTest.Companion.fixture
import at.hannibal2.skyhanni.test.recorder.RecordSubject
import at.hannibal2.skyhanni.test.recorder.RecordTypes
import at.hannibal2.skyhanni.test.recorder.RecordedFrame
import at.hannibal2.skyhanni.test.recorder.RecordedItem
import at.hannibal2.skyhanni.test.recorder.RecordedPart
import at.hannibal2.skyhanni.test.recorder.SkinRecordType
import at.hannibal2.skyhanni.utils.SkinVariantAxis
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(BootstrapExtension::class)
class RecordTypesTest {

    private fun skin(id: String) = RecordTypes.classify(fixture(id)) ?: error("$id is not classified")

    private fun entry(name: String, lastLine: String) = RecordedItem(
        slot = 0,
        minecraftId = "minecraft:player_head",
        displayName = name,
        lore = listOf("§7Preview this variant.", lastLine),
        cleanLore = "Preview this variant. $lastLine",
    )

    @Test
    fun unanimatedAndNonSkinsAreNotClassified() {
        assertNull(RecordTypes.classify(fixture("DIVER_FROZEN")))
        assertNull(RecordTypes.classify(entry("§aGold", "Click to preview!")))
    }

    @Test
    fun skinGroups() {
        assertEquals(SkinRecordType.PET_SKIN, skin("PET_SKIN_WOLF_SPIRIT").group)
        assertEquals(SkinRecordType.HELMET_SKIN, skin("MAGMA_LORD_POLAR_LORD").group)
        assertEquals(SkinRecordType.DEPLOYABLE_SKIN, skin("GEM_FLUX").group)
    }

    @Test
    fun selectableSkinsCountTheirVariants() {
        val expected = mapOf(
            "PET_SKIN_GOLDEN_DRAGON_BABY" to 19,
            "PET_SKIN_GOLDEN_DRAGON_SWAP_PLUSHIE" to 15,
            "MAGMA_LORD_POLAR_LORD" to 19,
            "DOUBLE_GUMBALL_FLUX" to 16,
        )
        for ([id, count] in expected) {
            assertTrue(skin(id).selectable, id)
            assertEquals(count, skin(id).variantCount, id)
        }
    }

    @Test
    fun worldAxisSkinsCountTheAxisVariants() {
        for (id in listOf("PET_SKIN_WOLF_SPIRIT", "PET_SKIN_SNOWMAN_COOKIE_SANDWICH", "BLOOD_MOON_FISH_ORB")) {
            assertEquals(SkinVariantAxis.DAY_NIGHT, skin(id).axis, id)
            assertEquals(2, skin(id).variantCount, id)
        }
    }

    @Test
    fun animatedSkinWithoutVariantsHasOne() {
        val gem = skin("GEM_FLUX")
        assertNull(gem.axis)
        assertFalse(gem.selectable)
        assertEquals(1, gem.variantCount)
    }

    @Test
    fun previewClickFollowsTheHint() {
        val item = fixture("DIVER_FROZEN")
        assertTrue(SkinRecordType.isPreviewClick(item, MouseClickType.RIGHT_CLICK))
        assertFalse(SkinRecordType.isPreviewClick(item, MouseClickType.LEFT_CLICK))
        assertFalse(SkinRecordType.isPreviewClick(fixture("GEM_FLUX"), MouseClickType.RIGHT_CLICK))
    }

    @Test
    fun variantEntriesAreFoundByTheirLastLine() {
        val open = entry("§aGold", "Click to preview!")
        val selected = entry("§cRed", "Selected!")
        assertTrue(SkinRecordType.isVariantEntry(open))
        assertFalse(SkinRecordType.isSelectedEntry(open))
        assertTrue(SkinRecordType.isSelectedEntry(selected))
        assertFalse(SkinRecordType.isVariantEntry(fixture("DIVER_FROZEN")))
    }

    @Test
    fun subjectIsCompleteWhenEveryPartIsSure() {
        val sure = RecordedPart(listOf(RecordedFrame("a", 2)), loops = 3, sure = 1.0)
        val unsure = RecordedPart(listOf(RecordedFrame("a", 2)), loops = 1, sure = 0.5)
        assertTrue(RecordSubject("SKIN", "PET_SKIN", "X", "DAY", listOf(sure)).complete)
        assertFalse(RecordSubject("SKIN", "PET_SKIN", "X", "DAY", listOf(sure, unsure)).complete)
        assertFalse(RecordSubject("SKIN", "PET_SKIN", "X", "DAY", emptyList()).complete)
    }
}
