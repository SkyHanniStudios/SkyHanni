package at.hannibal2.skyhanni.api.event

/**
 * Base for events that fire on a fixed interval instead of when data changes.
 * Every handler of a subclass must be marked with `@OptIn(PollingHandler::class)`.
 */
abstract class PollingEvent : SkyHanniEvent()

@RequiresOptIn(
    "Polling events run constantly, which makes their handlers expensive. " +
        "Only handle one when no event fires at the moment the data changes.",
)
annotation class PollingHandler
