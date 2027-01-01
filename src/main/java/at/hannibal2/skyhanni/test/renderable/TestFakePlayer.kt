package at.hannibal2.skyhanni.test.renderable

import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.FakePlayer
import at.hannibal2.skyhanni.utils.ItemUtils.addEnchantGlint
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.fakePlayer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.Item
import net.minecraft.world.item.Items
import kotlin.random.Random

@SkyHanniModule(devOnly = true)
object TestFakePlayer : RenderableTestSuite.TestRenderable("fakeplayer") {

    private fun lazyFakePlayer() = lazy {
        Renderable.fakePlayer(createFakePlayer()) { followMouse = true }
    }

    private val fakePlayer1 by lazyFakePlayer()
    private val fakePlayer2 by lazyFakePlayer()
    private val fakePlayer3 by lazyFakePlayer()

    private val helmetList = setOf(
        Items.IRON_HELMET,
        Items.GOLDEN_HELMET,
        Items.DIAMOND_HELMET,
        Items.LEATHER_HELMET,
        Items.CHAINMAIL_HELMET,
    )

    private val chestplateList = setOf(
        Items.IRON_CHESTPLATE,
        Items.GOLDEN_CHESTPLATE,
        Items.DIAMOND_CHESTPLATE,
        Items.LEATHER_CHESTPLATE,
        Items.CHAINMAIL_CHESTPLATE,
    )

    private val leggingsList = setOf(
        Items.IRON_LEGGINGS,
        Items.GOLDEN_LEGGINGS,
        Items.DIAMOND_LEGGINGS,
        Items.LEATHER_LEGGINGS,
        Items.CHAINMAIL_LEGGINGS,
    )

    private val bootsList = setOf(
        Items.IRON_BOOTS,
        Items.GOLDEN_BOOTS,
        Items.DIAMOND_BOOTS,
        Items.LEATHER_BOOTS,
        Items.CHAINMAIL_BOOTS,
    )

    private fun createRandomArmorPiece(armorPieces: Collection<Item>): SafeItemStack =
        SafeItemStack(armorPieces.random()).also {
            if (Random.nextBoolean()) it.addEnchantGlint()
        }

    private fun createFakePlayer(): FakePlayer {
        val fakePlayer = FakePlayer.fromLocalPlayerOrThrow()

        val helmet = createRandomArmorPiece(helmetList)
        val chestplate = createRandomArmorPiece(chestplateList)
        val leggings = createRandomArmorPiece(leggingsList)
        val boots = createRandomArmorPiece(bootsList)

        val armor = listOf(helmet, chestplate, leggings, boots)
        for (equipment in Inventory.EQUIPMENT_SLOT_MAPPING.values) {
            val armorOrdinal = equipment.ordinal - 2
            if (armorOrdinal !in 0..3) continue
            fakePlayer.equipment.set(equipment, armor.reversed()[armorOrdinal])
        }

        return fakePlayer
    }

    override fun renderable() = Renderable.horizontal(
        fakePlayer1,
        fakePlayer2,
        fakePlayer3,
    )
}
