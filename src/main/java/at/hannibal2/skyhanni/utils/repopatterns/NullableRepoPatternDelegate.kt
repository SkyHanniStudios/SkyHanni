package at.hannibal2.skyhanni.utils.repopatterns

import java.util.regex.Pattern
import kotlin.reflect.KProperty

class NullableRepoPatternDelegate(
    private val delegate: RepoPattern?,
) {
    operator fun provideDelegate(thisRef: Any?, property: KProperty<*>): NullableRepoPatternDelegate {
        delegate?.provideDelegate(thisRef, property)
        return this
    }

    operator fun getValue(thisRef: Any?, property: KProperty<*>): Pattern? {
        return delegate?.getValue(thisRef, property)
    }
}
