package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.test.command.ErrorManager
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

abstract class OtherModsSettings protected constructor(protected val modConfigPath: String) {

    companion object {
        val aaron: OtherModsSettings = AaronModSettings()
        val skycubed: OtherModsSettings = SkyCubedSettings()
    }

    fun isEnabled(path: String): Boolean = getBoolean(path) ?: false
    fun getBoolean(path: String): Boolean? = getConfigValue(path) as? Boolean
    fun setBoolean(path: String, value: Boolean): Boolean = setConfigValue(path, value)
    abstract fun getConfigValue(path: String): Any?
    abstract fun setConfigValue(path: String, value: Any): Boolean

    protected val classCache = ConcurrentHashMap<String, Class<*>>()

    protected fun loadClass(path: String = modConfigPath): Class<*>? =
        runCatching {
            classCache.getOrPut(path) {
                Class.forName(path)
            }
        }.getOrNull()

    open fun clearCaches() {
        classCache.clear()
    }
}

open class ChainedSettings(modConfigPath: String) : OtherModsSettings(modConfigPath) {

    override fun getConfigValue(path: String): Any? {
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

    override fun setConfigValue(path: String, value: Any): Boolean {
        loadClass(modConfigPath) ?: return false
        val chain = getChain(path)
        if (chain.size < 2) return false

        val [rootInstance, firstField] = getOptionPair(chain[0].name) ?: return false
        var current: Any? = runCatching { firstField.get(rootInstance) }.getOrNull()

        for (field in chain.drop(1).dropLast(1)) {
            current = current?.let { runCatching { field.get(it) }.getOrNull() } ?: return false
        }

        return runCatching {
            chain.last().set(current, value)
        }.isSuccess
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

    protected fun getOptionPair(rootName: String): Pair<Any?, Field>? {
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

    protected val chainCache = ConcurrentHashMap<Pair<String, String>, List<Field>>()
    protected val fieldCache = ConcurrentHashMap<Triple<String, Class<*>, String>, Field>()

    protected fun getField(modPath: String, clazz: Class<*>, name: String): Field =
        fieldCache.getOrPut(Triple(modPath, clazz, name)) {
            runCatching {
                clazz.getField(name).apply { isAccessible = true }
            }.getOrElse {
                clazz.getDeclaredField(name).apply { isAccessible = true }
            }
        }

    override fun clearCaches() {
        super.clearCaches()
        chainCache.clear()
        fieldCache.clear()
    }
}

// https://github.com/AzureAaron/aaron-mod/blob/master/src/main/java/net/azureaaron/mod/config/AaronModConfigManager.java
private class AaronModSettings : ChainedSettings("net.azureaaron.mod.config.AaronModConfigManager") {

    override fun setConfigValue(path: String, value: Any): Boolean {
        val managerClass = loadClass(modConfigPath) ?: return false
        val chain = getChain(path)
        if (chain.size < 2) return false

        val updateMethod = managerClass.methods.firstOrNull {
            it.name == "update" && it.parameterCount == 1 &&
                Consumer::class.java.isAssignableFrom(it.parameterTypes[0])
        } ?: run {
            ErrorManager.logErrorStateWithData(
                "Could not resolve Aaron's Mod's config updater",
                "No method named 'update' was found in Aaron's Mod's config class",
                "path" to path,
                "value" to value,
                "modConfigPath" to modConfigPath,
            )
            return false
        }

        var updated = false

        runCatching {
            updateMethod.invoke(
                null,
                Consumer<Any> { config ->
                    var current: Any? = config

                    for (field in chain.dropLast(1)) {
                        current = current?.let { field.get(it) } ?: return@Consumer
                    }

                    chain.last().set(current, value)
                    updated = true
                }
            )
        }.onFailure {
            ErrorManager.logErrorWithData(
                it,
                "Failed to update Aaron's Mod's config value at '$path'",
                "path" to path,
                "value" to value,
                "modConfigPath" to modConfigPath,
            )
            return false
        }

        if (!updated) {
            ErrorManager.logErrorStateWithData(
                "Could not resolve Aaron's Mod's config at '$path'",
                "Aaron's Mod's config did not update",
                "path" to path,
                "value" to value,
                "modConfigPath" to modConfigPath,
            )
            return false
        }

        return true
    }
}

private class SkyCubedSettings : OtherModsSettings("tech.thatgravyboat.skycubed.config.Config") {

    override fun getConfigValue(path: String): Any? =
        invoke(findDelegateForPath(path), "get")

    override fun setConfigValue(path: String, value: Any): Boolean =
        invokeSuccessfully(findDelegateForPath(path), "set", value)

    private fun resolveDelegate(path: String): Any? {
        val segments = path.split('.')
        if (segments.any(String::isBlank)) return null

        var owner = loadClass(modConfigPath)?.let {
            runCatching {
                it.getField("INSTANCE").get(null)
            }.getOrNull()
        } ?: return null

        for (id in segments.dropLast(1)) {
            owner = resolveObject(owner, id) ?: return null
        }

        val element = findElement(owner, segments.last()) ?: return null
        return findDelegate(owner, element)
    }

    private fun resolveObject(owner: Any, id: String): Any? =
        (readField(owner, "categories") as? Map<*, *>)?.get(id)
            ?: findElement(owner, id)?.let { element ->
                val entry = invoke(element, "entry") ?: return@let null
                invoke(entry, "instance") ?: readField(entry, "instance")
            }

    private fun findElement(owner: Any, id: String): Any? =
        (readField(owner, "elements") as? Iterable<*>)
            ?.firstOrNull { id == invoke(it, "id") }

    private fun findDelegate(owner: Any, element: Any): Any? {
        val entry = invoke(element, "entry") ?: return null

        val captures = fields(entry.javaClass)
            .mapNotNull { fieldValue(entry, it) }
            .filterIsInstance<Function<*>>()
            .flatMap { callback ->
                fields(callback.javaClass)
                    .mapNotNull { fieldValue(callback, it) }
            }

        return fields(owner.javaClass)
            .firstNotNullOfOrNull { field ->
                if (!field.name.endsWith($$"$delegate")) {
                    return@firstNotNullOfOrNull null
                }

                val delegate = fieldValue(owner, field) ?: return@firstNotNullOfOrNull null
                val parent = invoke(delegate, "getParent")

                delegate.takeIf { _ ->
                    parent != null && captures.any { it === parent }
                }
            }
    }

    private fun rawInvoke(target: Any?, name: String, vararg args: Any?): Result<Any?>? {
        if (target == null) return null
        val method = target.javaClass.methods.firstOrNull {
            it.name == name && it.parameterCount == args.size
        } ?: return null

        return runCatching { method.invoke(target, *args) }
    }

    private fun invoke(target: Any?, name: String, vararg args: Any?): Any? =
        rawInvoke(target, name, *args)?.getOrNull()

    private fun invokeSuccessfully(target: Any?, name: String, vararg args: Any?): Boolean =
        rawInvoke(target, name, *args)?.isSuccess ?: false

    private fun readField(owner: Any, name: String): Any? =
        fields(owner.javaClass)
            .firstOrNull { it.name == name }
            ?.let { fieldValue(owner, it) }

    private fun fieldValue(owner: Any, field: Field): Any? =
        runCatching {
            field.trySetAccessible()
            field.get(owner.takeUnless { Modifier.isStatic(field.modifiers) })
        }.getOrNull()

    private fun fields(clazz: Class<*>) =
        generateSequence(clazz) { it.superclass }
            .flatMap { it.declaredFields.asSequence() }

    private val delegateCache = ConcurrentHashMap<String, Any>()

    private fun findDelegateForPath(path: String): Any? {
        delegateCache[path]?.let { return it }

        val delegate = resolveDelegate(path) ?: return null
        return delegateCache.putIfAbsent(path, delegate) ?: delegate
    }

    override fun clearCaches() {
        super.clearCaches()
        delegateCache.clear()
    }
}
