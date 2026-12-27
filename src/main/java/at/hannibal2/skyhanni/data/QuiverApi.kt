package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.data.achievements.Achievement
import at.hannibal2.skyhanni.data.jsonobjects.repo.ArrowTypeJson
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.OwnInventoryMenuUpdateEvent
import at.hannibal2.skyhanni.events.QuiverUpdateEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.events.achievements.AchievementRegistrationEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.features.achievements.AchievementManager
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemCategory
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getExtraAttributes
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeResets
import at.hannibal2.skyhanni.utils.StringUtils.trimWhiteSpace
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.item.BowItem
import java.util.regex.Matcher

@SkyHanniModule
object QuiverApi {
    private val storage get() = ProfileStorageData.profileSpecific
    var currentArrow: ArrowType?
        get() = storage?.arrows?.currentArrow?.toInternalName()?.let { getArrowByNameOrNull(it) } ?: noneArrowType
        set(value) {
            storage?.arrows?.currentArrow = value?.toString() ?: return
        }
    private val arrowAmount: MutableMap<NeuInternalName, Int>
        get() = storage?.arrows?.arrowAmount ?: mutableMapOf()
    var currentAmount: Int
        get() = currentArrow?.amount ?: 0
        set(value) {
            currentArrow?.amount = value
        }
    var ArrowType.amount: Int
        get() = arrowAmount[this.internalName] ?: 0
        set(value) {
            arrowAmount[this.internalName] = value
        }

    private var arrows: List<ArrowType> = emptyList()

    var wearingSkeletonMasterChestplate = false
        private set
    private var hasBow = false

    const val MAX_ARROW_AMOUNT = 2880
    private val SKELETON_MASTER_CHESTPLATE = "SKELETON_MASTER_CHESTPLATE".toInternalName()

    var noneArrowType: ArrowType? = null
        private set
    private var flintArrowType: ArrowType? = null

    private val patternGroup = RepoPattern.group("data.quiver")
    private val chatGroup = patternGroup.group("chat")

    /**
     * REGEX-TEST: §aYou set your selected arrow type to §r§fFlint Arrow§r§a!
     */
    private val selectPattern by chatGroup.pattern(
        "select",
        "§aYou set your selected arrow type to §.(?<arrow>.*)§a!",
    )

    /**
     * REGEX-TEST: §aJax forged §r§fFlint Arrow§r§8 x386 §r§afor §r§61,930 Coins§r§a!
     */
    private val fillUpJaxPattern by chatGroup.pattern(
        "fillupjax",
        "(?:§.)*Jax forged (?:§.)*(?<type>.*?)(?:§.)* x(?<amount>[\\d,]+)(?: (?:§.)*for (?:§.)*(?<coins>[\\d,]+) Coins)?(?:§.)*!",
    )

    /**
     * REGEX-TEST: §aYou filled your quiver with §f1,253 §aextra arrows!
     */
    private val fillUpPattern by chatGroup.pattern(
        "fillup",
        "§aYou filled your quiver with §f(?<flintAmount>.*) §aextra arrows!",
    )
    private val clearedPattern by chatGroup.pattern(
        "cleared",
        "§aCleared your quiver!|§c§lYour quiver is now completely empty!",
    )

    /**
     * REGEX-TEST: §c§lQUIVER! §cYou have run out of §fFlint Arrows§c!
     */
    private val arrowRanOutPattern by chatGroup.pattern(
        "ranout",
        "§c§lQUIVER! §cYou have run out of §f(?<type>.*)s§c!",
    )
    private val arrowResetPattern by chatGroup.pattern(
        "arrowreset",
        "§cYour favorite arrow has been reset!",
    )
    private val addedToQuiverPattern by chatGroup.pattern(
        "addedtoquiver",
        "(?:§.)*You've added (?:§.)*(?<type>.*) x(?<amount>.*) (?:§.)*to your quiver!",
    )

    // Bows that don't use the players arrows, checked using the SkyBlock ID
    /**
     * REGEX-TEST: BOSS_SPIRIT_BOW
     * REGEX-TEST: CRYPT_BOW
     */
    private val fakeBowsPattern by patternGroup.pattern("fakebows", "BOSS_SPIRIT_BOW|CRYPT_BOW")
    private val quiverInventoryNamePattern by patternGroup.pattern("quivername", "Quiver")

    /**
     * REGEX-TEST: Active Arrow: Flint Arrow (2880)
     */
    private val quiverInventoryPattern by patternGroup.pattern(
        "quiver.inventory",
        "Active Arrow: (?<type>.*) \\((?<amount>[\\d,]+)\\)",
    )

    /**
     * REGEX-TEST: Arrows Remaining: 1,327
     */
    private val quiverPreviewAmountPattern by patternGroup.pattern(
        "quiver.preview.amount",
        "Arrows Remaining: (?<amount>[\\d,]+)",
    )

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        val message = event.message.trimWhiteSpace().removeResets()

        selectPattern.matchMatcher(message) {
            val type = group("arrow")
            currentArrow = getArrowByNameOrNull(type) ?: run {
                ErrorManager.logErrorWithData(
                    UnknownArrowType("Unknown arrow type: $type"),
                    "Unknown arrow type: $type",
                    "message" to message,
                )
                return
            }
            postUpdateEvent()
            return
        }

        arrowRanOutPattern.matchMatcher(message) {
            val type = group("type")
            val ranOutType = getArrowByNameOrNull(type) ?: run {
                ErrorManager.logErrorWithData(
                    UnknownArrowType("Unknown arrow type: $type"),
                    "Unknown arrow type: $type",
                    "message" to message,
                )
                return
            }
            ranOutType.amount = 0
            postUpdateEvent(ranOutType)
        }

        fillUpJaxPattern.matchMatcher(message) {
            this.handleQuiverAddedMatch(message)
        }

        fillUpPattern.matchMatcher(message) {
            val flintAmount = group("flintAmount").formatInt()

            flintArrowType?.let { it.amount += flintAmount }
            if (currentArrow == flintArrowType) {
                postUpdateEvent()
            }
            return
        }

        addedToQuiverPattern.matchMatcher(message) {
            this.handleQuiverAddedMatch(message)
        }

        clearedPattern.matchMatcher(message) {
            currentAmount = 0
            arrowAmount.clear()

            postUpdateEvent()
            return
        }

        arrowResetPattern.matchMatcher(message) {
            currentArrow = noneArrowType
            currentAmount = 0

            postUpdateEvent()
            return
        }
    }

    private fun Matcher.handleQuiverAddedMatch(message: String) {
        val type = group("type")
        val amount = group("amount").formatInt()
        val filledUpType = getArrowByNameOrNull(type) ?: run {
            ErrorManager.logErrorWithData(
                UnknownArrowType("Unknown arrow type: $type"),
                "Unknown arrow type: $type",
                "message" to message,
            )
            return
        }
        filledUpType.amount += amount
        if (filledUpType == currentArrow) {
            postUpdateEvent()
        }
        return
    }

    @HandleEvent
    fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!isEnabled()) return
        if (!quiverInventoryNamePattern.matches(event.inventoryName)) return

        // clear to prevent duplicates
        currentAmount = 0
        arrowAmount.clear()

        val stacks = event.inventoryItems
        for (stack in stacks.values) {
            if (stack.getItemCategoryOrNull() != ItemCategory.ARROW) continue
            val arrow = stack.getInternalNameOrNull() ?: continue
            val arrowType = getArrowByNameOrNull(arrow) ?: continue
            arrowType.amount += stack.count
        }
    }

    private const val ARROW_ACHIEVEMENT = "100 grand arrows"

    @HandleEvent
    fun onAchievementRegistration(event: AchievementRegistrationEvent) {
        val achievement = Achievement(
            "Arrowslinger".asComponent(),
            "Shoot 100,000 Arrows".asComponent(),
            userLuckAmount = 50f,
            tiers = listOf(100_000),
        )
        event.register(achievement, ARROW_ACHIEVEMENT)
    }

    @HandleEvent
    fun onOwnInventoryMenuUpdate(event: OwnInventoryMenuUpdateEvent) {
        if (!isEnabled()) return
        val stack = event.itemStack
        val lore = stack.getLoreComponent().map { it.string }

        for (line in lore) {
            quiverInventoryPattern.matchMatcher(line) {
                val type = group("type")
                val amount = group("amount").formatInt()
                val currentArrowType = getArrowByNameOrNull(type) ?: run {
                    logUnknownArrowType(type, "line" to line)
                    return
                }
                updateCurrentArrow(currentArrowType, amount)
                return
            }
        }

        val amount = getQuiverPreviewAmount(lore) ?: return
        val isQuiverPreview = stack.getExtraAttributes()?.contains("quiver_arrow") == true
        if (!isQuiverPreview) return

        val currentArrowType = stack.getQuiverPreviewArrowTypeOrNull() ?: run {
            val type = stack.cleanName
            logUnknownArrowType(type, "item name" to type, "lore" to lore)
            return
        }
        updateCurrentArrow(currentArrowType, amount)
    }

    private fun getQuiverPreviewAmount(lore: List<String>): Int? {
        for (line in lore) {
            quiverPreviewAmountPattern.matchMatcher(line) {
                return group("amount").formatInt()
            }
        }
        return null
    }

    private fun SafeItemStack.getQuiverPreviewArrowTypeOrNull(): ArrowType? {
        getArrowByNameOrNull(cleanName.trimWhiteSpace())?.let { return it }
        return getLoreComponent().firstNotNullOfOrNull { line ->
            getArrowByNameOrNull(line.string.trimWhiteSpace())
        }
    }

    private fun logUnknownArrowType(type: String, vararg extraData: Pair<String, Any?>) {
        if (arrows.isEmpty()) {
            ErrorManager.skyHanniError("Quiver arrows list is empty! Type /shupdaterepo to try to fix it.")
        }
        ErrorManager.logErrorWithData(
            UnknownArrowType("Unknown arrow type: $type"),
            "Unknown arrow type: $type",
            "arrows" to arrows,
            *extraData,
        )
    }

    private fun updateCurrentArrow(currentArrowType: ArrowType, amount: Int) {
        val previousArrow = currentArrow
        val previousAmount = currentAmount
        if (previousArrow == currentArrowType && amount != previousAmount) {
            val diff = previousAmount - amount
            if (diff > 0) {
                val achievement = AchievementManager.getAchievement(ARROW_ACHIEVEMENT)
                AchievementManager.updateTieredAchievement(ARROW_ACHIEVEMENT, achievement.data.progress + diff)
            }
        }
        if (currentArrowType != previousArrow || amount != previousAmount) {
            currentArrow = currentArrowType
            currentAmount = amount
            postUpdateEvent()
        }
    }

    fun Int.asArrowPercentage() = ((this.toFloat() / MAX_ARROW_AMOUNT) * 100).roundTo(1)

    fun hasBowInInventory() = hasBow

    fun isHoldingBow(): Boolean {
        InventoryUtils.getItemInHand()?.let {
            return it.getItem() is BowItem && !fakeBowsPattern.matches(it.getInternalName().asString())
        } ?: return false
    }

    fun getArrowByNameOrNull(name: String): ArrowType? {
        return arrows.firstOrNull { it.arrow == name }
    }

    fun getArrowByNameOrNull(internalName: NeuInternalName): ArrowType? {
        return arrows.firstOrNull { it.internalName == internalName }
    }

    private fun NeuInternalName.asArrowTypeOrNull() = getArrowByNameOrNull(this)

    fun isEnabled() = SkyBlockUtils.inSkyBlock && storage != null

    private fun checkBowInventory() {
        hasBow = InventoryUtils.getItemsInOwnInventory().any {
            it.getItem() is BowItem && !fakeBowsPattern.matches(it.getInternalName().asString())
        }
    }

    private fun checkChestplate() {
        val wasWearing = wearingSkeletonMasterChestplate
        wearingSkeletonMasterChestplate =
            InventoryUtils.getChestplate()?.getInternalName() == SKELETON_MASTER_CHESTPLATE
        if (wasWearing != wearingSkeletonMasterChestplate) {
            postUpdateEvent()
        }
    }

    private fun postUpdateEvent(arrowType: ArrowType? = currentArrow) {
        QuiverUpdateEvent(arrowType, currentAmount).post()
    }

    @OptIn(PollingHandler::class)
    @HandleEvent
    private fun onSecondPassed(event: SecondPassedEvent) {
        if (!isEnabled()) return
        if (event.repeatSeconds(2)) {
            checkChestplate()
            checkBowInventory()
        }
    }

    // Load arrows from repo
    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) {
        val arrowData = event.getConstant<ArrowTypeJson>("ArrowTypes")
        arrows = arrowData.arrows.map { ArrowType(it.value.arrow, it.key.toInternalName()) }

        noneArrowType = getArrowByNameOrNull("NONE".toInternalName())
        flintArrowType = getArrowByNameOrNull("ARROW".toInternalName())
    }

    class UnknownArrowType(message: String) : Exception(message)
}
