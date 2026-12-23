package at.hannibal2.skyhanni.utils.repopatterns

import kotlin.reflect.KProperty

data class RepoPatternOwner(
    val ownerClass: String,
    val property: String,
    val entry: String,
) {
    companion object {
        fun of(thisRef: Any?, property: KProperty<*>): RepoPatternOwner? {
            thisRef ?: return null
            val enumEntry = thisRef as? Enum<*>
            val ownerClass = enumEntry?.declaringJavaClass ?: thisRef.javaClass
            return RepoPatternOwner(ownerClass.name, property.name, enumEntry?.name.orEmpty())
        }
    }
}
