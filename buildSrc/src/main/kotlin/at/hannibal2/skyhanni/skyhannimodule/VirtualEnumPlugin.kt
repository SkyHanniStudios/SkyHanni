package at.hannibal2.skyhanni.skyhannimodule

import org.jetbrains.kotlin.GeneratedDeclarationKey
import org.jetbrains.kotlin.cli.common.config.kotlinSourceRoots
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.declarations.DirectDeclarationsAccess
import org.jetbrains.kotlin.fir.declarations.FirClassLikeDeclaration
import org.jetbrains.kotlin.fir.declarations.FirDeclarationOrigin
import org.jetbrains.kotlin.fir.declarations.FirEnumEntry
import org.jetbrains.kotlin.fir.declarations.FirRegularClass
import org.jetbrains.kotlin.fir.extensions.DeclarationGenerationContext
import org.jetbrains.kotlin.fir.extensions.FirDeclarationGenerationExtension
import org.jetbrains.kotlin.fir.extensions.FirDeclarationPredicateRegistrar
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrar
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrarAdapter
import org.jetbrains.kotlin.fir.extensions.predicate.DeclarationPredicate
import org.jetbrains.kotlin.fir.extensions.predicateBasedProvider
import org.jetbrains.kotlin.fir.plugin.createCompanionObject
import org.jetbrains.kotlin.fir.plugin.createDefaultPrivateConstructor
import org.jetbrains.kotlin.fir.plugin.createNestedClass
import org.jetbrains.kotlin.fir.symbols.SymbolInternals
import org.jetbrains.kotlin.fir.symbols.impl.FirClassLikeSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirClassSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirConstructorSymbol
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.constructClassLikeType
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.SpecialNames

/** Registers the virtual enum generator for IDE analysis only. A real compile has source roots and uses the checked-in members. */
@OptIn(ExperimentalCompilerApi::class)
class VirtualEnumRegistrar : CompilerPluginRegistrar() {

    override val pluginId = "at.hannibal2.skyhanni.virtualenum"
    override val supportsK2 = true

    override fun ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) {
        if (configuration.kotlinSourceRoots.isNotEmpty()) return
        try {
            FirExtensionRegistrarAdapter.registerExtension(Frontend())
        } catch (error: LinkageError) {
            return
        }
    }

    private class Frontend : FirExtensionRegistrar() {
        override fun ExtensionRegistrarContext.configurePlugin() {
            +::VirtualEnumGenerator
        }
    }
}

/** Declares the nested type and entry objects that an enum annotated with VirtualEnum does not have in source yet. */
@OptIn(SymbolInternals::class, DirectDeclarationsAccess::class)
class VirtualEnumGenerator(session: FirSession) : FirDeclarationGenerationExtension(session) {

    private object Key : GeneratedDeclarationKey()

    private val predicate = DeclarationPredicate.create { annotated(FqName(VirtualEnumNames.ANNOTATION)) }
    private val typeName = Name.identifier(VirtualEnumNames.TYPE)

    override fun FirDeclarationPredicateRegistrar.registerPredicates() {
        register(predicate)
    }

    private fun ClassId.type(vararg arguments: ConeKotlinType): ConeKotlinType = constructClassLikeType(arrayOf(*arguments))

    private fun FirClassSymbol<*>.isGenerated() = (origin as? FirDeclarationOrigin.Plugin)?.key == Key

    private fun FirClassSymbol<*>.isGeneratedType() = isGenerated() && classKind == ClassKind.CLASS

    private fun FirClassSymbol<*>.isGeneratedObject() = isGenerated() && classKind == ClassKind.OBJECT

    private fun FirClassSymbol<*>.generatedCompanion() = (fir as? FirRegularClass)?.companionObjectSymbol?.takeIf { it.isGenerated() }

    private fun FirClassSymbol<*>.isVirtualEnum() =
        classKind == ClassKind.ENUM_CLASS && session.predicateBasedProvider.matches(predicate, this)

    private fun missingNames(enum: FirClassSymbol<*>): Set<Name> {
        val declarations = (enum.fir as? FirRegularClass)?.declarations.orEmpty()
        val declared = declarations.filterIsInstance<FirRegularClass>().map { it.name }
        val wanted = declarations.filterIsInstance<FirEnumEntry>().map { VirtualEnumNames.entryTypeName(it.name.asString()) }
        return (listOf(typeName) + wanted.map(Name::identifier)).filterTo(mutableSetOf()) { it !in declared }
    }

    private inline fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (error: LinkageError) {
        fallback
    }

    override fun getNestedClassifiersNames(classSymbol: FirClassSymbol<*>, context: DeclarationGenerationContext.Nested): Set<Name> =
        guarded(emptySet()) {
            when {
                classSymbol.isGeneratedType() -> setOfNotNull(classSymbol.generatedCompanion()?.name)
                classSymbol.isVirtualEnum() -> missingNames(classSymbol)
                else -> emptySet()
            }
        }

    override fun generateNestedClassLikeDeclaration(
        owner: FirClassSymbol<*>,
        name: Name,
        context: DeclarationGenerationContext.Nested,
    ): FirClassLikeSymbol<*>? = guarded(null) {
        when {
            owner.isGeneratedType() -> owner.generatedCompanion()?.takeIf { it.name == name }
            !owner.isVirtualEnum() || name !in missingNames(owner) -> null
            name == typeName -> generateType(owner)
            else -> createNestedClass(owner, name, Key, ClassKind.OBJECT) {
                status { isData = true }
                superType(owner.classId.createNestedClassId(typeName).type())
            }.symbol
        }
    }

    private fun generateType(enum: FirClassSymbol<*>): FirClassLikeSymbol<*> {
        val type = createNestedClass(enum, typeName, Key) {
            modality = Modality.SEALED
            superType(ClassId.topLevel(FqName(VirtualEnumNames.ENTRY)).type(enum.classId.type()))
        }
        val setOwnerGenerator = SET_OWNER_GENERATOR ?: return type.symbol
        val companion = createCompanionObject(type.symbol, Key) {
            superType(ClassId.topLevel(FqName(VirtualEnumNames.COMPANION)).type(enum.classId.type(), type.symbol.classId.type()))
        }
        setOwnerGenerator.invoke(null, companion, this)
        type.replaceCompanionObjectSymbol(companion.symbol)
        return type.symbol
    }

    override fun getCallableNamesForClass(classSymbol: FirClassSymbol<*>, context: DeclarationGenerationContext.Member): Set<Name> =
        guarded(emptySet()) { if (classSymbol.isGeneratedObject()) setOf(SpecialNames.INIT) else emptySet() }

    override fun generateConstructors(context: DeclarationGenerationContext.Member): List<FirConstructorSymbol> = guarded(emptyList()) {
        if (!context.owner.isGeneratedObject()) emptyList()
        else listOf(createDefaultPrivateConstructor(context.owner, Key, generateDelegatedNoArgConstructorCall = false).symbol)
    }

    private companion object {
        val SET_OWNER_GENERATOR = runCatching {
            Class.forName("org.jetbrains.kotlin.fir.FirGeneratedDeclarationsUtilsKt")
                .getMethod("setOwnerGenerator", FirClassLikeDeclaration::class.java, FirDeclarationGenerationExtension::class.java)
        }.getOrNull()
    }
}
