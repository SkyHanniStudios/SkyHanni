package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.model.SkyHanniInventoryContainer
import at.hannibal2.skyhanni.events.BlockClickEvent
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.BlockUtils.getBlockAt
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceSqToPlayer
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.StringUtils.subMapOfStringsStartingWith
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.removeIf
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.level.block.ChestBlock
import java.util.NavigableMap
import java.util.TreeMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex

@SkyHanniModule
object StorageApi {

    private val storage: NavigableMap<String, SkyHanniInventoryContainer>
        get() = ProfileStorageData.storageProfiles?.data ?: TreeMap()

    private var saveJob: Job? = null
    private val saveMutex = Mutex()

    private val patternGroup = RepoPattern.group("storage")

    /**
     * REGEX-TEST: Ender Chest
     * REGEX-TEST: Ender Chest (1/9)
     */
    private val enderChestPattern by patternGroup.pattern(
        "enderchest",
        "Ender Chest(?: \\((?<page>\\d+)/\\d+\\))?",
    )

    /**
     * REGEX-TEST: Jumbo Backpack (Slot #2)
     * REGEX-TEST: Small Backpack ✦ (Slot #9)
     */
    private val backpackPattern by patternGroup.pattern(
        "backpack.colorless",
        ".* Backpack (?:✦ )?\\(Slot #(?<page>\\d+)\\)",
    )

    /**
     * REGEX-TEST: Rift Storage (1/2)
     * REGEX-TEST: Rift Storage
     */
    private val riftStoragePattern by patternGroup.pattern(
        "rift",
        "Rift Storage(?: \\((?<page>\\d+)/\\d+\\))?",
    )

    val accessStorage: Map<String, SkyHanniInventoryContainer> get() = storage
    val enderChest: Map<String, SkyHanniInventoryContainer> get() = subMapOfStringsStartingWith("Ender Chest", storage)
    val backpack: Map<String, SkyHanniInventoryContainer> get() = subMapOfStringsStartingWith("Backpack", storage)
    val riftStorage: Map<String, SkyHanniInventoryContainer> get() = subMapOfStringsStartingWith("Rift Storage", storage)
    private val mutableIslandChest: MutableMap<String, SkyHanniInventoryContainer>
        get() = subMapOfStringsStartingWith(
            "Private Island Chest",
            storage,
        )
    val islandChest: Map<String, SkyHanniInventoryContainer> get() = mutableIslandChest

    var currentStorage: SkyHanniInventoryContainer? = null
        private set

    /** [displayName] is also the key prefix of the saved storage data. Changing it orphans that data. */
    enum class StorageType(val displayName: String) {
        ENDER_CHEST("Ender Chest"),
        BACKPACK("Backpack"),
        RIFT_STORAGE("Rift Storage"),
    }

    data class StorageInventory(val type: StorageType, val page: Int)

    /** Strips color codes before matching. Ender Chest and Rift Storage titles without a page count as page 1. */
    fun getStorageInventoryOrNull(inventoryName: String): StorageInventory? {
        val name = inventoryName.removeColor()
        for (type in StorageType.entries) {
            val pattern = when (type) {
                ENDER_CHEST -> enderChestPattern
                BACKPACK -> backpackPattern
                RIFT_STORAGE -> riftStoragePattern
            }
            pattern.matchMatcher(name) {
                return StorageInventory(type, groupOrNull("page")?.formatInt() ?: 1)
            }
        }
        return null
    }

    fun isStorageInventory(inventoryName: String): Boolean = getStorageInventoryOrNull(inventoryName) != null

    @HandleEvent(onlyOnSkyblock = true)
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        val inventory = event.inventoryItemsWithNull.values
        getStorageInventoryOrNull(event.inventoryName)?.let { (type, page) ->
            handleRead("${type.displayName} $page", inventory)
            return
        }
        @Suppress("IsInIslandEarlyReturn")
        if (!IslandType.PRIVATE_ISLAND.isInIsland() || !isPrivateIslandStorageEnabled()) return
        if (InventoryUtils.isInNormalChest(event.inventoryName)) {
            handlePrivateIslandRead(inventory)
        }
    }

    private var shouldReCheck = false
    private var shouldSave = false

    @HandleEvent(GuiContainerEvent.SlotClickEvent::class, onlyOnSkyblock = true)
    private fun onGuiContainerSlotClick() {
        if (currentStorage == null) return
        shouldReCheck = true
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onTick() {
        if (!shouldReCheck) return
        currentStorage?.items = InventoryUtils.getItemsInOpenChestWithNull().map { it.item }.drop(9)
        shouldReCheck = false
        shouldSave = true
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onSecondPassed() {
        if (!shouldSave || saveJob?.isActive == true) return
        setupSaveJob()
    }

    private fun setupSaveJob() {
        saveJob = SkyHanniMod.launchIOCoroutineWithMutex("storage api save", saveMutex) {
            if (!shouldSave) return@launchIOCoroutineWithMutex
            SkyHanniMod.configManager.saveConfig(ConfigFileType.STORAGE, "Updated Items")
            shouldSave = false
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onSecondPassed(event: SecondPassedEvent) {
        if (!event.repeatSeconds(60) || !isPrivateIslandStorageEnabled()) return
        mutableIslandChest.removeIf { [_, chest] ->
            if (chest.primaryCords == null) {
                ErrorManager.logErrorStateWithData(
                    "Something went wrong during Private Island cleanup",
                    "Tried to remove a container that isn't a chest",
                    "Chest" to chest,
                    "Storage" to accessStorage,
                )
                return@removeIf false
            }
            when {
                chest.primaryCords.distanceSqToPlayer() > 30 * 30 -> false
                chest.primaryCords.getBlockAt() !is ChestBlock -> true
                chest.secondaryCords == null -> getNeighborBlocks(chest.primaryCords).any { it.second is ChestBlock }
                else -> chest.secondaryCords.getBlockAt() !is ChestBlock
            }.also {
                if (it) ChatUtils.debug("Removed Private Island Chest at: ${chest.primaryCords}")
            }
        }
    }

    private fun handleRead(name: String, inventory: Collection<SafeItemStack?>) {
        val saneInventory = inventory.drop(9)
        val old = storage[name]
        val stored: SkyHanniInventoryContainer
        if (old == null) {
            stored = SkyHanniInventoryContainer(name, 9, saneInventory)
            storage[name] = stored
            return
        } else {
            stored = old
            old.items = saneInventory
        }
        currentStorage = stored
        shouldSave = true
    }

    private fun handlePrivateIslandRead(inventory: Collection<SafeItemStack?>) {
        val primary = lastChestClicked ?: run {
            ErrorManager.logErrorStateWithData("Failed to save chest", "Failed to save chest on Private Island", "inventory" to inventory)
            return
        }
        val secondary = doubleChestCord
        val name = "Private Island Chest $primary"
        val saneInventory = inventory.toList()
        val old = storage[name]
        val stored: SkyHanniInventoryContainer
        if (old == null) {
            stored = SkyHanniInventoryContainer(name, 9, saneInventory, "Private Island Chest", primary, secondary)
            storage[name] = stored
            return
        } else {
            stored = old
            old.items = saneInventory
        }
        currentStorage = stored
        shouldSave = true
    }

    private var lastChestClicked: LorenzVec? = null
    private var doubleChestCord: LorenzVec? = null

    private fun getNeighborBlocks(position: LorenzVec) =
        listOf(position.add(x = 1), position.add(x = -1), position.add(z = 1), position.add(z = -1)).map {
            it to it.getBlockAt()
        }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onBlockClick(event: BlockClickEvent) {
        if (event.clickType != InteractClickType.RIGHT_CLICK) return
        if (!isPrivateIslandStorageEnabled()) return
        val chest = event.blockState.block as? ChestBlock ?: return
        // Double Chest Check
        val otherChest = getNeighborBlocks(event.position).firstOrNull { it.second == chest }?.first
        if (otherChest == null) {
            lastChestClicked = event.position
            doubleChestCord = null
        } else if (otherChest.lengthSquared() > event.position.lengthSquared()) {
            lastChestClicked = event.position
            doubleChestCord = otherChest
        } else {
            lastChestClicked = otherChest
            doubleChestCord = event.position
        }
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Storage Data")
        if (storage.isEmpty()) {
            event.addIrrelevant("Empty")
        } else {
            event.addIrrelevant(storage.values.sortedBy { it.internalName }.flatMap { it.getDebug() + listOf("") })
        }
    }

    private fun isPrivateIslandStorageEnabled() = SkyHanniMod.feature.inventory.savePrivateIslandChests
}
