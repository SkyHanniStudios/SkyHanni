package at.hannibal2.skyhanni.skyhannimodule

import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider

class VirtualEnumProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment) = VirtualEnumProcessor(environment)
}
