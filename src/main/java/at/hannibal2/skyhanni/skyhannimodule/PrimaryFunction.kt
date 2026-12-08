package at.hannibal2.skyhanni.skyhannimodule

/** Names the handler function that may omit its event parameter, so IslandChangeEvent allows a parameterless onIslandChange. */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class PrimaryFunction(val value: String)
