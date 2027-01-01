package at.hannibal2.skyhanni.utils

import kotlin.time.Duration

/** Runs [block] at most once per [interval]. A [request] inside the interval runs once when the interval is over. */
class ThrottledRun(private val interval: Duration, private val block: () -> Unit) {

    private var lastRun = SimpleTimeMark.farPast()

    fun request() {
        if (lastRun.isInFuture()) return
        lastRun = maxOf(SimpleTimeMark.now(), lastRun + interval)
        if (lastRun.isInFuture()) DelayedRun.runDelayed(lastRun.timeUntil()) { block() } else block()
    }
}
