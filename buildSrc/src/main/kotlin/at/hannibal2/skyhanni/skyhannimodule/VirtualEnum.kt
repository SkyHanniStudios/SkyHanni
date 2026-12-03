package at.hannibal2.skyhanni.skyhannimodule

/** Generates a sealed interface named after the enum plus Type, with one data object per entry. */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class VirtualEnum
