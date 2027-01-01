package skyhannibuildsystem.progress

import java.lang.management.ManagementFactory
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

class PhaseTimer {

    private val phases = LinkedHashMap<String, Duration>()
    private val start = System.nanoTime()
    private var phase: String? = null
    private var phaseStart = start
    private var phaseStartGC = gcMillis()

    fun observe(status: String) {
        val next = status.takeWhile { !it.isDigit() }.trim()
        if (next != phase) enter(next)
    }

    fun stop(): String {
        enter(null)
        return buildList {
            add("total ${(System.nanoTime() - start).nanoseconds.seconds()}")
            phases.mapTo(this) { (name, duration) -> "$name ${duration.seconds()}" }
        }.joinToString(" | ")
    }

    fun describePhase(withMemory: Boolean): String {
        val elapsed = (System.nanoTime() - phaseStart).nanoseconds
        val time = elapsed.inWholeSeconds.seconds.toString()
        if (!withMemory) return time
        val runtime = Runtime.getRuntime()
        val used = (runtime.totalMemory() - runtime.freeMemory()).gigabytes()
        val gcShare = 100 * (gcMillis() - phaseStartGC) / elapsed.inWholeMilliseconds.coerceAtLeast(1)
        return "$time, heap $used/${runtime.maxMemory().gigabytes()} GB, GC $gcShare%"
    }

    private fun enter(next: String?) {
        val now = System.nanoTime()
        phase?.let { phases.merge(it, (now - phaseStart).nanoseconds, Duration::plus) }
        phase = next
        phaseStart = now
        phaseStartGC = gcMillis()
    }

    private fun gcMillis() = ManagementFactory.getGarbageCollectorMXBeans().sumOf { it.collectionTime.coerceAtLeast(0) }

    private fun Long.gigabytes() = "%.1f".format(Locale.ROOT, toDouble() / (1L shl 30))

    private fun Duration.seconds() = toString(DurationUnit.SECONDS, decimals = 3)
}
