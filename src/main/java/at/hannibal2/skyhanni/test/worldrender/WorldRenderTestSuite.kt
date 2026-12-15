package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.compat.position
import at.hannibal2.skyhanni.utils.compat.rotation
import at.hannibal2.skyhanni.utils.toLorenzVec
import org.joml.Vector3f
import kotlin.math.floor

@SkyHanniModule(devOnly = true)
object WorldRenderTestSuite {

    private val registered = linkedMapOf<String, WorldRenderTest>()
    private val active = mutableMapOf<WorldRenderTest, WorldRenderTestPosition?>()

    internal fun register(test: WorldRenderTest) {
        check(registered.putIfAbsent(test.name, test) == null) {
            "Duplicate world render test name '${test.name}'"
        }
    }

    @HandleEvent
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (active.isEmpty()) return

        val tests = registered.values.toList()
        val positions = testPositions(event, tests)
        for ((test, position) in active.toMap()) {
            val fixedPosition = position ?: positions.getValue(test).also { active[test] = it }
            test.render(event, fixedPosition)
        }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shtestworldrender") {
            description = "Toggle world-render diagnostic cases"
            category = CommandCategory.DEVELOPER_TEST
            argCallback("test", BrigadierArguments.greedyString(), registered.keys + "all") { name: String ->
                toggleTest(name)
            }
            simpleCallback {
                ChatUtils.userError("Provide a test name or 'all'. Available tests: ${registered.keys}")
            }
        }
    }

    private fun toggleTest(name: String) {
        if (name == "all") {
            if (active.keys.containsAll(registered.values)) {
                active.clear()
                ChatUtils.chat("World render tests are now §cdisabled§e.")
            } else {
                registered.values.forEach { active.putIfAbsent(it, null) }
                ChatUtils.chat("All world render tests are now §aactive§e.")
            }
            return
        }

        val test = registered[name]
        if (test == null) {
            ChatUtils.userError("Unknown test '$name'. Available tests: ${registered.keys}, all")
            return
        }
        if (test in active) {
            active.remove(test)
            ChatUtils.chat("World render test '$name' is now §cdisabled§e.")
        } else {
            active[test] = null
            ChatUtils.chat("World render test '$name' is now §aactive§e.")
        }
    }

    private fun testPositions(
        event: SkyHanniRenderWorldEvent,
        tests: List<WorldRenderTest>,
    ): Map<WorldRenderTest, WorldRenderTestPosition> {
        fun Vector3f.asLorenzVec() = LorenzVec(x.toDouble(), y.toDouble(), z.toDouble())

        val forward = Vector3f(0f, 0f, -1f).rotate(event.camera.rotation()).asLorenzVec()
        val right = Vector3f(1f, 0f, 0f).rotate(event.camera.rotation()).asLorenzVec()
        val up = Vector3f(0f, 1f, 0f).rotate(event.camera.rotation()).asLorenzVec()
        val cameraPosition = event.camera.position.toLorenzVec()
        val columns = 4
        val rows = (tests.size + columns - 1) / columns

        return tests.mapIndexed { index, test ->
            val column = index % columns
            val row = index / columns
            val point = cameraPosition + forward * test.distance +
                right * ((column - (columns - 1) / 2.0) * 3.5) +
                up * ((rows - 1) / 2.0 - row) * 3.5
            test to WorldRenderTestPosition(
                LorenzVec(floor(point.x), floor(point.y), floor(point.z)),
                forward,
            )
        }.toMap()
    }
}
