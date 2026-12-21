package at.hannibal2.skyhanni.api.enoughupdates

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.data.PetData
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.NEURaritySpecificPetNums
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.NeuItemJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.NeuPetNumsJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.NeuPetsJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.recipe.NeuAbstractRecipe
import at.hannibal2.skyhanni.data.repo.ChatProgressUpdates
import at.hannibal2.skyhanni.data.repo.filesystem.RepoFileSystem
import at.hannibal2.skyhanni.events.NeuRepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ComponentUtils
import at.hannibal2.skyhanni.utils.DeferredItemStack
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.setLore
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatIntOrNull
import at.hannibal2.skyhanni.utils.PrimitiveRecipe
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getPetInfo
import at.hannibal2.skyhanni.utils.StringUtils.cleanString
import at.hannibal2.skyhanni.utils.StringUtils.removeUnusedDecimal
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.mapNotNullAsync
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.compat.getIdentifierString
import at.hannibal2.skyhanni.utils.compat.getVanillaItem
import at.hannibal2.skyhanni.utils.compat.setCustomItemName
import at.hannibal2.skyhanni.utils.itemType
import at.hannibal2.skyhanni.utils.json.fromJsonOrNull
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import net.minecraft.SharedConstants
import net.minecraft.core.HolderLookup
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.nbt.TagParser
import net.minecraft.resources.RegistryOps
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStackTemplate
import java.util.TreeMap
import kotlin.jvm.optionals.getOrNull
import kotlin.math.floor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class NeuItemOverlayCandidate(
    val internalName: String,
    val version: Int,
    val path: String,
)

internal class NeuItemOverlay(
    val itemId: String,
    val components: CompoundTag,
    val path: String,
) {
    @Volatile
    private var patch: DataComponentPatch? = null
    @Volatile
    private var patchOps: RegistryOps<Tag>? = null

    /**
     * Components such as enchantments or banner patterns are backed by registries that the client only receives from
     * the server, so the patch can not be built while the repo is loading.
     */
    fun componentPatch(ops: RegistryOps<Tag>): DataComponentPatch? {
        val currentOps = patchOps
        if (currentOps === ops) return patch

        synchronized(this) {
            if (patchOps === ops) return patch

            val parsedPatch = DataComponentPatch.CODEC.parse(ops, components).resultOrPartial { error ->
                ErrorManager.logErrorStateWithData(
                    error,
                    "Failed to parse NEU item overlay components for item $itemId",
                    "itemId" to itemId,
                    "path" to path,
                )
            }.getOrNull()

            patch = parsedPatch
            patchOps = ops
            return parsedPatch
        }
    }
}

// Most functions are taken from NotEnoughUpdates
@SkyHanniModule
object EnoughUpdatesManager {
    private val loadingMutex = Mutex()
    private val itemMap = TreeMap<NeuInternalName, NeuItemJson>()
    private val internalNameSet: MutableSet<NeuInternalName> = mutableSetOf()
    private val itemStackCache = mutableMapOf<NeuInternalName, SafeItemStack>()
    private val displayNameCache = mutableMapOf<NeuInternalName, String>()
    private val recipesMap = HashMap<NeuInternalName, MutableSet<PrimitiveRecipe>>()

    private var neuPetsJson: NeuPetsJson? = null
    private var neuPetNums: NeuPetNumsJson? = null
    private var repoItemFileCount = 0

    private var overlayOps: RegistryOps<Tag>? = null
    private var overlayOpsRegistries: HolderLookup.Provider? = null

    val titleWordMap = TreeMap<String, MutableMap<String, MutableList<Int>>>()

    fun getInternalNames() = internalNameSet
    fun getItemInformation() = itemMap

    fun inLoadingState() = loadingMutex.isLocked

    /**
     * Called by the Neu Repo Manager when the NEU repo is reloaded.
     */
    suspend fun reloadItemsFromRepo(progress: ChatProgressUpdates): Unit = loadingMutex.withLock {
        progress.update("reloadItemsFromRepo")
        progress.update("clearing caches and maps")
        itemStackCache.clear()
        displayNameCache.clear()
        itemMap.clear()
        internalNameSet.clear()
        titleWordMap.clear()
        recipesMap.clear()

        val tempItemMap = TreeMap<NeuInternalName, NeuItemJson>()
        loadItemMap(progress, tempItemMap)

        progress.update("synchronized itemMap")
        itemMap.putAll(tempItemMap)
        progress.update("putAll tempItemMap")
        internalNameSet.addAll(itemMap.keys)
    }

    fun getRecipesFor(internalName: NeuInternalName): Set<PrimitiveRecipe> = recipesMap.getOrDefault(internalName, emptySet())

    private suspend fun loadItemMap(progress: ChatProgressUpdates, tempItemMap: TreeMap<NeuInternalName, NeuItemJson>) = coroutineScope {
        progress.update("loadItemMap")
        val fileSystem = EnoughUpdatesRepoManager.repoFileSystem
        val list = fileSystem.listFiles("items", "json")
        val overlays = fileSystem.findNeuItemOverlayCandidates()
        val worldDataVersion = SharedConstants.WORLD_VERSION
        repoItemFileCount = list.size
        progress.innerProgressStart(list.size)
        // Todo, instead of mapping this in a massive function, stream them to File objects (relatively cheap),
        //  and use `.readAsJson()`, `readRaw()`, or `readBytes()`
        val parsedItems = list.mapNotNullAsync { name ->
            try {
                val internalName = name.removeSuffix(".json")
                val itemJson = fileSystem.readJson("items/$name").asJsonObject
                val tryParsedItem = parseItem(itemJson)
                progress.innerProgressStep()
                val parsedItem = tryParsedItem ?: return@mapNotNullAsync null
                val itemInternalName = internalName.toInternalName()
                parsedItem.applySelectedNeuItemOverlay(
                    internalName = internalName,
                    candidates = overlays[internalName].orEmpty(),
                    fileSystem = fileSystem,
                    worldDataVersion = worldDataVersion,
                )
                itemInternalName to parsedItem
            } catch (e: Exception) {
                progress.update("Failed to parse item: $name")
                ErrorManager.logErrorWithData(e, "Failed to parse item: $name")
                null
            }
        }
        parsedItems.forEach { (internalName, item) ->
            tempItemMap[internalName] = item
            // Crafting type recipe
            item.recipe?.loadAndRegister(item)
            // Other types of recipes
            item.recipes.forEach { recipe -> recipe.loadAndRegister(item) }
            // Title word map
            item.displayName?.let { displayName ->
                for ((index, str) in displayName.split(" ").withIndex()) {
                    val cleanedStr = str.cleanString()
                    val internalMap = titleWordMap.getOrPut(cleanedStr) { TreeMap() }
                    val indexList = internalMap.getOrPut(internalName.asString()) { mutableListOf() }
                    indexList.add(index)
                }
            }
        }
    }

    private fun String.toOverlayCandidate(version: Int): NeuItemOverlayCandidate = NeuItemOverlayCandidate(
        internalName = this.removeSuffix(".snbt"),
        version = version,
        path = "itemsOverlay/$version/$this"
    )

    internal fun RepoFileSystem.findNeuItemOverlayCandidates() = listDirectories("itemsOverlay").mapNotNull {
        it.formatIntOrNull()
    }.flatMap { version ->
        listFiles("itemsOverlay/$version", "snbt").map {
            it.toOverlayCandidate(version)
        }
    }.groupBy { it.internalName }

    internal fun selectNeuItemOverlayCandidate(
        candidates: List<NeuItemOverlayCandidate>,
        worldDataVersion: Int,
    ): NeuItemOverlayCandidate? {
        return candidates
            .filter { it.version <= worldDataVersion }
            .maxByOrNull { it.version }
            ?: candidates.minByOrNull { it.version }
    }

    internal fun parseNeuItemOverlay(snbt: String, path: String): NeuItemOverlay {
        val rootTag = TagParser.parseCompoundFully(snbt)
        val id = rootTag.getString("id").orElseThrow {
            IllegalArgumentException("NEU item overlay is missing id")
        }
        val components = rootTag.getCompound("components").orElseThrow {
            IllegalArgumentException("NEU item overlay is missing components")
        }
        return NeuItemOverlay(id, components, path)
    }

    private fun currentOverlayOps(): RegistryOps<Tag>? {
        val registries = MinecraftCompat.localWorldOrNull?.registryAccess() ?: return null
        overlayOps?.takeIf { overlayOpsRegistries === registries }?.let { return it }
        return RegistryOps.create(NbtOps.INSTANCE, registries).also {
            overlayOps = it
            overlayOpsRegistries = registries
        }
    }

    private fun NeuItemJson.overlayComponentPatch(): DataComponentPatch? {
        val overlay = itemOverlay ?: return null
        val ops = currentOverlayOps() ?: return null
        return overlay.componentPatch(ops)
    }

    internal fun NeuItemJson.applySelectedNeuItemOverlay(
        internalName: String,
        candidates: List<NeuItemOverlayCandidate>,
        fileSystem: RepoFileSystem,
        worldDataVersion: Int,
    ) {
        (val version, val path) = selectNeuItemOverlayCandidate(candidates, worldDataVersion) ?: return
        runCatching {
            val snbt = fileSystem.readText(path)
            val overlay = parseNeuItemOverlay(snbt, path)
            itemId = overlay.itemId
            itemOverlay = overlay
        }.onFailure {
            ErrorManager.logErrorWithData(
                it,
                "Failed to parse NEU item overlay for item $internalName",
                extraData = listOf(
                    "internalName" to internalName,
                    "selectedOverlayVersion" to version,
                    "path" to path,
                    "worldDataVersion" to worldDataVersion,
                ).toTypedArray(),
            )
        }
    }

    private fun NeuAbstractRecipe.loadAndRegister(itemJson: NeuItemJson) {
        val ingredients = this.getPrimitiveInputs(itemJson).toSet()
        val outputs = this.getPrimitiveOutputs(itemJson).toSet()
        val recipe = PrimitiveRecipe(
            ingredients,
            outputs,
            recipeType = this.type,
            shouldUseForCraftCost = this.type.useForCraftCost,
        )
        for (internalName in recipe.outputs) {
            val recipeSet = recipesMap.getOrPut(internalName.internalName) { mutableSetOf() }
            recipeSet.add(recipe)
        }
    }

    private fun parseItem(json: JsonObject): NeuItemJson? = runCatching {
        val itemJson: NeuItemJson = ConfigManager.gson.fromJsonOrNull<NeuItemJson>(json) ?: return@runCatching null
        itemJson.itemId.getVanillaItem()?.let { mcItem ->
            itemJson.itemId = mcItem.getIdentifierString()
        }
        return itemJson
    }.getOrThrow()

    fun getItemById(id: String): NeuItemJson? = getItemById(id.toInternalName())
    fun getItemById(internalName: NeuInternalName): NeuItemJson? =
        if (inLoadingState()) null
        else itemMap[internalName]

    fun stackToJson(stack: SafeItemStack): JsonObject {
        @Suppress("DEPRECATION")
        val lore = stack.getLore()

        val json = JsonObject()
        json.addProperty("itemid", stack.itemType.getIdentifierString())
        json.addProperty("displayname", stack.hoverName.formattedTextCompatLeadingWhiteLessResets())
        json.add("nbttag", ComponentUtils.convertToNeuNbtInfoJson(stack))

        val jsonLore = JsonArray()
        for (line in lore) {
            jsonLore.add(JsonPrimitive(line))
        }
        json.add("lore", jsonLore)
        return json
    }

    fun neuItemToStack(neuItem: NeuItemJson, useCache: Boolean = true, useReplacements: Boolean = false): SafeItemStack =
        neuItem.toStack(useCache, useReplacements)

    private fun NeuItemJson?.toStack(
        useCache: Boolean = true,
        useReplacements: Boolean = false,
    ): SafeItemStack {
        this ?: return SafeItemStack.EMPTY

        var usingCache = useCache && !useReplacements
        if (internalName.asString() == "_") usingCache = false
        if (usingCache) itemStackCache[internalName]?.let { return it.copy() }

        val modernItemId = if (itemOverlay != null) {
            itemId
        } else {
            ComponentUtils.convertMinecraftIdToModern(itemId, damage ?: 0)
        }
        val baseItem = modernItemId.getVanillaItem() ?: return SafeItemStack.EMPTY

        return buildDeferredStack(baseItem, count ?: 1, useReplacements).also { if (usingCache) itemStackCache[internalName] = it }.copy()
    }

    private fun NeuItemJson.buildDeferredStack(baseItem: Item, countVal: Int, useReplacements: Boolean): SafeItemStack {
        val neuItemRef = this
        val factory: () -> ItemStackTemplate = {
            val freshStack = ItemStackTemplate(baseItem, countVal).create()
            ComponentUtils.convertToComponents(freshStack, neuItemRef.neuNbt)
            neuItemRef.overlayComponentPatch()?.let(freshStack::applyComponents)
            var innerReplacements = emptyMap<String, String>()
            if (useReplacements) {
                innerReplacements = freshStack.getPetLoreReplacements()
                neuItemRef.displayName?.let {
                    var name = it
                    for ((key, value) in innerReplacements) name = name.replace("{$key}", value)
                    freshStack.setCustomItemName(name)
                }
            }
            neuItemRef.lore.takeIfNotEmpty()?.let {
                val componentLore = processLore(neuItemRef.lore, innerReplacements).map { line -> line.value.asComponent() }
                freshStack.setLore(componentLore)
            }
            ItemStackTemplate.fromNonEmptyStack(freshStack)
        }
        return DeferredItemStack(baseItem, factory, countVal)
    }

    private fun SafeItemStack?.getPetLoreReplacements(): Map<String, String> {
        val petInfo = this?.getPetInfo() ?: return emptyMap()
        val properInternalName = petInfo.type
        // We let PetData do the heavy lifting of parsing the pet info
        val petData = PetData(petInfo)
        return buildMap {
            put("LVL", petData.getLevelReplacement(properInternalName))
            val raritySpecific = neuPetNums?.get(properInternalName)?.get(petData.rarity) ?: return@buildMap
            if (petData.level == 0) addUnlevelledStatReplacements(raritySpecific)
            else addLevelledStatReplacements(petData, raritySpecific)
        }
    }

    private fun PetData.getLevelReplacement(properInternalName: String): String {
        return if (level != 0) level.toString()
        else neuPetsJson?.customPetLeveling?.get(properInternalName)?.let { petLeveling ->
            val maxLevel = petLeveling.maxLevel ?: 100
            "1➡$maxLevel"
        } ?: "1➡100"
    }

    /**
     * Displays stat ranges for pets in the case there is not a static level to check stats of.
     */
    private fun MutableMap<String, String>.addUnlevelledStatReplacements(nums: NEURaritySpecificPetNums) {
        val otherNumsMin = nums.min.otherNums
        val otherNumsMax = nums.max.otherNums

        val addZero = nums.statLevellingType == 1

        for (i in otherNumsMax.indices) {
            val start = if (addZero) "0➡" else ""
            this[i.toString()] = "$start${otherNumsMin[i]}➡${otherNumsMax[i]}"
        }

        for ((stat, statMax) in nums.max.statNums) {
            val statMin = nums.min.statNums[stat] ?: continue
            val start = "${if (addZero) "0➡" else ""}${if (statMin > 0) "+" else ""}"
            this[stat.name] = "$start$statMin➡$statMax"
        }
    }

    /**
     * Adds 'true' calculated stats based on pet level.
     */
    private fun MutableMap<String, String>.addLevelledStatReplacements(petData: PetData, nums: NEURaritySpecificPetNums) {
        val level = petData.level
        val otherNumsMin = nums.min.otherNums
        val otherNumsMax = nums.max.otherNums

        val minStatLevel = nums.minStatsLevel ?: 0
        val maxStatLevel = nums.maxStatsLevel ?: 100
        val statLevellingType = nums.statLevellingType ?: -1
        val statsLevel = if (statLevellingType in 0..1) {
            if (level < minStatLevel) 1
            else if (level < maxStatLevel) level - minStatLevel + 1
            else maxStatLevel - minStatLevel + 1
        } else level

        val minMix = (maxStatLevel - (minStatLevel - (if (statLevellingType == -1) 0 else 1)) - statsLevel) / 99f
        val maxMix = (statsLevel - 1) / 99f
        for (i in otherNumsMax.indices) {
            val num = otherNumsMin[i] * minMix + otherNumsMax[i] * maxMix
            this[i.toString()] = if (statLevellingType == 1 && level < minStatLevel) "0"
            else (floor(num * 10) / 10f).removeUnusedDecimal()
        }

        for ((stat, statMax) in nums.max.statNums) {
            this[stat.name] = if (statLevellingType == 1 && level < minStatLevel) "0"
            else {
                val statMin = nums.min.statNums[stat] ?: continue
                val num = statMin * minMix + statMax * maxMix
                val baseFormat = (if (statMin > 0) "+" else "")
                baseFormat + (floor(num * 10) / 10).removeUnusedDecimal()
            }
        }
    }

    private fun processLore(lore: List<String>, replacements: Map<String, String>): List<StringTag> = buildList {
        lore.forEach { line ->
            var replacedLine = line
            for ((key, value) in replacements) {
                replacedLine = replacedLine.replace("{$key}", value)
            }
            add(StringTag.valueOf(replacedLine))
        }
    }

    fun getDisplayName(internalName: NeuInternalName): String = displayNameCache.getOrPut(internalName) {
        // Intentionally toString() instead of asString() to indicate failure
        val itemInfo = getItemById(internalName) ?: return@getOrPut internalName.toString()
        itemInfo.displayName ?: run {
            ErrorManager.skyHanniError("No display name for $internalName")
        }
    }

    @HandleEvent
    fun onNeuRepoReload(event: NeuRepositoryReloadEvent) {
        neuPetsJson = event.getConstant<NeuPetsJson>("pets")
        neuPetNums = event.getConstant<NeuPetNumsJson>("petnums")
        if (itemMap.isNotEmpty()) {
            ChatUtils.chat("Reloaded ${itemMap.size.addSeparators()} items in the NEU repo")
        }
    }

    fun reportItemStatus() {
        val loadedItems = itemMap.size
        val directorySize = repoItemFileCount

        val status = when {
            directorySize == 0 -> "§cNo item directory entries found!"
            loadedItems == 0 -> "§cNo items loaded!"
            loadedItems < directorySize -> "§eLoaded $loadedItems/$directorySize items"
            loadedItems > directorySize -> "§eLoaded Items: $loadedItems (more than directory size)"
            else -> "§aLoaded all $loadedItems items!"
        }
        ChatUtils.chat("  §aNEU Repo Item Status:\n  $status", prefix = false)
    }

    fun reportRecipeStatus() {
        val loadedRecipes = recipesMap.values.sumOf { it.size }
        val status = when {
            loadedRecipes == 0 -> "§cNo recipes loaded!"
            else -> "§aLoaded $loadedRecipes recipes!"
        }
        ChatUtils.chat("  §aNEU Repo Recipe Status:\n  $status", prefix = false)
    }

    fun reportItemOverlayStatus() {
        val loadedItems = itemMap.values.count { it.itemOverlay != null }
        val directorySize = EnoughUpdatesRepoManager.repoFileSystem.findNeuItemOverlayCandidates().size

        val status = when {
            directorySize == 0 -> "§cNo item directory entries found!"
            loadedItems == 0 -> "§cNo items loaded!"
            loadedItems < directorySize -> "§eLoaded $loadedItems/$directorySize items"
            loadedItems > directorySize -> "§eLoaded Items: $loadedItems (more than directory size)"
            else -> "§aLoaded all $loadedItems items!"
        }
        ChatUtils.chat("  §aNEU Repo Item Overlay Status:\n  $status", prefix = false)
    }
}
