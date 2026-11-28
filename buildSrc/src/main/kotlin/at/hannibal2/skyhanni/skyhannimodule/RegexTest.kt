package at.hannibal2.skyhanni.skyhannimodule

@Target(AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.SOURCE)
annotation class RegexTest(
    vararg val matches: String,
    val fails: Array<String> = [],
    val property: String = "",
)
