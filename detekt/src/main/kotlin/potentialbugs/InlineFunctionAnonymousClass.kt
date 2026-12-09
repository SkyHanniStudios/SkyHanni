package potentialbugs

import SkyHanniRule
import com.intellij.psi.PsiElement
import dev.detekt.api.Config
import dev.detekt.api.RequiresAnalysisApi
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.expressions.expressionType
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.session.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaDefinitelyNotNullType
import org.jetbrains.kotlin.analysis.api.types.KaFlexibleType
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.KaTypeParameterType
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionType
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectLiteralExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType
import org.jetbrains.kotlin.psi.psiUtil.isPrivate

/**
 * Finds lambdas, anonymous functions and object literals inside inline functions that compile to a class
 * which is not copied to the call site.
 *
 * The JVM backend only regenerates such a class at the call site when it captures a crossinline lambda
 * or depends on a reified type parameter, which includes a reified type in the signature of the lambda
 * itself, e.g. `{ it.name }` with `it: T`. Otherwise, every call site references the one class generated
 * next to the inline function. Since Kotlin 2.5 that class is no longer accessible from other packages, which fails
 * at runtime with `IllegalAccessError: failed to access class ...$1 from class ...`.
 *
 * See https://youtrack.jetbrains.com/issue/KT-76479
 *
 * ```kotlin
 * // non-compliant
 * inline fun createButton(crossinline onChange: () -> Unit): Map<Key, () -> Unit> {
 *     val onClick = { onChange() }           // fine, captures a crossinline lambda
 *     return mapOf(LEFT to { onClick() })    // reported, only captures a local variable
 * }
 * ```
 */
class InlineFunctionAnonymousClass(config: Config) : RequiresAnalysisApi, SkyHanniRule(
    config,
    "Lambdas and anonymous objects in inline functions that are not copied to the call site " +
        "cause an IllegalAccessError when the function is used from another package.",
) {

    private var exposedInlineFunctions: Set<KtNamedFunction> = emptySet()

    private companion object {
        const val MAX_TYPE_DEPTH = 10
    }

    override fun visit(root: KtFile) {
        exposedInlineFunctions = findExposedInlineFunctions(root)
        super.visit(root)
    }

    override fun visitNamedFunction(function: KtNamedFunction) {
        super.visitNamedFunction(function)
        if (function !in exposedInlineFunctions) return

        val regenerationTriggers = function.regenerationTriggers()
        val functionName = function.name ?: return

        fun report(element: KtExpression) {
            val kind = when (element) {
                is KtObjectLiteralExpression -> "Anonymous object"
                is KtLambdaExpression -> "Lambda"
                else -> "Anonymous function"
            }
            element.reportIssue(
                "$kind in inline function `$functionName` compiles to a class that is not copied to the call site " +
                    "and breaks callers in other packages with an IllegalAccessError. " +
                    "Move it into a non-inline function or remove `inline` from `$functionName`.",
            )
        }

        function.bodyExpression?.findLeakingClasses(regenerationTriggers, ::report)

        // The default value of an inline lambda parameter is inlined itself, all other default values are not.
        for (parameter in function.valueParameters) {
            if (parameter.name in regenerationTriggers) continue
            parameter.findLeakingClasses(regenerationTriggers, ::report)
        }
    }

    /**
     * Inline functions that can end up in a class of another package: everything that is not private,
     * plus private inline functions that are called by one of those (their body gets inlined along with it).
     */
    private fun findExposedInlineFunctions(file: KtFile): Set<KtNamedFunction> {
        val inlineFunctions = file.collectDescendantsOfType<KtNamedFunction> {
            it.hasModifier(KtTokens.INLINE_KEYWORD) && !it.isLocal && it.name != null
        }
        val exposed = inlineFunctions.filterNot { it.isPrivate() }.toMutableSet()

        var changed = true
        while (changed) {
            changed = false
            val calledNames = exposed.flatMapTo(mutableSetOf()) { it.calledFunctionNames() }
            for (function in inlineFunctions) {
                if (function in exposed || function.name !in calledNames) continue
                exposed.add(function)
                changed = true
            }
        }
        return exposed
    }

    private fun KtNamedFunction.calledFunctionNames(): List<String> =
        collectDescendantsOfType<KtCallExpression>().mapNotNull {
            (it.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
        }

    /** Names whose usage inside a lambda or object forces the compiler to regenerate its class at the call site. */
    private fun KtNamedFunction.regenerationTriggers(): Set<String> = buildSet {
        for (parameter in valueParameters) {
            if (parameter.hasModifier(KtTokens.NOINLINE_KEYWORD)) continue
            val isInlineLambda = parameter.hasModifier(KtTokens.CROSSINLINE_KEYWORD) ||
                parameter.typeReference?.typeElement is KtFunctionType
            if (isInlineLambda) parameter.name?.let { add(it) }
        }
        for (typeParameter in typeParameters) {
            if (typeParameter.hasModifier(KtTokens.REIFIED_KEYWORD)) typeParameter.name?.let { add(it) }
        }
    }

    private fun PsiElement.findLeakingClasses(triggers: Set<String>, report: (KtExpression) -> Unit) {
        for (child in children) {
            when {
                child is KtObjectLiteralExpression -> {
                    if (!child.referencesAny(triggers)) report(child)
                }

                child is KtLambdaExpression || (child is KtNamedFunction && child.name == null) -> {
                    child as KtExpression
                    when {
                        // The body becomes part of the inline function, so it has to be checked as well.
                        child.isInlinedArgument() -> child.findLeakingClasses(triggers, report)
                        child.referencesAny(triggers) -> Unit
                        child.hasReifiedTypeInSignature() -> Unit
                        else -> report(child)
                    }
                }

                // Local named declarations are a different problem and not handled by this rule.
                child is KtClassOrObject || child is KtNamedFunction -> Unit

                else -> child.findLeakingClasses(triggers, report)
            }
        }
    }

    private fun KtExpression.referencesAny(names: Set<String>): Boolean {
        if (names.isEmpty()) return false
        return collectDescendantsOfType<KtNameReferenceExpression>().any { it.getReferencedName() in names }
    }

    /**
     * Whether the type of this lambda mentions a reified type parameter, e.g. `(T) -> String` or `String.() -> T`.
     * Such a lambda has to be regenerated at the call site, because its class signature depends on the actual type.
     */
    private fun KtExpression.hasReifiedTypeInSignature(): Boolean = analyze(this) {
        expressionType?.containsReifiedTypeParameter() ?: false
    }

    private fun KaType.containsReifiedTypeParameter(depth: Int = 0): Boolean {
        if (depth > MAX_TYPE_DEPTH) return false
        val next = depth + 1
        return when (this) {
            is KaTypeParameterType -> symbol.isReified
            is KaDefinitelyNotNullType -> original.containsReifiedTypeParameter(next)
            is KaFlexibleType -> lowerBound.containsReifiedTypeParameter(next) || upperBound.containsReifiedTypeParameter(next)
            is KaFunctionType -> receiverType?.containsReifiedTypeParameter(next) == true ||
                parameterTypes.any { it.containsReifiedTypeParameter(next) } ||
                typeArguments.any { it.type?.containsReifiedTypeParameter(next) == true }

            is KaClassType -> typeArguments.any { it.type?.containsReifiedTypeParameter(next) == true }
            else -> false
        }
    }

    /** Whether this lambda is passed straight into an inline parameter of an inline function. */
    private fun KtExpression.isInlinedArgument(): Boolean {
        var expression: KtExpression = this
        while (true) {
            val parent = expression.parent
            if (parent !is KtLabeledExpression && parent !is KtParenthesizedExpression && parent !is KtAnnotatedExpression) break
            expression = parent as KtExpression
        }

        val argument = expression.parent as? KtValueArgument ?: return false
        val call = argument.parent as? KtCallExpression
            ?: argument.parent?.parent as? KtCallExpression
            ?: return false
        val argumentExpression = argument.getArgumentExpression() ?: return false

        return analyze(call) {
            // An unresolved call is treated as inlined to avoid false positives.
            val functionCall = call.resolveToCall()?.successfulFunctionCallOrNull() ?: return@analyze true
            val function = functionCall.symbol as? KaNamedFunctionSymbol ?: return@analyze false
            if (!function.isInline) return@analyze false

            val mapping = functionCall.valueArgumentMapping
            val parameter = (mapping[argumentExpression] ?: mapping[this@isInlinedArgument])?.symbol
                ?: return@analyze false
            !parameter.isNoinline
        }
    }
}
