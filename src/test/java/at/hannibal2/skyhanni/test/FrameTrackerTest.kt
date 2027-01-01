package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.test.recorder.FrameTracker
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.seconds

class FrameTrackerTest {

    private val tracker = FrameTracker()
    private var tick = 0

    private fun frame(key: String) = FrameTracker.FrameRecord(texture = key, clientTicks = 0, serverTicks = 0)

    private fun play(keys: String, ticksPerFrame: Int = TICKS) {
        for (key in keys) {
            tracker.record(tick, tick, frame(key.toString()))
            tick += ticksPerFrame
        }
    }

    @Test
    fun nothingLearnedBeforeARepeat() {
        play("abcab")
        assertEquals(0, tracker.loopCount)
        assertEquals(0.0, tracker.sure)
    }

    @Test
    fun loopLearnedAfterARepeat() {
        play("abcabcab")
        assertEquals(1, tracker.loopCount)
        assertEquals(listOf("a", "b", "c"), tracker.frames.map { it.textureKey })
        assertEquals(listOf(TICKS, TICKS, TICKS), tracker.frames.map { it.serverTicks })
    }

    @Test
    fun threeMatchingSamplesAreSure() {
        play("abcabcab")
        assertTrue(tracker.sure < 1.0)
        play("cab")
        assertEquals(2, tracker.loopCount)
        assertEquals(1.0, tracker.sure)
        assertEquals(0, tracker.verificationErrors)
    }

    @Test
    fun repeatedTextureInOneLoopIsKept() {
        play("abacabacab")
        assertEquals(listOf("a", "b", "a", "c"), tracker.frames.map { it.textureKey })
    }

    @Test
    fun wrongFrameIsAVerificationError() {
        play("abcabcab")
        play("xa")
        assertEquals(1, tracker.verificationErrors)
    }

    @Test
    fun commonTickValueBeatsALateFrame() {
        play("abcabcab")
        play("c", ticksPerFrame = TICKS + 1)
        play("abcab")
        assertEquals(listOf(TICKS, TICKS, TICKS), tracker.frames.map { it.serverTicks })
    }

    @Test
    fun loopSurvivesABreak() {
        play("abcabcab")
        tracker.record(tick, tick, null)
        assertFalse(tracker.isActive)
        play("bca")
        assertEquals(3, tracker.frames.size)
        assertEquals(0, tracker.verificationErrors)
    }

    @Test
    fun recordReportsAChange() {
        assertTrue(tracker.record(0, 0, frame("a")))
        assertFalse(tracker.record(1, 1, frame("a")))
    }

    @Test
    fun unchangedTextureIsStatic() {
        tracker.record(0, 0, frame("a"), SimpleTimeMark.now() - 5.seconds)
        assertEquals("a", tracker.staticFrame?.textureKey)
        assertTrue(tracker.staticMillis >= STATIC_MILLIS)
        assertTrue(tracker.frames.isEmpty())
    }

    @Test
    fun changedTextureIsNotStatic() {
        play("ab")
        assertNull(tracker.staticFrame)
        assertEquals(0L, tracker.staticMillis)
    }

    companion object {
        private const val TICKS = 2
        private const val STATIC_MILLIS = 5000L
    }
}
