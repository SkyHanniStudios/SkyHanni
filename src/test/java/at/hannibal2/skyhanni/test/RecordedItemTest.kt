package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.test.recorder.RecordedItem
import at.hannibal2.skyhanni.utils.json.fromJson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(BootstrapExtension::class)
class RecordedItemTest {

    @Test
    fun jsonRoundTrip() {
        for (id in FIXTURE_IDS) {
            val item = fixture(id)
            assertEquals(item, TestExportTools.gson.fromJson<RecordedItem>(TestExportTools.gson.toJson(item)), id)
        }
    }

    @Test
    fun fixturesCarryTheirId() {
        for (id in FIXTURE_IDS) {
            val item = fixture(id)
            assertEquals(id, item.internalName)
            assertEquals(id, item.extraAttributes["id"])
            assertFalse(item.filler, id)
        }
    }

    @Test
    fun cleanNameDropsColorCodes() {
        assertEquals("Baby Golden Dragon Skin", fixture("PET_SKIN_GOLDEN_DRAGON_BABY").cleanName)
    }

    companion object {
        val FIXTURE_IDS = listOf(
            "PET_SKIN_GOLDEN_DRAGON_BABY",
            "PET_SKIN_GOLDEN_DRAGON_SWAP_PLUSHIE",
            "PET_SKIN_WOLF_SPIRIT",
            "PET_SKIN_SNOWMAN_COOKIE_SANDWICH",
            "MAGMA_LORD_POLAR_LORD",
            "DIVER_FROZEN",
            "GEM_FLUX",
            "BLOOD_MOON_FISH_ORB",
            "DOUBLE_GUMBALL_FLUX",
        )

        fun fixture(id: String): RecordedItem = TestExportTools.getTestData(TestExportTools.Recorder, id)
    }
}
