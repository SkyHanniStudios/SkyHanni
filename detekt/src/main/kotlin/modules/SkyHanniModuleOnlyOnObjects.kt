package modules

import SkyHanniAnalysisRule
import dev.detekt.api.Config
import org.jetbrains.kotlin.analysis.api.session.analyze
import org.jetbrains.kotlin.analysis.api.symbols.classSymbol
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtClass
import utils.SkyHanniFqNames
import utils.SkyHanniSymbols.isInSkyHanniPackage

class SkyHanniModuleOnlyOnObjects(config: Config) : SkyHanniAnalysisRule(
    config,
    "@SkyHanniModule is only valid on objects, because LoadedModules registers the singleton instance.",
) {

    override fun visitClass(klass: KtClass) {
        super.visitClass(klass)
        if (klass.name == null || !klass.isInSkyHanniPackage()) return
        val entry = analyze(klass) {
            klass.classSymbol?.annotations?.get(SkyHanniFqNames.SKYHANNI_MODULE)?.firstOrNull()?.psi as? KtAnnotationEntry
        } ?: return
        (klass.nameIdentifier ?: klass).reportIssue("@SkyHanniModule can only be applied to objects.", klass)
        entry.removeAnnotation(SkyHanniFqNames.SKYHANNI_MODULE)
    }
}
