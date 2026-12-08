package at.hannibal2.skyhanni.skyhannimodule

import org.intellij.lang.annotations.Language

@Target(AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.SOURCE)
annotation class RegexTest(
    vararg val matches: String,
    val fails: Array<String> = [],
)
