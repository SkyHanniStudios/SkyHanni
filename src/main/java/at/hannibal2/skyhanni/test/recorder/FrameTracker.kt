package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.utils.SimpleTimeMark
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Learns the frame loop of one textured entity part, then verifies it and collects tick samples on every further loop.
 */
class FrameTracker(private val distinct: Boolean = false, pooledWith: FrameTracker? = null) {

    data class FrameRecord(
        val uuid: String? = null,
        val texture: String,
        val signature: String? = null,
        val clientTicks: Int,
        val serverTicks: Int,
        val textureKey: String = texture,
    ) {
        val fullTexture: String get() = if (uuid != null) "$uuid:$texture" else texture
    }

    private class Sample(val serverTicks: Int, val clientTicks: Int, val soft: Boolean) {
        fun agreesWith(ticks: Int): Boolean = abs(serverTicks - ticks) <= TICK_TOLERANCE
    }

    private class FrameAccumulator(val prototype: FrameRecord) {
        private val samples = mutableListOf<Sample>()

        val confidence: Double
            get() {
                val common = commonTicks(samples) ?: return 0.0
                return minOf(1.0, samples.count { it.agreesWith(common) } / SAMPLES_FOR_SURE)
            }

        fun addSample(sample: Sample) {
            samples += sample
            val proven = commonTicks(samples.filterNot { it.soft }) ?: return
            samples.removeIf { it.soft && !it.agreesWith(proven) }
        }

        fun toFrameRecord(): FrameRecord {
            val serverTicks = commonTicks(samples) ?: return prototype
            return prototype.copy(clientTicks = samples.map { it.clientTicks }.average().roundToInt(), serverTicks = serverTicks)
        }

        private fun commonTicks(from: List<Sample>): Int? {
            val mean = from.map { it.serverTicks }.average()
            val order = compareBy<Map.Entry<Int, Int>>({ it.value }, { -abs(it.key - mean) })
            return from.groupingBy { it.serverTicks }.eachCount().entries.maxWithOrNull(order)?.key
        }
    }

    private class RawEntry(val prototype: FrameRecord, val sample: Sample)

    private val rawSequence = mutableListOf<RawEntry>()
    private val accumulators = mutableListOf<FrameAccumulator>()
    private val distinctFrames: LinkedHashMap<String, FrameAccumulator> = pooledWith?.distinctFrames ?: LinkedHashMap()

    private var learning = true
    private var currentFrame: FrameRecord? = null
    private var frameStartServerTick = 0
    private var frameStartClientTick = 0
    private var frameStartTime = SimpleTimeMark.farPast()
    private var runStartTime = SimpleTimeMark.farPast()
    private var currentFramePartial = false
    private var seeking = false
    private var verifyIndex = 0
    private var everChanged = false
    private var staticHeldMillis = 0L
    private var lastSeen: FrameRecord? = null

    var loopCount = 0
        private set

    var verificationErrors = 0
        private set

    val isActive: Boolean get() = synchronized(this) { currentFrame != null }

    val staticFrame: FrameRecord? get() = synchronized(this) { if (everChanged) null else lastSeen }

    val staticMillis: Long
        get() = synchronized(this) {
            if (everChanged) return 0L
            val running = if (currentFrame == null) 0L else frameStartTime.passedSince().inWholeMilliseconds
            staticHeldMillis + running
        }

    val frames: List<FrameRecord>
        get() = synchronized(this) {
            when {
                distinct -> synchronized(distinctFrames) { distinctFrames.values.map { it.toFrameRecord() } }
                learning -> rawSequence.map { it.prototype.copy(serverTicks = it.sample.serverTicks, clientTicks = it.sample.clientTicks) }
                else -> accumulators.map { it.toFrameRecord() }
            }
        }

    val sure: Double
        get() = synchronized(this) {
            when {
                distinct -> synchronized(distinctFrames) { averageConfidence(distinctFrames.values) }
                loopCount == 0 -> 0.0
                else -> (1.0 + (accumulators.minOfOrNull { it.confidence } ?: 0.0)) / 2
            }
        }

    private fun averageConfidence(of: Collection<FrameAccumulator>): Double =
        if (of.isEmpty()) 0.0 else of.sumOf { it.confidence } / of.size

    @Synchronized
    fun record(serverTick: Int, clientTick: Int, frame: FrameRecord?, time: SimpleTimeMark = SimpleTimeMark.now()): Boolean {
        val before = stateToken()
        advance(serverTick, clientTick, frame, time)
        return stateToken() != before
    }

    @Synchronized
    fun cut(serverTick: Int, clientTick: Int) {
        val known = currentFrame ?: return
        endRun(known, sample(serverTick, clientTick, soft = true), SimpleTimeMark.now(), whole = false)
    }

    private fun stateToken() =
        listOf(accumulators.size, loopCount, rawSequence.size, distinctFrames.size, if (currentFrame == null) 0 else 1)

    private fun advance(serverTick: Int, clientTick: Int, frame: FrameRecord?, time: SimpleTimeMark) {
        val known = currentFrame
        if (frame == null) {
            if (known != null) endRun(known, sample(serverTick, clientTick, soft = true), time, whole = true)
            return
        }
        if (known != null && frame.textureKey == known.textureKey) return
        val previous = lastSeen
        if (previous != null && previous.textureKey != frame.textureKey) everChanged = true
        lastSeen = frame
        if (known == null) {
            runStartTime = time
        } else {
            val settling = (time - runStartTime).inWholeMilliseconds < SOFT_MILLIS
            onFrameEnd(known, sample(serverTick, clientTick, soft = currentFramePartial || settling))
        }
        currentFramePartial = known == null
        currentFrame = frame
        frameStartServerTick = serverTick
        frameStartClientTick = clientTick
        frameStartTime = time
    }

    private fun endRun(known: FrameRecord, last: Sample, time: SimpleTimeMark, whole: Boolean) {
        if (!everChanged) staticHeldMillis += (time - frameStartTime).inWholeMilliseconds
        currentFrame = null
        val learningLoop = learning && !distinct
        if (learningLoop && !whole) {
            rawSequence.clear()
            return
        }
        onFrameEnd(known, last)
        if (learningLoop && learning) concludeRun()
        if (!learning) seeking = true
    }

    private fun concludeRun() {
        val size = rawSequence.size
        val period = (1..size).firstOrNull { length -> (length until size).all { rawKey(it) == rawKey(it - length) } } ?: return
        for (index in 0 until period) accumulators.add(FrameAccumulator(rawSequence[index].prototype))
        rawSequence.forEachIndexed { index, entry -> accumulators[index % period].addSample(entry.sample) }
        finishLearning()
    }

    private fun finishLearning() {
        rawSequence.clear()
        loopCount++
        learning = false
        verifyIndex = 0
    }

    private fun sample(serverTick: Int, clientTick: Int, soft: Boolean): Sample {
        val serverTicks = (serverTick - frameStartServerTick).coerceAtLeast(1)
        val clientTicks = (clientTick - frameStartClientTick).coerceAtLeast(1)
        return Sample(serverTicks, clientTicks, soft)
    }

    private fun onFrameEnd(frame: FrameRecord, sample: Sample) {
        if (distinct) {
            synchronized(distinctFrames) { distinctFrames.getOrPut(frame.textureKey) { FrameAccumulator(frame) }.addSample(sample) }
            return
        }
        if (learning) {
            learn(frame, sample)
            return
        }
        if (seeking) {
            seeking = false
            val aligned = accumulators.indexOfFirst { it.prototype.textureKey == frame.textureKey }
            if (aligned < 0) return
            accumulators[aligned].addSample(sample)
            verifyIndex = (aligned + 1) % accumulators.size
            return
        }
        val accumulator = accumulators.getOrNull(verifyIndex)
        if (accumulator == null || accumulator.prototype.textureKey != frame.textureKey) verificationErrors++
        else accumulator.addSample(sample)
        verifyIndex = (verifyIndex + 1) % accumulators.size
        if (verifyIndex == 0) loopCount++
    }

    private fun learn(frame: FrameRecord, sample: Sample) {
        rawSequence.add(RawEntry(frame, sample))
        val period = detectPeriod() ?: return
        buildAccumulators(period)
        finishLearning()
    }

    private fun rawKey(index: Int): String = rawSequence[index].prototype.textureKey

    private fun detectPeriod(): Int? {
        val size = rawSequence.size
        return (1..size / 2).firstOrNull { length ->
            val offset = size - 2 * length
            (0 until length).all { rawKey(offset + it) == rawKey(offset + length + it) }
        }
    }

    private fun buildAccumulators(period: Int) {
        val canonicalStart = rawSequence.size - period
        for (index in 0 until period) accumulators.add(FrameAccumulator(rawSequence[canonicalStart + index].prototype))
        var start = canonicalStart
        while (start >= 0) {
            val aligned = (0 until period).all { rawKey(start + it) == accumulators[it].prototype.textureKey }
            if (aligned) {
                for (index in 0 until period) accumulators[index].addSample(rawSequence[start + index].sample)
            }
            start -= period
        }
    }

    companion object {
        private const val SAMPLES_FOR_SURE = 3.0
        private const val TICK_TOLERANCE = 1
        const val SOFT_MILLIS = 3000L
    }
}
