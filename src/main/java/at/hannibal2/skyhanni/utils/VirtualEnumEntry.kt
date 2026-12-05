package at.hannibal2.skyhanni.utils

import kotlin.reflect.KClass

/** Type-level counterpart of one enum entry, generated for enums annotated with VirtualEnum. */
interface VirtualEnumEntry<E : Enum<E>> {
    val entry: E
}

/** Companion base of generated enum entry types. Maps an enum entry to its type through the sealed subclasses. */
abstract class VirtualEnumCompanion<E : Enum<E>, V : VirtualEnumEntry<E>>(type: KClass<V>) {
    private val byEntry by lazy { type.sealedSubclasses.mapNotNull { it.objectInstance }.associateBy { it.entry } }

    fun of(entry: E): V = byEntry.getValue(entry)
}
