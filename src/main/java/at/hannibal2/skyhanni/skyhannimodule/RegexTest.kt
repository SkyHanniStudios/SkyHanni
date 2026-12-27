package at.hannibal2.skyhanni.skyhannimodule

@Target(AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.RUNTIME)
annotation class RegexTest(
    vararg val matches: String,
    val fails: Array<String> = [],
)
