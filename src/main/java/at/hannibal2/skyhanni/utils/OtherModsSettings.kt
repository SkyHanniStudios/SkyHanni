package at.hannibal2.skyhanni.utils

import java.lang.reflect.Field
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

open class OtherModsSettings protected constructor(protected val modConfigPath: String) {

    companion object {
        private val classCache = ConcurrentHashMap<String, Class<*>>()
        private val fieldCache = ConcurrentHashMap<Triple<String, Class<*>, String>, Field>()

        fun aaron(): OtherModsSettings = AaronModSettings()

        internal fun loadClass(path: String): Class<*>? =
            runCatching { classCache.getOrPut(path) { Class.forName(path) } }
                .getOrNull()

        internal fun getField(modPath: String, clazz: Class<*>, name: String): Field =
            fieldCache.getOrPut(Triple(modPath, clazz, name)) {
                runCatching {
                    clazz.getField(name).apply { isAccessible = true }
                }.getOrElse {
                    clazz.getDeclaredField(name).apply { isAccessible = true }
                }
            }

        fun clearCaches() {
            classCache.clear()
            fieldCache.clear()
        }
    }

    fun isLoaded(): Boolean = loadClass(modConfigPath) != null

    private val chainCache = ConcurrentHashMap<Pair<String, String>, List<Field>>()

    fun isEnabled(path: String): Boolean = getBoolean(path) ?: false
    fun getBoolean(path: String): Boolean? = getNestedValue(path) as? Boolean
    fun setBoolean(path: String, value: Boolean) = setNestedValue(path, value)
    fun getConfigValue(path: String): Any? = getNestedValue(path)
    fun setConfigValue(path: String, value: Any) = setNestedValue(path, value)

    protected open fun getNestedValue(path: String): Any? {
        loadClass(modConfigPath) ?: return null
        val chain = getChain(path)
        if (chain.isEmpty()) return null

        val [rootInstance, firstField] = getOptionPair(chain[0].name) ?: return null
        var current: Any? = runCatching { firstField.get(rootInstance) }.getOrNull()

        for (field in chain.drop(1)) {
            current = current?.let { runCatching { field.get(it) }.getOrNull() } ?: return null
        }
        return current
    }

    protected open fun setNestedValue(path: String, value: Any) {
        loadClass(modConfigPath) ?: return
        val chain = getChain(path)
        if (chain.size < 2) return

        val [rootInstance, firstField] = getOptionPair(chain[0].name) ?: return
        var current: Any? = runCatching { firstField.get(rootInstance) }.getOrNull()

        for (field in chain.drop(1).dropLast(1)) {
            current = current?.let { runCatching { field.get(it) }.getOrNull() } ?: return
        }
        val _ = runCatching { chain.last().set(current, value) }
    }

    protected fun getChain(path: String): List<Field> =
        chainCache.computeIfAbsent(modConfigPath to path) { buildFieldChain(path) }

    private fun buildFieldChain(path: String): List<Field> {
        val segments = path.split('.')
        val rootPair = getOptionPair(segments.first()) ?: return emptyList()
        val fields = mutableListOf(rootPair.second)
        var currentClass = rootPair.second.type
        for (segment in segments.drop(1)) {
            val field = getField(modConfigPath, currentClass, segment)
            fields += field
            currentClass = field.type
        }
        return fields
    }

    private fun getOptionPair(rootName: String): Pair<Any?, Field>? {
        val cfgClass = loadClass(modConfigPath) ?: return null
        val _ = runCatching {
            val field = getField(modConfigPath, cfgClass, rootName)
            return null to field
        }
        return runCatching {
            val instance = cfgClass.getMethod("get").invoke(null)!!
            val field = getField(modConfigPath, instance.javaClass, rootName)
            instance to field
        }.getOrNull()
    }

    fun clearCaches() {
        Companion.clearCaches()
        chainCache.clear()
    }
}

private class AaronModSettings : OtherModsSettings("net.azureaaron.mod.config.AaronModConfigManager") {

    override fun getNestedValue(path: String): Any? {
        val managerClass = loadClass(modConfigPath) ?: return null
        val config = runCatching { managerClass.getMethod("get").invoke(null) }.getOrNull() ?: return null
        val chain = getChain(path)
        if (chain.isEmpty()) return null

        var current: Any? = config
        for (field in chain) {
            current = current?.let { runCatching { field.get(it) }.getOrNull() } ?: return null
        }
        return current
    }

    override fun setNestedValue(path: String, value: Any) {
        val managerClass = loadClass(modConfigPath) ?: return
        val chain = getChain(path)
        if (chain.size < 2) return
        val updateMethod = managerClass.methods.firstOrNull {
            it.name == "update" && it.parameterCount == 1 &&
                Consumer::class.java.isAssignableFrom(it.parameterTypes[0])
        } ?: return

        val _ = runCatching {
            updateMethod.invoke(
                null,
                Consumer<Any> { config ->
                    var current: Any? = config
                    for (field in chain.dropLast(1)) {
                        current = current?.let { field.get(it) } ?: return@Consumer
                    }
                    chain.last().set(current, value)
                }
            )
        }
    }
}
