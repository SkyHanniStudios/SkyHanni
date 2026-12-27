package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.data.menu.MenuInput
import at.hannibal2.skyhanni.data.menu.MenuOutput
import at.hannibal2.skyhanni.data.menu.MenuSlotChange
import at.hannibal2.skyhanni.data.menu.MenuState
import at.hannibal2.skyhanni.data.menu.MenuStep
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MenuStateTest {

    private val open = MenuInput.Open(windowId = 7, title = "Menu", menuType = "generic_9x1", slotCount = 9)
    private val content = MenuInput.Content(7, listOf("a", "b"))

    private fun reduceAll(vararg inputs: MenuInput<String>): MenuStep<String> =
        inputs.foldIndexed(MenuStep(MenuState(), emptyList())) { tick, (val state, val outputs), input ->
            val [nextState, nextOutputs] = state.reduce(input, clientTick = 1, serverTick = tick)
            MenuStep(nextState, outputs + nextOutputs)
        }

    @Test
    fun contentOpensWithWindowSlotsOnly() {
        val (state, outputs) = reduceAll(open, MenuInput.Content(7, List(45) { "x" }))
        assertEquals(9, (outputs.single() as MenuOutput.Opened).snapshot.items.size)
        assertTrue(state.opened)
    }

    @Test
    fun openAloneIsSilent() {
        val (state, outputs) = reduceAll(open)
        assertTrue(outputs.isEmpty())
        assertFalse(state.opened)
    }

    @Test
    fun slotInputsGiveOneRecordEach() {
        val [state, outputs] = reduceAll(open, content, MenuInput.Slot(7, 0, "c"), MenuInput.Slot(7, 1, null))
        val records = outputs.drop(1).map { (it as MenuOutput.Changed).record }
        assertEquals(listOf(MenuSlotChange(0, "a", "c")), records[0].changes)
        assertEquals(listOf(MenuSlotChange(1, "b", null)), records[1].changes)
        assertEquals(mapOf(0 to "c"), state.snapshot?.items)
    }

    @Test
    fun secondContentRecordsOnlyChangedSlots() {
        (val outputs) = reduceAll(open, content, MenuInput.Content(7, listOf("a", null, "c")))
        (val full, val changes) = (outputs.last() as MenuOutput.Changed).record
        assertTrue(full)
        assertEquals(listOf(MenuSlotChange(1, "b", null), MenuSlotChange(2, null, "c")), changes)
    }

    @Test
    fun otherWindowsAndSlotsAreIgnored() {
        val ignored = arrayOf(MenuInput.Slot(7, 9, "x"), MenuInput.Slot(8, 0, "x"), MenuInput.Content(8, listOf("x")))
        val [state, outputs] = reduceAll(open, content, *ignored)
        assertEquals(1, outputs.size)
        assertEquals(mapOf(0 to "a", 1 to "b"), state.snapshot?.items)
    }

    @Test
    fun slotBeforeContentIsSilent() {
        val [_, outputs] = reduceAll(open, MenuInput.Slot(7, 3, "d"), content)
        assertEquals(mapOf(0 to "a", 1 to "b"), (outputs.single() as MenuOutput.Opened).snapshot.items)
    }

    @Test
    fun closeAndReopenCloseTheOpenedMenu() {
        val [closed, closeOutputs] = reduceAll(open, content, MenuInput.Close)
        assertTrue(closeOutputs.last() is MenuOutput.Closed)
        assertNull(closed.snapshot)

        val [reopened, reopenOutputs] = reduceAll(open, content, open.copy(windowId = 8, title = "Next"))
        assertEquals("Menu", (reopenOutputs.last() as MenuOutput.Closed).snapshot.title)
        assertEquals("Next", reopened.snapshot?.title)

        assertTrue(reduceAll(open, MenuInput.Close).outputs.isEmpty())
    }
}
