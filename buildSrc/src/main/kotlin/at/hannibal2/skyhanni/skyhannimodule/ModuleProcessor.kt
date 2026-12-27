package at.hannibal2.skyhanni.skyhannimodule

import com.google.devtools.ksp.containingFile
import com.google.devtools.ksp.getClassDeclarationByName
import com.google.devtools.ksp.getDeclaredFunctions
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.FileLocation
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.validate
import java.io.File
import java.io.OutputStreamWriter

// These annotations live in the main source set rather than here, so they can only be matched by name.
private const val HANDLE_EVENT = "at.hannibal2.skyhanni.api.event.HandleEvent"
internal const val PRIMARY_FUNCTION = "at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction"
private const val SKYHANNI_MODULE = "at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule"
private const val OPT_IN = "kotlin.OptIn"
private const val POLLING_EVENT = "at.hannibal2.skyhanni.api.event.PollingEvent"
private const val POLLING_HANDLER = "at.hannibal2.skyhanni.api.event.PollingHandler"

class ModuleProcessor(environment: SymbolProcessorEnvironment) : BaseProcessor(environment) {

    private val buildPaths = options[BUILD_PATHS_OPTION]
    private var skyHanniEvent: KSType? = null
    private var pollingEvent: KSType? = null

    private val cache = KspIncrementalCache(options[CACHE_DIR_OPTION], mcVersion, "ksp-module-state")
    private val failedFilePaths = mutableSetOf<String>()

    private fun Int.withPlural(string: String) = "$this $string${if (this == 1) "" else "s"}"

    override fun processSymbols(resolver: Resolver): List<KSAnnotated> {
        skyHanniEvent = resolver.getClassDeclarationByName(
            "at.hannibal2.skyhanni.api.event.SkyHanniEvent",
        )?.asStarProjectedType()

        val symbols = processBuildPaths(
            resolver.getSymbolsWithAnnotation(SKYHANNI_MODULE).toList(),
        )
        val primaryFunctions = resolver.getSymbolsWithAnnotation(PRIMARY_FUNCTION)
            .filterIsInstance<KSClassDeclaration>()
            .mapNotNull { symbol ->
                val annotation = symbol.annotations.firstOrNull { it.getQualifiedName() == PRIMARY_FUNCTION }
                (annotation?.arguments?.firstOrNull()?.value as? String)?.let { it to symbol }
            }
            .toMap()
        val primaryFunctionNames = primaryFunctions.keys

        val handlers = processBuildPaths(
            resolver.getSymbolsWithAnnotation(HANDLE_EVENT)
                .filterIsInstance<KSFunctionDeclaration>()
                .toList(),
        )
        validateModuleMembership(handlers)
        pollingEvent = resolver.getClassDeclarationByName(POLLING_EVENT)?.asStarProjectedType()
        val pollingFunctionNames = primaryFunctions
            .filterValues { pollingEvent?.isAssignableFrom(it.asStarProjectedType()) == true }.keys
        validatePollingOptIn(handlers, pollingFunctionNames)

        val filePaths = symbols.mapNotNull { it.containingFile?.filePath }.toSet()
        val dirtyFilePaths = cache.evaluate(filePaths)

        val dirtyCount = symbols.count { it.containingFile?.filePath in dirtyFilePaths }
        println(
            "Found ${symbols.size.withPlural("symbol")} with @SkyHanniModule for Minecraft $mcVersion " +
                "($dirtyCount revalidated, ${symbols.size - dirtyCount} validation skipped)",
        )

        val validSymbols = symbols.mapNotNull {
            validateSymbol(it, it.containingFile?.filePath in dirtyFilePaths, primaryFunctionNames)
        }
        generateFile(validSymbols)
        cache.commit(failedFilePaths)
        return emptyList()
    }

    private fun <T : KSAnnotated> processBuildPaths(symbols: List<T>): List<T> {
        val buildPathsFile = buildPaths?.let { File(it) }?.takeIf { it.exists() } ?: return symbols
        val validPaths = buildPathsFile.readText().lineSequence()
            .map { it.substringBefore("#").replace(Regex("\\.(?!kt|java|\\()"), "/").trim() }
            .filter { it.isNotBlank() }
            .toSet()
        return symbols.filter {
            val path = it.containingFile?.filePath ?: return@filter false
            path.substringAfter("/main/java/") !in validPaths
        }
    }

    /**
     * Validates that every `@HandleEvent` function is declared directly inside a `@SkyHanniModule` class.
     *
     * Handlers declared anywhere else are never registered, because `SkyHanniEvents.register` only reads
     * `declaredMethods` of the objects listed in the generated `LoadedModules`, making them dead code.
     *
     * This runs on every build and ignores [KspIncrementalCache], because files that contain `@HandleEvent`
     * but no `@SkyHanniModule` are never tracked by the cache and could therefore never be reported.
     */
    private fun validateModuleMembership(handlers: List<KSFunctionDeclaration>) {
        for (function in handlers) {
            val parent = function.parentDeclaration as? KSClassDeclaration
            if (parent?.annotations.orEmpty().any { it.getQualifiedName() == SKYHANNI_MODULE }) continue
            val name = (function.qualifiedName ?: function.simpleName).asString()
            logger.error(
                "Function $name must be declared directly inside a class annotated with @SkyHanniModule " +
                    "because it is annotated with @HandleEvent, otherwise it is never registered",
                function,
            )
        }
    }

    private fun validatePollingOptIn(handlers: List<KSFunctionDeclaration>, pollingFunctionNames: Set<String>) {
        for (function in handlers) {
            if (function.parameters.isNotEmpty() || function.extensionReceiver != null) continue
            if (function.simpleName.asString() !in pollingFunctionNames) continue
            if (!function.hasPollingOptIn()) reportMissingPollingOptIn(function)
        }
    }

    private fun reportMissingPollingOptIn(function: KSFunctionDeclaration) {
        val name = (function.qualifiedName ?: function.simpleName).asString()
        reportInvalidHandler("Function $name handles a PollingEvent, so it must be marked with @OptIn(PollingHandler::class)", function)
    }

    private fun KSFunctionDeclaration.hasPollingOptIn(): Boolean {
        val scopes: Sequence<KSAnnotated> = generateSequence<KSDeclaration>(this) { it.parentDeclaration } + listOfNotNull(containingFile)
        return scopes.flatMap { it.annotations }.filter { it.getQualifiedName() == OPT_IN }.any { it.listsPollingHandler() }
    }

    private fun KSAnnotation.listsPollingHandler(): Boolean = arguments.flatMap { argument ->
        when (val value = argument.value) {
            is KSType -> listOf(value)
            is List<*> -> value.filterIsInstance<KSType>()
            else -> emptyList()
        }
    }.any { it.declaration.qualifiedName?.asString() == POLLING_HANDLER }

    /**
     * Validates that a symbol is a valid `@SkyHanniModule` target.
     *
     * @param symbol The annotated symbol to validate.
     * @param isDirty Whether the symbol's source file is new or modified since the last build.
     *                If false, expensive type resolution is skipped as the symbol was already validated.
     */
    private fun validateSymbol(
        symbol: KSAnnotated,
        isDirty: Boolean,
        primaryFunctionNames: Set<String>,
    ): KSClassDeclaration? {
        if (!symbol.validate(apiFeatures = apiFeatures)) {
            logger.warn("Symbol is not valid: $symbol")
            symbol.containingFile?.filePath?.let(failedFilePaths::add)
            return null
        }
        if (symbol !is KSClassDeclaration) {
            logger.error("@SkyHanniModule is only valid on class declarations", symbol)
            return null
        }
        if (symbol.classKind != ClassKind.OBJECT) {
            logger.error("@SkyHanniModule is only valid on Kotlin objects", symbol)
            return null
        }

        if (isDirty) {
            val event = skyHanniEvent ?: return symbol
            for (function in symbol.getDeclaredFunctions()) {
                val handleEvent = function.annotations.find { it.getQualifiedName() == HANDLE_EVENT } ?: continue
                validateHandleEvent(function, primaryFunctionNames, handleEvent, event)
            }
        }
        return symbol
    }

    private fun validateHandleEvent(
        function: KSFunctionDeclaration,
        primaryFunctionNames: Set<String>,
        handleEvent: KSAnnotation,
        event: KSType,
    ) {
        val eventParameterType = function.extensionReceiver?.resolve()
            ?: function.parameters.firstOrNull()?.type?.resolve()
        val parameterCount = function.parameters.size + if (function.extensionReceiver != null) 1 else 0
        val hasPrimaryFunction = function.simpleName.asString() in primaryFunctionNames
        val hasExplicitEventSpec = handleEvent.hasExplicitEventSpec()
        val name = (function.qualifiedName ?: function.simpleName).asString()

        when (parameterCount) {
            0 -> if (!hasPrimaryFunction && !hasExplicitEventSpec) {
                reportInvalidHandler(
                    "Function $name must have an event parameter, a primary function " +
                        "name, or an explicit event specification because it is " +
                        "annotated with @HandleEvent",
                    function,
                )
            }

            1 -> when {
                eventParameterType == null || !event.isAssignableFrom(eventParameterType) -> reportInvalidHandler(
                    "Function $name must have an event assignable from SkyHanniEvent " +
                        "because it is annotated with @HandleEvent",
                    function,
                )

                pollingEvent?.isAssignableFrom(eventParameterType) == true && !function.hasPollingOptIn() ->
                    reportMissingPollingOptIn(function)
            }

            else -> reportInvalidHandler(
                "Function $name has too many parameters. It must have exactly one " +
                    "event parameter, or be parameterless with a primary function " +
                    "name or an explicit event specification because it is annotated " +
                    "with @HandleEvent",
                function,
            )
        }
    }

    private fun reportInvalidHandler(message: String, function: KSFunctionDeclaration) {
        function.containingFile?.filePath?.let(failedFilePaths::add)
        logger.error(message, function)
    }

    private fun KSAnnotation.hasExplicitEventSpec(): Boolean {
        val annotationFilePath = (location as? FileLocation)?.filePath ?: return false
        return arguments.any { argument ->
            val value = argument.value
            (argument.location as? FileLocation)?.filePath == annotationFilePath &&
                when (value) {
                    is KSType -> true
                    is List<*> -> value.isNotEmpty() && value.all { it is KSType }
                    else -> false
                }
        }
    }

    private fun isDevOnly(klass: KSClassDeclaration): Boolean =
        klass.annotations.find { it.getQualifiedName() == SKYHANNI_MODULE }
            ?.arguments?.find { it.name?.asString() == "devOnly" }?.value as? Boolean ?: false

    private fun generateFile(symbols: List<KSClassDeclaration>) {
        val sources = symbols.mapNotNull { it.containingFile }.toTypedArray()
        val file = codeGenerator.createNewFile(
            Dependencies(true, *sources),
            "at.hannibal2.skyhanni.skyhannimodule",
            "LoadedModules",
        )
        OutputStreamWriter(file).use {
            it.appendLine(
                """
                |package at.hannibal2.skyhanni.skyhannimodule
                |
                |object LoadedModules {
                |    val isDev: Boolean = at.hannibal2.skyhanni.utils.system.PlatformUtils.isDevEnvironment
                |    val modules: List<Any> = buildList {
                """.trimMargin(),
            )
            symbols.forEach { symbol ->
                val prefix = if (isDevOnly(symbol)) "if (isDev) " else ""
                it.appendLine("        ${prefix}add(${symbol.qualifiedName!!.asString()})")
            }
            it.appendLine(
                """
                |    }
                |}
                """.trimMargin(),
            )
        }
        println("Generated LoadedModules file with ${symbols.size.withPlural("module")}")
    }
}
