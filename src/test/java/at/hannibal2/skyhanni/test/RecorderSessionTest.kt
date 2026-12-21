package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.data.menu.MenuSnapshot
import at.hannibal2.skyhanni.data.menu.RecordedItem
import at.hannibal2.skyhanni.test.recorder.MenuNode
import at.hannibal2.skyhanni.test.recorder.MenuTransition
import at.hannibal2.skyhanni.test.recorder.RecorderSession
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecorderSessionTest {

    private val button = item(slot = 11, name = "Seasonal Bundles")
    private val rootKey = MenuNode.key("Root", MENU_TYPE)
    private val nextKey = MenuNode.key("Next", MENU_TYPE)

    private fun item(slot: Int, name: String) = RecordedItem(
        slot = slot,
        minecraftId = "minecraft:chest",
        displayName = name,
        lore = emptyList(),
        cleanLore = "",
    )

    private fun menu(title: String, vararg items: RecordedItem) =
        MenuSnapshot(1, title, MENU_TYPE, 54, items.associateBy { it.slot }, sequence = 1, serverTick = 0)

    private fun session() = RecorderSession(SimpleTimeMark.farPast())

    @Test
    fun clickThenOpenIsATransition() {
        val session = session()
        session.recordOpen(menu("Root", button), tick = 0)
        session.recordClick(11, "LEFT_CLICK", button, tick = 5)
        session.recordOpen(menu("Next"), tick = 25)
        assertEquals(listOf(MenuTransition(rootKey, 11, "LEFT_CLICK", nextKey, button)), session.transitions)
    }

    @Test
    fun lateOpenIsNoTransition() {
        val session = session()
        session.recordOpen(menu("Root", button), tick = 0)
        session.recordClick(11, "LEFT_CLICK", button, tick = 5)
        session.recordOpen(menu("Next"), tick = 26)
        assertTrue(session.transitions.isEmpty())
        assertEquals(setOf(rootKey, nextKey), session.nodes.keys)
    }

    @Test
    fun closeBeforeOpenKeepsTheTransition() {
        val session = session()
        session.recordOpen(menu("Root", button), tick = 0)
        session.recordClick(11, "RIGHT_CLICK", button, tick = 1)
        session.recordClose()
        session.recordOpen(menu("Next"), tick = 3)
        assertEquals(rootKey, session.transitions.single().from)
    }

    @Test
    fun sameTitleIsOneNode() {
        val session = session()
        session.recordOpen(menu("Root", button), tick = 0)
        session.recordClose()
        session.recordOpen(menu("Root", button, item(12, "Other")), tick = 100)
        val node = session.nodes.values.single()
        assertEquals(listOf(button), node.first)
        assertEquals(2, node.latest.size)
    }

    @Test
    fun repeatedClickIsOneTransition() {
        val session = session()
        repeat(2) { round ->
            session.recordOpen(menu("Root", button), tick = round * 100)
            session.recordClick(11, "LEFT_CLICK", button, tick = round * 100 + 1)
            session.recordOpen(menu("Next"), tick = round * 100 + 2)
        }
        assertEquals(1, session.transitions.size)
    }

    @Test
    fun clickWithoutMenuIsDropped() {
        val session = session()
        session.recordClick(11, "LEFT_CLICK", button, tick = 0)
        session.recordOpen(menu("Root", button), tick = 1)
        assertTrue(session.transitions.isEmpty())
    }

    @Test
    fun changeUpdatesTheOpenNode() {
        val session = session()
        session.recordOpen(menu("Root", button), tick = 0)
        session.recordChange(emptyList())
        val node = session.openNode
        assertEquals(1, node?.changeCount)
        assertEquals(emptyList<RecordedItem>(), node?.latest)
        session.recordClose()
        assertNull(session.openNode)
    }

    companion object {
        private const val MENU_TYPE = "generic_9x6"
    }
}
