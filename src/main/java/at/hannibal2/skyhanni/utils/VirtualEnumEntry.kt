package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.test.command.ErrorManager
import java.lang.reflect.TypeVariable
import kotlin.reflect.KClass

/** Type-level counterpart of one enum entry, generated for enums annotated with VirtualEnum. */
abstract class VirtualEnumEntry<E : Enum<E>> {
    @Suppress("UNCHECKED_CAST")
    val entry: E by lazy {
        val name = javaClass.simpleName
        (javaClass.enclosingClass.enumConstants as Array<E>).first { it.name.replace("_", "").equals(name, ignoreCase = true) }
    }

    companion object {
        inline fun <E : Enum<E>, reified V : VirtualEnumEntry<E>> entryOf(): E = V::class.objectInstance?.entry
            ?: ErrorManager.skyHanniError("Type is not a single virtual enum entry", "type" to V::class)
    }
}

/** Companion base of generated enum entry types. Maps an enum entry to its type through the sealed subclasses. */
abstract class VirtualEnumCompanion<E : Enum<E>, V : VirtualEnumEntry<E>> {
    /**
     * While on the surface, these three "appear" to not require being lazy, due to Kotlin reflection, and how it resolves types during
     * runtime reflection calls, these -MUST- be lazy, else any reflected objects will throw errors during construction. -Dae
     */
    @Suppress("UNCHECKED_CAST")
    private val instances by lazy {
        (javaClass.enclosingClass.kotlin as KClass<V>).sealedSubclasses.mapNotNull { it.objectInstance }
    }
    private val byEntry by lazy {
        instances.associateBy { it.entry }
    }
    private val byType: Map<Class<*>, E> by lazy {
        instances.associate { it.javaClass to it.entry }
    }

    fun of(entry: E): V = byEntry.getValue(entry)
    inline fun <reified T : E> of() = T::class.objectInstance?.let { of(it) }
        ?: ErrorManager.skyHanniError("Type is not an instance of ${T::class.objectInstance}")

    fun entryOf(type: Class<out V>): E = byType.getValue(type)
    inline fun <reified T : V> entryOf(): E = entryOf(T::class.java)

    fun entryOf(holder: Any, variable: TypeVariable<*>): E = ReflectionUtils.resolveUpperBoundSuperClassGenericParameter(
        holder.javaClass,
        variable
    )?.let { byType[it] } ?: ErrorManager.skyHanniError(
        "Type argument is not a single virtual enum entry",
        "holder" to holder.javaClass.name,
        "variable" to variable.name,
    )
}
