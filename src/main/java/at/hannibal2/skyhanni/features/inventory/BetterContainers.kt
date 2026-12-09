package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.CTMUtils
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.compat.ColoredBlockCompat
import at.hannibal2.skyhanni.utils.compat.ColoredBlockCompat.Companion.isStainedGlassPane
import at.hannibal2.skyhanni.utils.compat.DyeCompat.Companion.isDye
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.isNotEmpty
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.container
import at.hannibal2.skyhanni.utils.compat.getTooltip
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
//? if >= 26.4
import at.hannibal2.skyhanni.utils.system.LazyVar
import com.google.gson.JsonObject
import com.mojang.blaze3d.platform.NativeImage
//? if >= 26.4 {
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
//? }
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.ContainerScreen
//?if < 26.4 {
//import net.minecraft.client.renderer.texture.DynamicTexture
//? else {
import net.minecraft.client.renderer.texture.TextureContents
import net.minecraft.client.renderer.texture.TextureProvider
import net.minecraft.client.renderer.texture.TextureResources
//? }
import net.minecraft.resources.Identifier
//? if >= 26.4
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.world.Container
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.Slot
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
//? if >=26.4
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.time.Duration.Companion.milliseconds

/**
 * Taken with love (and permission), and adapted from, the NEU source code.
 * https://github.com/NotEnoughUpdates/NotEnoughUpdates/blob/master/src/main/java/io/github/moulberry/notenoughupdates/miscfeatures/BetterContainers.java
 */
@SkyHanniModule
object BetterContainers {

    //? if >= 26.4 {
    private class BetterContainersTextureProvider(
        @Volatile private var image: BufferedImage? = null,
    ) : TextureProvider<TextureContents, TextureResources> {

        val hasImage: Boolean get() = image != null

        override fun prepareState(
            resourceManager: ResourceManager,
            identifier: Identifier,
        ): TextureContents {
            val selfImage = image ?: throw IllegalStateException("selfImage is null")
            val destination = NativeImage(selfImage.width, selfImage.height, true)
            (0..selfImage.width).forEach { wi ->
                (0..selfImage.height).forEach { hi ->
                    destination.setPixel(wi, hi, selfImage.getRGB(wi, hi))
                }
            }
            return TextureContents(destination, null)
        }

        override fun missingState(): TextureContents = TextureContents.createMissing()

        override fun createTexture(
            state: TextureContents,
            identifier: Identifier,
        ): TextureResources = TextureResources.from2dImage(
            identifier::toString,
            state.image,
            RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)
        )

        override fun dumpContents(
            identifier: Identifier,
            outputDirectory: Path,
            texture: TextureResources,
        ) = texture.dumpContents(identifier, outputDirectory)

        override fun releaseTexture(texture: TextureResources) = texture.close()
    }

    private var betterContainersProvider by LazyVar { BetterContainersTextureProvider() }
    //? }

    private val patternGroup = RepoPattern.group("inventory.bettercontainers")

    private val config get() = SkyHanniMod.feature.inventory.improvedSBMenus

    private val toggleOff = Identifier.fromNamespaceAndPath("skyhanni", "dynamic_54/toggle_off.png")
    private val toggleOn = Identifier.fromNamespaceAndPath("skyhanni", "dynamic_54/toggle_on.png")
    private val dynamic54Base = Identifier.fromNamespaceAndPath("skyhanni", "dynamic_54/style1/dynamic_54.png")
    private val dynamic54Slot = Identifier.fromNamespaceAndPath("skyhanni", "dynamic_54/style1/dynamic_54_slot_ctm.png")
    private val dynamic54Button = Identifier.fromNamespaceAndPath("skyhanni", "dynamic_54/style1/dynamic_54_button_ctm.png")
    private val customDynamicChest = Identifier.fromNamespaceAndPath("skyhanni", "dynamic_chest_inventory.png")

    /**
     * REGEX-TEST: navigate the maze
     */
    private val disallowedInventoryPattern by patternGroup.pattern(
        "disallowed",
        "(?i)navigate the maze.*",
    )
    val disallowedInventory = InventoryDetector { disallowedInventoryPattern }

    //~ if < 26.4 '= loaded' -> '= loaded && gpuTex != null'
    val isRendering: Boolean get() = loaded
    val isOverriding: Boolean get() = chestOpen && isRendering && !disallowedInventory.isInside()

    private var bufferedImageOn: BufferedImage? = null
    private var bufferedImageOff: BufferedImage? = null
    private var bufferedImageBase: BufferedImage? = null
    private var bufferedImageSlot: BufferedImage? = null
    private var bufferedImageButton: BufferedImage? = null
    private var lastSlots: List<Slot?>? = null

    private var loaded = false
    private var gpuNative: NativeImage? = null
    //? if < 26.4
    //private var gpuTex: DynamicTexture? = null
    private var lastClickedSlot = 0
    private var clickedSlot = 0
    private var clickedSlotAt: SimpleTimeMark = SimpleTimeMark.farPast()
    private var lastInvHashcode = 0
    private var chestOpen: Boolean = false
    private var hasItem: Boolean = false
    private var hasNullPane: Boolean = false
    private var textColor: Int = 4210752

    @JvmStatic
    fun getTextColor(original: Int): Int {
        return if (!isOverriding) original
        else textColor or 0xFF000000.toInt()
    }

    @JvmStatic
    fun slotCanBeHighlighted(slot: Slot, original: Boolean): Boolean {
        return if (!isOverriding) original
        else !isBlankStack(slot.item)
    }

    fun reset() {
        loaded = false
        clickedSlot = -1
        clickedSlotAt = SimpleTimeMark.farPast()
        chestOpen = false
        //? if < 26.4
        //gpuTex = null
        gpuNative = null
    }

    @HandleEvent
    fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!isOverriding) return
        val slot = event.slot ?: return
        val isBlankStack = isBlankStack(slot.item)
        val isButtonStack = isButtonStack(slot.item)
        if (!(isBlankStack || isButtonStack)) return
        clickSlot(event.slotId)
        if (isBlankStack) event.makePickblock()
    }

    @HandleEvent
    fun onSlotPre(event: GuiContainerEvent.DrawSlotEvent.GuiContainerDrawSlotPre) {
        if (!isOverriding) return
        val slot = event.slot
        val shouldRender = shouldRenderStack(slot.item)
        if (!shouldRender) event.cancel()
    }

    @HandleEvent
    fun onGuiContainerPreDraw(event: GuiContainerEvent.PreDraw) {
        if (event.gui !is ContainerScreen) return reset()
        chestOpen = SkyBlockUtils.inSkyBlock && config.enabled
        if (!chestOpen) return

        val inventory = (event.container as ChestMenu).container
        lastInvHashcode = inventory.hashCode()
        hasItem = (0 until inventory.containerSize).any { slotIndex ->
            val stack = inventory.getItem(slotIndex)
            stack.isNotEmpty()
        }
        hasNullPane = (0 until inventory.containerSize).any { slotIndex ->
            val stack = inventory.getItem(slotIndex)
            isBlankStack(stack)
        }
    }

    // <editor-fold desc="Resource Reading">
    private fun readImageResources(id: Identifier, altId: Identifier): BufferedImage? =
        readImageResource(id) ?: readImageResource(altId)

    private fun readImageResource(id: Identifier): BufferedImage? = runCatching {
        val mcResource = Minecraft.getInstance().resourceManager.getResource(id).get()
        ImageIO.read(mcResource.open())
    }.onFailure {
        ErrorManager.logErrorWithData(it, "Could not read image resource: ${id.path}")
    }.getOrNull()

    private fun readJsonResource(id: Identifier): BufferedReader? = runCatching {
        val mcResource = Minecraft.getInstance().resourceManager.getResource(id).get()
        val streamReader = InputStreamReader(mcResource.open(), StandardCharsets.UTF_8)
        BufferedReader(streamReader)
    }.getOrNull()
    // </editor-fold>

    private fun getBaseTextColor(
        backgroundStyle: LegacyBetterContainers.BackgroundStyle,
    ) = readJsonResource(backgroundStyle.configId)?.use { reader ->
        val newJson = ConfigManager.gson.fromJson(reader, JsonObject::class.java)
        @Suppress("AvoidBritishSpelling")
        val textColourS = newJson.get("text-colour").asString
        textColourS.toLong(16).toInt()
    } ?: 4210752

    private fun generateBufferedImages() {
        val backgroundStyle = config.menuBackgroundStyle
        val buttonStyle = config.buttonBackgroundStyle

        textColor = getBaseTextColor(backgroundStyle) or 0xFF000000.toInt()

        bufferedImageOn = readImageResource(toggleOn)
        bufferedImageOff = readImageResource(toggleOff)

        bufferedImageBase = readImageResources(backgroundStyle.baseId, dynamic54Base)
        bufferedImageSlot = readImageResources(buttonStyle.slotId, dynamic54Slot)
        bufferedImageButton = readImageResources(buttonStyle.buttonId, dynamic54Button)
    }

    private fun shouldRenderStack(stack: SafeItemStack): Boolean {
        return !isBlankStack(stack) && !isToggleOff(stack) && !isToggleOn(stack)
    }

    fun clickSlot(slot: Int) {
        clickedSlotAt = SimpleTimeMark.now()
        clickedSlot = slot
    }

    private fun getClickedSlot(): Int = if (clickedSlotAt.passedSince() <= 500.milliseconds) clickedSlot else -1

    private fun isBlankStack(stack: SafeItemStack): Boolean = stack.isStainedGlassPane(ColoredBlockCompat.BLACK) &&
        stack.count == 1 &&
        stack.getTooltip().isEmpty()

    private fun isButtonStack(
        stack: SafeItemStack?,
    ): Boolean {
        val realStack = stack ?: return false
        val isGlassPane = realStack.isStainedGlassPane()
        val isUnknownInternalName = realStack.getInternalNameOrNull() == null
        val isToggle = isToggleOn(realStack) || isToggleOff(realStack)
        return !isGlassPane && !isUnknownInternalName && !isToggle
    }

    private fun isToggleOn(stack: SafeItemStack): Boolean = isToggleCommon(stack, "disable")
    private fun isToggleOff(stack: SafeItemStack): Boolean = isToggleCommon(stack, "enable")
    private fun isToggleCommon(stack: SafeItemStack, verb: String): Boolean {
        val hasText = stack.getLore().takeIfNotEmpty()?.last()?.endsWith("Click to $verb!") ?: false
        return hasText && stack.isDye()
    }

    fun getTextureIdentifier(original: Identifier): Identifier {
        if (!chestOpen) return original
        val inv = (MinecraftCompat.screen as? ContainerScreen)?.container
            ?: return original
        if (inv !is ChestMenu) return original
        val invHash = inv.hashCode()
        //~ if < 26.4 'if (lastClickedSlot !=' -> 'if (gpuTex == null || lastClickedSlot !='
        if (lastClickedSlot != getClickedSlot() || lastInvHashcode != invHash) {
            lastInvHashcode = invHash
            lastClickedSlot = getClickedSlot()
            generateModernTex(inv)
        }

        //~ if < 26.4 'if (loaded)' -> 'if (gpuTex != null && loaded)'
        return if (loaded) customDynamicChest
        else original
    }

    private fun uploadDynamicTexture(bImg: BufferedImage) {
        //? if < 26.4 {
        /*val native = NativeImage(NativeImage.Format.RGBA, bImg.width, bImg.height, false)
        for (y in 0 until bImg.height) {
            for (x in 0 until bImg.width) {
                native.setPixel(x, y, bImg.getRGB(x, y))
            }
        }
        val backed = DynamicTexture(::toString, native)
        Minecraft.getInstance().textureManager.register(customDynamicChest, backed)
        gpuNative = native
        gpuTex = backed*/
        //? } else {
        betterContainersProvider = BetterContainersTextureProvider(bImg)
        Minecraft.getInstance().textureManager.registerProvider(customDynamicChest, betterContainersProvider)
        //? }
    }

    private fun updateDynamicTexture(bImg: BufferedImage) {
        //? if < 26.3 {
        /*val native = gpuNative ?: return uploadDynamicTexture(bImg)
        val backed = gpuTex ?: return uploadDynamicTexture(bImg)
        for (y in 0 until bImg.height) {
            for (x in 0 until bImg.width) {
                native.setPixel(x, y, bImg.getRGB(x, y))
            }
        }
        backed.upload()*/
        //? } else {
        betterContainersProvider = BetterContainersTextureProvider(bImg)
        Minecraft.getInstance().textureManager.registerProvider(customDynamicChest, betterContainersProvider)
        //? }
    }

    private fun processChestIndices(
        handlerInventory: Container,
        horizontalTexMult: Int,
        verticalTexMult: Int,
        bufferedImageNew: BufferedImage,
    ) {
        val size = handlerInventory.containerSize
        val isSlot = Array(9) { BooleanArray(size / 9) }
        val isButton = Array(9) { BooleanArray(size / 9) }

        val unformattedLower = InventoryUtils.openInventoryName()
        val containsStakes = unformattedLower.contains("Stakes")
        val isUltraSequencer = unformattedLower.startsWith("Ultrasequencer") && !containsStakes
        val isSuperpairs = unformattedLower.startsWith("Superpairs") && !containsStakes

        for (index in 0..<size) {
            // Intentionally counts empty slots as well, since we want to render them as well
            val stack: SafeItemStack = handlerInventory.getItem(index)
            // Column and row index
            val cI = index % 9
            val rI = index / 9

            val ultraSequencerOverride = isUltraSequencer && stack.isDye()
            val superpairsOverride = isSuperpairs && index > 9 && index < size - 9
            isButton[cI][rI] = when {
                ultraSequencerOverride || superpairsOverride -> false
                else -> isButtonStack(stack)
            }

            // This is weird, but it was a logical flip of a no-op from NEU's code :shrug:
            if (!isButton[cI][rI] || lastClickedSlot != index) {
                isSlot[cI][rI] = !isBlankStack(stack) && !isButton[cI][rI]
            }
        }

        for (index in 0..<size) {
            // Intentionally counts empty slots as well, since we want to render them as well
            val stack: SafeItemStack = handlerInventory.getItem(index)
            val xi = index % 9
            val yi = index / 9

            val isThisButton = isButton[xi][yi]
            val isThisSlot = isSlot[xi][yi]
            if (!isThisButton && !isThisSlot) continue

            val x = 7 * horizontalTexMult + xi * 18 * horizontalTexMult
            val y = 17 * verticalTexMult + yi * 18 * verticalTexMult

            val on: Boolean = isToggleOn(stack)
            val off: Boolean = isToggleOff(stack)

            if (on || off) {
                for (x2 in 0..17) {
                    for (y2 in 0..17) {
                        val toggle: BufferedImage = (if (on) bufferedImageOn else bufferedImageOff) ?: continue
                        val c = Color(toggle.getRGB(x2, y2), true)
                        if (c.alpha < 10) continue
                        bufferedImageNew.setRGB(x + x2, y + y2, c.rgb)
                    }
                }
                continue
            }

            val targetArr = if (isThisButton) isButton else isSlot
            val targetBuffer = (if (isThisButton) bufferedImageButton else bufferedImageSlot) ?: continue

            val up = yi > 0 && targetArr[xi][yi - 1]
            val right = xi < targetArr.size - 1 && targetArr[xi + 1][yi]
            val down = yi < targetArr[xi].size - 1 && targetArr[xi][yi + 1]
            val left = xi > 0 && targetArr[xi - 1][yi]

            val upLeft = yi > 0 && xi > 0 && targetArr[xi - 1][yi - 1]
            val upRight = yi > 0 && xi < targetArr.size - 1 && targetArr[xi + 1][yi - 1]
            val downRight = xi < targetArr.size - 1 && yi < targetArr[xi + 1].size - 1 && targetArr[xi + 1][yi + 1]
            val downLeft = xi > 0 && yi < targetArr[xi - 1].size - 1 && targetArr[xi - 1][yi + 1]

            val ctmData = CTMUtils.CTMData(
                up, right, down, left,
                upLeft, upRight, downRight, downLeft,
            )
            val ctmIndex: Int = CTMUtils.getCTMIndex(ctmData)

            val rgbArray = targetBuffer.getRGB(
                (ctmIndex % 12) * 19 * horizontalTexMult,
                (ctmIndex / 12) * 19 * verticalTexMult,
                18 * horizontalTexMult,
                18 * verticalTexMult,
                null,
                0,
                18 * verticalTexMult,
            )
            bufferedImageNew.setRGB(
                x,
                y,
                18 * horizontalTexMult,
                18 * verticalTexMult,
                rgbArray,
                0,
                18 * verticalTexMult,
            )
        }
    }

    private fun generateModernTex(handler: ChestMenu) {
        if (!hasItem || !hasNullPane) {
            //? if < 26.4
            //gpuTex = null
            return
        }

        loaded = true
        val inventorySlots = handler.slots
        if (lastSlots !== inventorySlots) {
            generateBufferedImages()
            lastSlots = inventorySlots
        }

        val handlerInventory = handler.container
        val bufferedImageBase = bufferedImageBase ?: return
        val horizontalTexMult = bufferedImageBase.width / 256
        val verticalTexMult = bufferedImageBase.height / 256

        val bufferedImageNew = BufferedImage(
            bufferedImageBase.width,
            bufferedImageBase.height,
            BufferedImage.TYPE_INT_ARGB,
        )
        val g = bufferedImageNew.createGraphics()
        g.drawImage(bufferedImageBase, 0, 0, null)
        g.dispose()

        try {
            processChestIndices(handlerInventory, horizontalTexMult, verticalTexMult, bufferedImageNew)
            //? if < 26.4 {
            /*when (gpuTex) {
                null -> uploadDynamicTexture(bufferedImageNew)
                else -> updateDynamicTexture(bufferedImageNew)
            }*/
            //? } else {
            if (betterContainersProvider.hasImage) updateDynamicTexture(bufferedImageNew)
            else uploadDynamicTexture(bufferedImageNew)
            //? }
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e,
                "Failed to generate dynamic texture for inventory",
                "lastClickedSlot" to lastClickedSlot,
                "clickedSlot" to clickedSlot,
                "lastInvHashcode" to lastInvHashcode,
                "chestOpen" to chestOpen,
                "hasItem" to hasItem,
                "hasNullPane" to hasNullPane,
                "openInventoryName" to InventoryUtils.openInventoryName(),
            )
        }
    }
}
