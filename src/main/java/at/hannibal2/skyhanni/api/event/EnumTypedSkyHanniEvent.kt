package at.hannibal2.skyhanni.api.event

import at.hannibal2.skyhanni.utils.VirtualEnumEntry

/** Generic event typed by a generated enum entry type. A handler naming one entry type only receives that entry. */
abstract class EnumTypedSkyHanniEvent<V : VirtualEnumEntry<*>>(val virtual: V) : GenericSkyHanniEvent<V>(virtual.javaClass)
