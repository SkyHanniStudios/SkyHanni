package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.test.command.ErrorManager
import kotlin.reflect.KClass

/** Type-level counterpart of one enum entry, generated for enums annotated with VirtualEnum. */
interface VirtualEnumEntry<E : Enum<E>> {
    val entry: E

    companion object {
        inline fun <E : Enum<E>, reified V : VirtualEnumEntry<E>> entryOf(): E = V::class.objectInstance?.entry
            ?: ErrorManager.skyHanniError("Type is not a single virtual enum entry", "type" to V::class)
    }
}

/** Companion base of generated enum entry types. Maps an enum entry to its type through the sealed subclasses. */
abstract class VirtualEnumCompanion<E : Enum<E>, V : VirtualEnumEntry<E>>(type: KClass<V>) {
    private val instances by lazy {
        type.sealedSubclasses.mapNotNull { it.objectInstance }
    }

    private val byEntry by lazy {
        instances.associateBy { it.entry }
    }

    private val byType: Map<Class<out V>, E> by lazy {
        instances.associate { it.javaClass to it.entry }
    }

    fun of(entry: E): V = byEntry.getValue(entry)
    inline fun <reified T : E> of() = of(T::class.objectInstance!!)
    fun entryOf(type: Class<out V>): E = byType.getValue(type)
    inline fun <reified T : V> entryOf(): E = entryOf(T::class.java)

}
