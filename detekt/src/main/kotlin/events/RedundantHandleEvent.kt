package events

import SkyHanniAnalysisRule
import dev.detekt.api.Config
import org.jetbrains.kotlin.analysis.api.session.analyze
import org.jetbrains.kotlin.analysis.api.symbols.symbol
import org.jetbrains.kotlin.psi.KtNamedFunction
import utils.SkyHanniFqNames
import utils.SkyHanniSymbols.eventParameterType
import utils.SkyHanniSymbols.eventReceiverType
import utils.SkyHanniSymbols.explicitEventTypes
import utils.SkyHanniSymbols.handleEventEntry
import utils.SkyHanniSymbols.isObjectMember

class RedundantHandleEvent(config: Config, private val index: PrimaryFunctionIndex) : SkyHanniAnalysisRule(
    config,
    "@HandleEvent should only be applied to functions that take a SkyHanniEvent," +
        "list an event type,or are named after a @PrimaryFunction.",
) {

    override fun visitNamedFunction(function: KtNamedFunction) {
        super.visitNamedFunction(function)
        if (!function.isObjectMember()) return
        val name = function.name ?: return
        val entry = analyze(function) {
            val symbol = function.symbol
            val entry = symbol.handleEventEntry() ?: return@analyze null
            val redundant = eventParameterType(function) == null &&
                eventReceiverType(function) == null &&
                symbol.explicitEventTypes().isEmpty() &&
                index.lookup(name)?.isEmpty() == true
            entry.takeIf { redundant }
        } ?: return
        (function.nameIdentifier ?: function).reportIssue(
            "Function should not be annotated with @HandleEvent if it does not take a SkyHanniEvent.",
            function,
        )
        entry.removeAnnotation(SkyHanniFqNames.HANDLE_EVENT)
    }
}
