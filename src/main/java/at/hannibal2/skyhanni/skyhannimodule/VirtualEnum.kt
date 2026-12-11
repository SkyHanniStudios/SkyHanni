package at.hannibal2.skyhanni.skyhannimodule

/** Generates a nested sealed class Type and one nested data object per entry inside the annotated enum. */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class VirtualEnum
