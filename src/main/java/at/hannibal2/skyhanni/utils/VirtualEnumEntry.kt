package at.hannibal2.skyhanni.utils

/** Type-level counterpart of one enum entry, generated for enums annotated with VirtualEnum. */
interface VirtualEnumEntry<E : Enum<E>> {
    val entry: E
}
