package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.config.SkyHanniConfig
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor

/**
 * Fired when the MoulConfigProcessor for SkyHanniConfig has been loaded and is ready to be used.
 * used to inject custom config editors or perform other actions that require the processor.
 */
@PrimaryFunction("onMoulConfigProcessorLoaded")
class MoulConfigProcessorLoadedEvent(
    val processor: MoulConfigProcessor<SkyHanniConfig>,
) : SkyHanniEvent()
