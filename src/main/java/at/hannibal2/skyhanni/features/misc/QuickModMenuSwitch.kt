package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.enums.OutsideSBFeature
import at.hannibal2.skyhanni.data.jsonobjects.repo.ModGuiSwitcherJson
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.render.gui.GuiScreenOpenEvent
import at.hannibal2.skyhanni.events.render.gui.ScreenDrawnEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.ReflectionUtils.getPrivateFieldValue
import at.hannibal2.skyhanni.utils.ReflectionUtils.getPublicFieldValue
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.addLine
import at.hannibal2.skyhanni.utils.renderables.primitives.text

@SkyHanniModule
object QuickModMenuSwitch {

    private val config get() = SkyHanniMod.feature.misc.quickModMenuSwitch
    private val reloadRepoCoroutine = CoroutineSettings("quick mod menu switch repo reload")

    private var display = emptyList<Renderable>()
    private var latestGuiPath = ""

    private var mods: List<Mod>? = null

    private var currentlyOpeningMod = ""
    private var lastGuiOpen = 0L

    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) = reloadRepoCoroutine.launch {
        mods = event.getConstantAsync<ModGuiSwitcherJson>("ModGuiSwitcher").mods.filter { mod ->
            mod.value.guiPath.any { runCatching { Class.forName(it) }.isSuccess }
        }.map { [name, mod] ->
            Mod(name, mod.description, mod.command, mod.guiPath)
        }
    }

    @HandleEvent(onlyOnSkyblockOrFeatures = [OutsideSBFeature.QUICK_MOD_MENU_SWITCH])
    private fun onGuiScreenOpen(event: GuiScreenOpenEvent) = queueUpdate()

    @HandleEvent(onlyOnSkyblockOrFeatures = [OutsideSBFeature.QUICK_MOD_MENU_SWITCH])
    private fun onKeyDown() {
        if (MinecraftCompat.screen != null) queueUpdate()
    }

    private fun queueUpdate() {
        if (config.enabled) DelayedRun.runNextTickEnd(::update)
    }

    class Mod(val name: String, val description: List<String>, val command: String, private val guiPath: List<String>) {

        fun isInGui() = guiPath.any { latestGuiPath.startsWith(it) }
    }

    private fun update() {
        var openGui = MinecraftCompat.screen?.javaClass?.name ?: "none"
        openGui = handleAbstractGuis(openGui)
        if (latestGuiPath != openGui) {
            latestGuiPath = openGui

            if (SkyHanniMod.feature.dev.debug.modMenuLog) {
                ChatUtils.debug("Open GUI: $latestGuiPath")
            }
        }
        val mods = mods ?: return

        display = if (!shouldShow(mods)) {
            emptyList()
        } else {
            renderDisplay(mods)
        }
    }

    private fun shouldShow(mods: List<Mod>): Boolean {
        if (config.insideEscapeMenu && isEscapeMenu(latestGuiPath)) return true
        if (config.insidePlayerInventory && latestGuiPath == "net.minecraft.client.gui.inventory.GuiInventory") return true

        return mods.any { it.isInGui() }
    }

    private fun isEscapeMenu(path: String) = when (path) {
        "net.minecraft.client.gui.GuiIngameMenu" -> true
        "me.powns.togglesneak.gui.screens.GuiOptionsReplace" -> true
        else -> false
    }

    private fun handleAbstractGuis(openGui: String): String =
        if (openGui == "gg.essential.vigilance.gui.SettingsGui") {
            val clazz = Class.forName("gg.essential.vigilance.gui.SettingsGui")
            val titleBarDelegate = clazz.getPrivateFieldValue("titleBar\$delegate", MinecraftCompat.screen)
            val titleBar = titleBarDelegate.getPrivateFieldValue(0)
            val gui = titleBar.getPrivateFieldValue("gui")
            val config = gui.getPrivateFieldValue("config")

            config.javaClass.name
        } else if (openGui == "cc.polyfrost.oneconfig.gui.OneConfigGui") {
            val actualGui = MinecraftCompat.screen ?: return openGui
            val currentPage = actualGui.getPrivateFieldValue("currentPage")
            if (currentPage.javaClass.simpleName == "ModConfigPage") {
                val optionPage = currentPage.getPrivateFieldValue("page")
                val mod = optionPage.getPublicFieldValue("mod")
                val modName = mod.getPublicFieldValue("name") as String
                "cc.polyfrost.oneconfig.gui.OneConfigGui:$modName"
            } else openGui
        } else openGui

    private fun renderDisplay(mods: List<Mod>) = buildList {
        for (mod in mods) {
            val currentlyOpen = mod.isInGui()
            val nameFormat = if (currentlyOpen) "§c" else ""
            var opening = mod.name == currentlyOpeningMod
            if (currentlyOpen && opening) {
                currentlyOpeningMod = ""
                opening = false
            }
            val nameSuffix = if (opening) " §7(opening...)" else ""
            val renderable = Renderable.link(
                Renderable.text(nameFormat + mod.name),
                bypassChecks = true,
                onLeftClick = { open(mod) },
                condition = { System.currentTimeMillis() > lastGuiOpen + 250 },
            )
            addLine {
                add(renderable)
                addString(nameSuffix)
            }
        }
    }

    private fun open(mod: Mod) {
        try {
            lastGuiOpen = System.currentTimeMillis()
            currentlyOpeningMod = mod.name
            update()
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error trying to open the gui for mod " + mod.name)
        }
    }

    @HandleEvent(onlyOnSkyblockOrFeatures = [OutsideSBFeature.QUICK_MOD_MENU_SWITCH])
    fun onScreenDrawn(event: ScreenDrawnEvent) {
        if (!config.enabled) return

        DrawContextUtils.pushPop {
            config.pos.renderRenderables(display, posLabel = "Quick Mod Menu Switch")
        }
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "dev.modMenuLog", "dev.debug.modMenuLog")
    }
}
