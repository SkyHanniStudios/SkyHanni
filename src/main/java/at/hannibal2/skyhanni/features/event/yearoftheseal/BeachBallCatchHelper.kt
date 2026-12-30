package at.hannibal2.skyhanni.features.event.yearoftheseal

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.ActionBarUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityEnterWorldEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils.toChromaColor
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.ConditionalUtils.onDisable
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.EntityUtils.wearingSkullTexture
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.findMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SkullTextureHolder
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils.ticks
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.removeIf
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumAllValues
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeWhileInclusive
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.render.LineDrawer
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawFilledBoundingBox
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.phys.AABB
import java.awt.Color

@SkyHanniModule
object BeachBallCatchHelper {

    private val config get() = SkyHanniMod.feature.event.yearOfTheSeal

    private val predictors = mutableMapOf<Int, Predictor>()

    private val NORMAL_BEACH_BALL by SkullTextureHolder.texture("NORMAL_BEACH_BALL")
//     private val GIANT_BEACH_BALL by SkullTextureHolder.texture("GIANT_BEACH_BALL")

    /**
     * REGEX-TEST: 62,085/1,710     Bounces: 8     297/297 Mana
     */
    private val bouncePattern by RepoPattern.pattern(
        "event.year-of-the-seal.beachball.actionbar.bounces",
        "Bounces: (?<count>[\\d,]+)",
    )

    /**
     * REGEX-TEST: AW MAN! You kept the Bouncy Beach Ball in the air for 0 bounces and earned 1 Fishy Treat!
     * REGEX-TEST: INSANE! You kept the Bouncy Beach Ball in the air for 187 bounces and earned 20 Fishy Treats!
     */
    private val normalResultPattern by RepoPattern.pattern(
        "event.year-of-the-seal.beach-ball-tracker.result.normal",
        ".*You kept the Bouncy Beach Ball in the air for \\d+ bounces and earned (?<treats>\\d+) Fishy Treat.*",
    )
    
    private var bounceCount = 0

    private fun check(entity: ArmorStand) {
        if (entity.wearingSkullTexture(NORMAL_BEACH_BALL)) {
            predictors.putIfAbsent(entity.id, Predictor(entity.getLorenzVec(), Variant.NORMAL))
            return
        }
//         if (entity.wearingSkullTexture(GIANT_BEACH_BALL)) {
//             predictors.putIfAbsent(entity.entityId, Predictor(entity.getLorenzVec(), Variant.GIANT))
//             println("giant detected")
//             return
//         }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onActionBarUpdate(event: ActionBarUpdateEvent) {
        if (!isEnabled()) return
        bouncePattern.findMatcher(event.actionBar.removeColor()) {
            bounceCount = group("count").formatInt()
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityEnterWorld(event: EntityEnterWorldEvent<ArmorStand>) {
        if (!isEnabled()) return
        DelayedRun.runDelayed(2.ticks) { check(event.entity) }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onTick() {
        if (!isEnabled()) return
        predictors.removeIf { [id, predict] ->
            val entity = EntityUtils.getEntityByID(id) ?: return@removeIf true
            predict.newData(entity.getLorenzVec())
            false
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        val message = event.cleanMessage
        if (normalResultPattern.matches(message)) {
            bounceCount = 0
        }
    }
    
    @HandleEvent(onlyOnSkyblock = true)
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return
        if (predictors.isEmpty()) return
        val color = config.bouncyBallLineColor.toColor()
        LineDrawer.draw3D(event, lineWidth = 4, depth = true) {
            predictors.values.forEach { predict ->
                drawPath(predict.prePath, color.darker(), bezierPoint = -1.0)
                drawPath(predict.predictedPath, color, bezierPoint = -1.0)
            }
        }
        event.renderLandingPosition()
    }

    private fun SkyHanniRenderWorldEvent.renderLandingPosition() {
        if (!config.bouncyBallLandingSpot.get()) return
        val player = WorldRenderUtils.exactLocation(MinecraftCompat.localPlayerOrThrow, partialTicks).add(y = 1)
        for ([e, predictor] in predictors.map { EntityUtils.getEntityByID(it.key) to it.value }) {
            val entity = e ?: continue
            val location = WorldRenderUtils.exactLocation(entity, partialTicks).copy(y = player.y)
            renderBlock(location, player, predictor)
            renderString(location)
        }
    }

    private fun SkyHanniRenderWorldEvent.renderString(location: LorenzVec) {
        val counter = bounceCount
        val [qualityColor, quality] = when {
            counter <= 1 -> "§c" to null // aww man
            counter <= 5 -> "§f" to "DECENT"
            counter <= 15 -> "§a" to "GOOD"
            counter <= 25 -> "§5" to "AMAZING"
            counter <= 39 -> "§6" to "IMPRESSIVE"
            else -> "§d" to "INSANE"
        }
        val qualityString = quality?.let { " §8- $qualityColor§l$it!" }.orEmpty()
        drawString(location.add(y = 0.7), "$qualityColor§l$counter$qualityString")
    }

    private fun SkyHanniRenderWorldEvent.renderBlock(location: LorenzVec, player: LorenzVec, predictor: Predictor) {
        val distance = location.distance(player)
        drawFilledBoundingBox(
            location.getAABB(predictor.variant),
            // TODO add chroma color support via config
            when {
                distance < 0.3 -> Color.GREEN
                distance < 0.9 -> Color.ORANGE
                else -> Color.RED
            }.toChromaColor(),
        )
    }

    private fun LorenzVec.getAABB(variant: Variant): AABB = when (variant) {
        Variant.NORMAL -> add(-0.3, -0.3, -0.3).boundingToOffset(0.6, 0.6, 0.6)
        Variant.GIANT -> add(-0.9, -0.9, -0.9).boundingToOffset(1.8, 1.8, 1.8)
    }

    @HandleEvent
    private fun onWorldChange() {
        predictors.clear()
        bounceCount = 0
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.bouncyBallLine.onDisable { DelayedRun.runDelayed(3.ticks) { predictors.clear() } }
    }

    private fun isEnabled() = config.bouncyBallLine.get()

    private enum class Variant {
        NORMAL,
        GIANT,
    }

    private class Predictor(start: LorenzVec, val variant: Variant) {

        private val data = mutableListOf<LorenzVec>()

        private var startIndex = 0
        private var minY = 0.0

        var predictedPath = emptyList<LorenzVec>()
            private set

        var prePath = emptyList<LorenzVec>()
            private set

        private var updated = 0

        init {
            newData(start)
        }

        fun newData(new: LorenzVec) {
            data.add(new)
            if (new.distanceToPlayer() < 2.1) {
                startIndex = data.lastIndex
                minY = new.y
            }
            // Copied, since subList returns a live view that breaks once data grows again
            prePath = data.subList(startIndex, data.lastIndex).toList()
            predictedPath = predictedPath.drop(1)
            updated++
            // Only update the path once every 4 ticks to reduce flickering of the path
            if (updated < 4) return
            predictedPath = predict()
            updated = 0
        }

        private fun predict(): List<LorenzVec> {
            val presentValues = data.lastIndex - startIndex

            val modelList = mapOf<(List<LorenzVec>) -> Model, Int>(::SmallPoly to 1, ::AveragePoly to 2, ::SpreadPoly to 1)
                .mapKeys { it.key(data) }
                .filterKeys { it.minimumToPredict <= presentValues }

            if (modelList.isEmpty()) return listOf(data.last())

            val predictions = modelList.mapKeys { it.key.predict(startIndex, data.lastIndex, minY) }.filterKeys {
                val y = it.last().y
                minY - 1 < y && y < minY + 1
            }

            if (predictions.isEmpty()) return listOf(data.last())

            val targets = predictions.mapKeys { it.key.last() }

            val xTarget = targets.mapKeys { it.key.x }.weightedAverage()
            val zTarget = targets.mapKeys { it.key.z }.weightedAverage()

            val averageTarget = LorenzVec(xTarget, 0.0, zTarget)
            val target = predictions.minBy {
                val last = it.key.last()
                last.distanceSqIgnoreY(averageTarget)
            }
            return target.key
        }
    }

    private fun <K : Number, V : Number> Map<K, V>.weightedAverage() =
        entries.sumOf { it.key.toDouble() * it.value.toDouble() } / sumAllValues()

    private abstract class PolyModel(override val given: List<LorenzVec>) : Model {
        abstract fun getT1(start: Int, current: Int, minY: Double): Int
        abstract fun getT2(start: Int, current: Int, minY: Double): Int
        abstract fun getT3(start: Int, current: Int, minY: Double): Int

        open fun yTransform(t: Int): Double = given[t].y
        open fun dX(start: Int, current: Int, minY: Double) = given[current].x - given[current - 1].x
        open fun dZ(start: Int, current: Int, minY: Double) = given[current].z - given[current - 1].z

        // t must stay inside start + 1..current - 1, otherwise this reads before the last bounce or past the last data point
        protected fun smoothedY(t: Int): Double = listOf(t - 1, t, t + 1).map { given[it].y }.average()

        override fun predict(start: Int, current: Int, minY: Double): List<LorenzVec> {
            val t1 = getT1(start, current, minY)
            val t2 = getT2(start, current, minY)
            val t3 = getT3(start, current, minY)
            val y1 = yTransform(t1)
            val y2 = yTransform(t2)
            val y3 = yTransform(t3)

            val a = ((y3 - y1) * (t2 - t1) + (y2 - y1) * (t1 - t3)) /
                ((t3 * t3 - t1 * t1) * (t2 - t1) + (t2 * t2 - t1 * t1) * (t1 - t3))
            val b = ((y2 - y1) - a * (t2 * t2 - t1 * t1)) / (t2 - t1)
            val c = y1 - b * t1 - a * t1 * t1

            fun poly(t: Int) = a * t * t + b * t + c

            val dx = dX(start, current, minY)
            val dz = dZ(start, current, minY)

            return (current + 1..current + 300).asSequence()
                .map { it to poly(it) }
                .takeWhileInclusive { it.second > minY }
                .runningFold(given[t1]) { prev, [_, y] -> LorenzVec(prev.x + dx, y, prev.z + dz) }
                .toList()
        }
    }

    private class SmallPoly(given: List<LorenzVec>) : PolyModel(given) {
        override val minimumToPredict = 3
        override fun getT1(start: Int, current: Int, minY: Double): Int = current
        override fun getT2(start: Int, current: Int, minY: Double): Int = current - 1
        override fun getT3(start: Int, current: Int, minY: Double): Int = current - 2
    }

    private class AveragePoly(given: List<LorenzVec>) : PolyModel(given) {
        override val minimumToPredict = 7
        override fun getT1(start: Int, current: Int, minY: Double): Int = current - 1
        override fun getT2(start: Int, current: Int, minY: Double): Int = current - 3
        override fun getT3(start: Int, current: Int, minY: Double): Int = current - 5
        override fun yTransform(t: Int): Double = smoothedY(t)
        override fun dX(start: Int, current: Int, minY: Double): Double = listOf(
            given[current].x - given[current - 1].x,
            given[current - 1].x - given[current - 2].x,
            given[current - 2].x - given[current - 3].x,
        ).average()

        override fun dZ(start: Int, current: Int, minY: Double): Double = listOf(
            given[current].z - given[current - 1].z,
            given[current - 1].z - given[current - 2].z,
            given[current - 2].z - given[current - 3].z,
        ).average()
    }

    private class SpreadPoly(given: List<LorenzVec>) : PolyModel(given) {
        override val minimumToPredict = 5
        override fun getT1(start: Int, current: Int, minY: Double): Int = current - 1
        override fun getT2(start: Int, current: Int, minY: Double): Int = (current - start) / 2 + start
        override fun getT3(start: Int, current: Int, minY: Double): Int = start + 1
        override fun yTransform(t: Int): Double = smoothedY(t)
    }

    // TODO find correct d and g values
    /*     private class ProjectileModel(override val given: List<LorenzVec>) : Model {

            override val minimumToPredict = 2

            private val d = 0.031
            private val g = 8.0

            override fun predict(start: Int, current: Int, minY: Double): List<LorenzVec> {
                val r0 = given[start]
                val v0 = given[start + 1] - given[start]

                fun getVec(t: Int): LorenzVec {
                    val dt = t - start
                    val drag = 1 / d * (1 - exp(-d * dt))
                    return LorenzVec(
                        r0.x + v0.x * drag,
                        r0.y + (v0.y + g / d) * drag - g / d * dt,
                        r0.z + v0.z * drag,
                    )
                }

                val r = (current + 1..current + 300).asSequence().map(::getVec).takeWhileInclusive { it.y > minY }.toList()
                return r
            }

        } */

    private interface Model {
        fun predict(start: Int, current: Int, minY: Double): List<LorenzVec>
        val given: List<LorenzVec>
        val minimumToPredict: Int
    }
}
