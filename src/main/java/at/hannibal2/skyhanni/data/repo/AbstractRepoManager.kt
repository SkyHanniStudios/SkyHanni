package at.hannibal2.skyhanni.data.repo

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.repo.ChatProgressUpdates.ChatProgressCategory
import at.hannibal2.skyhanni.data.repo.filesystem.RepoFileSystem
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.OSUtils.deleteRecursivelySafe
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.chat.TextHelper
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.chat.TextHelper.send
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.coroutines.CoroutineUtils
import at.hannibal2.skyhanni.utils.json.fromJson
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.mojang.brigadier.arguments.BoolArgumentType
import java.io.File
import java.lang.reflect.ParameterizedType
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

// TODO split into sub-classes "per-function," to slim down the function spam here
@Suppress("TooManyFunctions")
abstract class AbstractRepoManager<E : AbstractRepoReloadEvent> {
    /**
     * Should be user-friendly, e.g. "SkyHanni" or "NotEnoughUpdates".
     * Gets used in error messages and logging.
     */
    abstract val commonName: String

    /**
     * Should be relatively short, e.g. "SH" or "NEU".
     * Gets used in command registration, and as a prefix for constants, etc.
     */
    abstract val commonShortNameCased: String

    /**
     * The resource path of the backup repo. (e.g., "assets/skyhanni/repo.tar.gz")
     * This MUST be provided for the backup repo to work.
     */
    open val backupRepoResourcePath: String? = null

    abstract val repoFolderName: String

    open val legacyConfigDirectory: File? = null

    abstract val config: AbstractRepoConfig

    /**
     * Stores the currently checked-out commit for this repo.
     *
     * For example:
     * `.minecraft/skyhanni/shrepo.meta.json`
     */
    private val commitStorage: RepoCommitStorage by lazy {
        RepoCommitStorage(SkyHanniMod.dataDir.resolve("$repoFolderName.meta.json"))
    }

    /**
     * Local archive of the repo's default branch.
     *
     * For example:
     * `.minecraft/skyhanni/shrepo.tar.gz`
     */
    private val repoTgzFile: File by lazy {
        SkyHanniMod.dataDir.resolve("$repoFolderName.tar.gz")
    }

    @PublishedApi
    internal val logger by lazy { RepoLogger(this) }

    @Suppress("UNCHECKED_CAST")
    private val eventClass: Class<E> by lazy {
        (this::class.java.genericSuperclass as ParameterizedType).actualTypeArguments[0] as Class<E>
    }

    private val eventCtor by lazy {
        eventClass.getConstructor(AbstractRepoManager::class.java)
    }

    private val commonShortName by lazy { commonShortNameCased.lowercase() }
    private val successfulConstants = mutableSetOf<String>()
    private val unsuccessfulConstants = mutableSetOf<String>()
    private val gitRepo: GitRepo by lazy {
        GitRepo(config.location) { SkyHanniMod.feature.dev.debug.logRepoErrors }
    }
    private val repoMutex = Mutex()
    private val initCoroutine = repoCoroutineConfig("Init", repoMutex)
    private val reloadCoroutine = repoCoroutineConfig("Reload", repoMutex)
    private val updateCoroutine = repoCoroutineConfig("Update", repoMutex)
    private val statusCoroutine = repoCoroutineConfig("Status")

    abstract val updateCommand: String
    abstract val statusCommand: String
    abstract val reloadCommand: String

    val repoFileSystem by lazy { RepoFileSystem(logger) }

    private val repoDirectory: File by lazy { SkyHanniMod.dataDir.resolve(repoFolderName) }
    private val loadFromDisk get() = SkyHanniMod.feature.dev.debug.loadRepoFromDisk
    private val repoSource get() = if (loadFromDisk) repoDirectory else repoTgzFile

    var localRepoCommit: RepoCommit = RepoCommit()
        private set

    var isUsingBackup: Boolean = false
        private set

    private var shouldManuallyReload: Boolean = false
    private var loadingError: Boolean = false
    private var latestError = SimpleTimeMark.farPast()

    abstract val progressCategory: ChatProgressCategory

    open fun reportExtraStatusInfo(): Unit = Unit
    fun addSuccessfulConstant(constant: String) = successfulConstants.add(constant)
    fun addUnsuccessfulConstant(constant: String, e: Throwable): Nothing {
        unsuccessfulConstants.add(constant)
        logger.throwErrorWithCause("Could not load constant '$constant'", e)
    }

    fun getFailedConstants() = unsuccessfulConstants.toList()
    fun getGitHubRepoPath(): String = gitRepo.location

    private fun repoCoroutineConfig(repoAction: String, repoMutex: Mutex? = null) = CoroutineSettings(
        name = "$commonName Repo $repoAction Coroutine",
        timeout = 2.minutes,
        withIOContext = true,
    ).withMutex(repoMutex)

    private fun CoroutineSettings.launchRepoLoad(block: suspend () -> Unit): Job = launch {
        try {
            block()
        } finally {
            repoFileSystem.dispose()
        }
    }

    private fun readLocalCommit(): RepoCommit = (commitStorage.readFromFile() ?: RepoCommit()).also { localRepoCommit = it }

    private fun writeLocalCommit(commit: RepoCommit) {
        commitStorage.writeToFile(commit)
        localRepoCommit = commit
    }

    // Will be invoked by the implementation of this class
    internal fun registerCommands(event: CommandRegistrationEvent) {
        event.registerBrigadier(updateCommand) {
            description = "Remove and re-download the $commonName repo"
            category = CommandCategory.USERS_BUG_FIX
            simpleCallback { updateRepo("/$updateCommand", forceReset = true) }
            argCallback("force", BoolArgumentType.bool()) {
                description = "optionally only re-download if the repo is out of date"
                updateRepo("/$updateCommand force", forceReset = it)
            }
        }
        event.registerBrigadier(statusCommand) {
            description = "Shows the status of the $commonName repo"
            category = CommandCategory.USERS_BUG_FIX
            statusCoroutine.coroutineSimpleCallback {
                if (repoMutex.isLocked) {
                    logger.chat("$commonName repo is currently loading, try again once it is done.", color = "§e")
                    return@coroutineSimpleCallback
                }
                val progress = progressCategory.start("showing status via /$statusCommand")
                displayRepoStatus(progress, joinEvent = false, command = true)
                progress.end("done showing status")
            }
        }
        event.registerBrigadier(reloadCommand) {
            description = "Reloads the local $commonName repo"
            category = CommandCategory.DEVELOPER_TEST
            simpleCallback {
                val progress = progressCategory.start("reloading local repo via /$reloadCommand")
                progress.update("reloadLocalRepo")
                shouldManuallyReload = true
                reloadCoroutine.launchRepoLoad {
                    if (!loadRepoFiles(progress)) {
                        progress.end("Failed to load local repo files - aborting repository reload.")
                        logger.chatError("Could not load the local $commonName repo files, try /$updateCommand to fix it!")
                        return@launchRepoLoad
                    }
                    reloadRepository(progress, "$commonName repo loaded from local files successfully.")
                }
            }
        }
    }

    @PublishedApi
    internal fun resolvePath(dir: String, name: String) = "$dir/$name.json"

    // inline functions such as getConstant compile a call to exactly this signature into their callers,
    // so it must not become a default parameter: incremental builds then fail with NoSuchMethodError
    @PublishedApi
    internal fun readJsonElement(path: String): JsonElement? = readJsonElement(path, logMissing = true)

    @PublishedApi
    internal fun readJsonElement(path: String, logMissing: Boolean): JsonElement? {
        if (repoFileSystem.exists(path)) return repoFileSystem.readJson(path)
        with(repoFileSystem) { repoSource.readJsonFromSource(path) }?.let { return it }
        if (!logMissing) return null
        logger.error("Repo file not found: $path")
        return null
    }

    @PublishedApi
    internal suspend inline fun <reified T : Any> getRepoDataAsync(
        directory: String,
        fileName: String,
        gson: Gson = ConfigManager.gson,
    ): T = runCatching {
        val path = resolvePath(directory, fileName)
        val json = readJsonElement(path) ?: logger.throwError("Repo file '$fileName' not found.")
        withContext(Dispatchers.Default) {
            gson.fromJson<T>(json)
        }
    }.getOrElse { e ->
        logger.throwErrorWithCause("Repo parsing error while trying to read constant '$fileName'", e)
    }

    /** Like [getRepoDataAsync], but returns null without logging when the file does not exist. */
    @Suppress("InjectDispatcher")
    internal suspend inline fun <reified T : Any> getRepoDataOrNullAsync(
        directory: String,
        fileName: String,
        gson: Gson = ConfigManager.gson,
    ): T? {
        val result = runCatching {
            val json = readJsonElement(resolvePath(directory, fileName), logMissing = false) ?: return null
            check(!json.isJsonNull) { "Repo file '$fileName' contains only null." }
            withContext(Dispatchers.Default) {
                gson.fromJson<T>(json)
            }
        }
        return result.getOrElse { e ->
            logger.throwErrorWithCause("Repo parsing error while trying to read constant '$fileName'", e)
        }
    }

    // <editor-fold desc="Repo Management">
    fun updateRepo(reason: String, forceReset: Boolean = false) {
        val progress = progressCategory.start("updateRepo")
        progress.update("reason: $reason")
        progress.update("Remove and re-download, forceReset=$forceReset")
        shouldManuallyReload = true
        if (!config.location.valid) {
            logger.chatError("Invalid $commonName repo settings detected, resetting default settings.")
            resetRepositoryLocation()
        }

        updateCoroutine.launchRepoLoad {
            if (!fetchAndUnpackRepo(progress, command = true, forceReset = forceReset).canContinue) {
                logger.warn("Failed to fetch & unpack repo - aborting repository reload.")
                dumpDiagnosticsToLog("operation" to "fetchAndUnpack", "forceReset" to forceReset)
                return@launchRepoLoad
            }
            reloadRepository(progress, "$commonName repo updated successfully.")
            if (unsuccessfulConstants.isEmpty() && !isUsingBackup) return@launchRepoLoad
            val informed = logger.errorStateWithData(
                "Error updating reading $commonName repo",
                "no success",
                "usingBackupRepo" to isUsingBackup,
                "unsuccessfulConstants" to unsuccessfulConstants,
            )
            if (informed) return@launchRepoLoad
            logger.chat("§cFailed to load the $commonShortNameCased repo! See above for more infos.")
        }
    }

    private fun resetRepositoryLocation(manual: Boolean = false): Unit = with(config.location) {
        if (hasDefaultSettings()) {
            if (manual) logger.chat("$commonShortNameCased repo settings are already on default!")
            return
        }

        reset()
        if (!manual) return@with
        ChatUtils.clickableChat(
            "Reset $commonName repo settings to default. " +
                "Click §aUpdate repo Now §ein config or run /$updateCommand to update!",
            onClick = { updateRepo("click in chat after reset") },
            "§eClick to update the $commonShortNameCased repo!",
        )
    }

    fun initRepo() = progressCategory.startBlock("auto loading on init") { progress ->
        shouldManuallyReload = true
        initCoroutine.launchRepoLoad {
            deleteLegacyFiles()
            readLocalCommit()
            if (config.repoAutoUpdate) {
                if (!fetchAndUnpackRepo(progress, command = false).canContinue) {
                    progress.end("Failed to fetch & unpack repo - aborting.")
                    return@launchRepoLoad
                }
            } else if (!loadRepoFiles(progress)) {
                if (!switchToBackupRepo(progress).canContinue) {
                    progress.end("No repo on disk and backup failed.")
                    return@launchRepoLoad
                }
            }
            reloadRepository(progress)
        }.invokeOnCompletion { cause ->
            // `cause` is non-null only when the coroutine ended 'abnormally' (timeout or external cancellation)
            //  i.e. before any internal return path could call progress.end()
            // In all normal return paths above, progress is ended explicitly
            // We only need to guard here against the coroutine being torn down prematurely
            if (cause != null) {
                progress.end("init ended abnormally: ${cause.message}")
                dumpDiagnosticsToLog("exceptionType" to cause::class.simpleName, "exception" to cause.message)
            }
        }
    }

    // Code taken + adapted from NotEnoughUpdates
    private suspend fun switchToBackupRepo(
        progress: ChatProgressUpdates,
    ): FetchUnpackResult = CoroutineUtils.runCoroutineCatching {
        progress.update("switchToBackupRepo")
        if (PlatformUtils.isDevEnvironment) {
            progress.end("Can not use backup repo in dev env.")
            return FetchUnpackResult.FAILED
        }

        if (backupRepoResourcePath == null) {
            progress.update("No backup repo resource path provided, cannot switch to backup repo.")
            logger.warn("No backup repo resource path provided, cannot switch to backup repo.")
            return FetchUnpackResult.FAILED
        }

        progress.update("Attempting to switch to backup repo")
        logger.debug("Attempting to switch to backup repo")
        val inputStream = javaClass.classLoader.getResourceAsStream(backupRepoResourcePath) ?: run {
            progress.update("Failed to find backup resource '$backupRepoResourcePath'")
            logger.throwError("Failed to find backup resource '$backupRepoResourcePath'")
        }

        withContext(Dispatchers.IO) {
            repoTgzFile.parentFile?.mkdirs()
            Files.copy(inputStream, repoTgzFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        if (!loadRepoFiles(progress, isNewTgz = true)) {
            progress.update("Failed to load backup repo from tar.gz file: ${repoTgzFile.absolutePath}")
            logger.throwError("Failed to load backup repo from tar.gz file: ${repoTgzFile.absolutePath}")
        }

        isUsingBackup = true
        progress.update("writeToFile: switchToBackupRepo")
        writeLocalCommit(RepoCommit("backup-repo", time = null))
        progress.update("Successfully switched to backup repo")
        logger.debug("Successfully switched to backup repo")
        return FetchUnpackResult.SWITCHED_TO_BACKUP
    }.onFailure { e ->
        logger.error("Failed to switch to backup repo: ${e.message}")
        dumpDiagnosticsToLog("operation" to "switchToBackupRepo", "exceptionType" to e::class.simpleName, "exception" to e.message)
        progress.update("reason: ${e.message ?: "no reason"}")
        progress.end("Failed to switch to backup repo")
    }.getOrDefault(FetchUnpackResult.FAILED)

    private suspend fun isRepeatErrorOrFixed(progress: ChatProgressUpdates): Boolean {
        progress.update("isRepeatErrorOrFixed")
        if (latestError.passedSince() < 5.minutes || !config.repoAutoUpdate) {
            progress.end("is repeat error or auto update disabled")
            return true
        }
        latestError = SimpleTimeMark.now()

        val comparison = getCommitComparison(silentError = false)
        val isOutdated = comparison?.let { !it.hashesMatch } ?: run {
            logger.error("Failed to fetch latest commit for repo status check.")
            false
        }
        if (isOutdated) {
            logger.chat("Repo Issue caught, however the repo is outdated.\n§aTrying to update it now...")
            val result = try {
                fetchAndUnpackRepo(progress, command = false)
            } finally {
                repoFileSystem.dispose()
            }
            if (result == FetchUnpackResult.SUCCESS) {
                logger.chat("§a$commonName repo updated successfully!")
                progress.update("repo update successfully!")
                return true
            } else {
                logger.chat("§cFailed to update the $commonName repo.")
                progress.update("Failed to update the $commonName repo.")
            }
        }
        return false
    }

    suspend fun displayRepoStatus(progress: ChatProgressUpdates, joinEvent: Boolean, command: Boolean = false) {
        progress.update("displayRepoStatus for $commonName")
        if (joinEvent) return onJoinStatusError(progress)

        val currentDownloadedCommit = commitStorage.readFromFile()?.sha ?: "unknown"
        if (unsuccessfulConstants.isEmpty() && successfulConstants.isNotEmpty()) {
            logger.chat("$commonName repo working fine! Commit hash: §b$currentDownloadedCommit§r")
            reportExtraStatusInfo()
            return
        }

        if (!command && isRepeatErrorOrFixed(progress)) return
        logger.chatError("$commonName repo has errors! Commit hash: §b$currentDownloadedCommit§r")
        dumpDiagnosticsToLog()

        if (successfulConstants.isNotEmpty()) logger.chat("Successful Constants §7(${successfulConstants.size}):")
        for (constant in successfulConstants) logger.chat("   - §7$constant")

        logger.chat("Unsuccessful Constants §7(${unsuccessfulConstants.size}):", color = "§e")
        for (constant in unsuccessfulConstants) logger.chat("   - §7$constant", color = "§e")

        progress.update("reportExtraStatusInfo")
        reportExtraStatusInfo()
        progress.update("done with displayRepoStatus")
    }

    private suspend fun onJoinStatusError(progress: ChatProgressUpdates) {
        progress.update("onJoinStatusError")
        if (unsuccessfulConstants.isEmpty() || isRepeatErrorOrFixed(progress)) return
        // Last sanity check, we want to make sure repo is up to date before displaying
        val text = buildList {
            add("§c[SkyHanni-${SkyHanniMod.VERSION}] §7$commonName repo Issue!")
            add("§cSome features may not work. Please report this error on the Discord if it persists!")
            add("§7Repo Auto Update Value: §c${config.repoAutoUpdate}")
            add("§7Backup repo Value: §c$isUsingBackup")
            if (!config.repoAutoUpdate) add("§4You have repo Auto Update turned off, please try turning that on.")
            add("§cUnsuccessful Constants §7(${unsuccessfulConstants.size}):")
            for (constant in unsuccessfulConstants) {
                add("   §e- §7$constant")
            }
        }.map { it.asComponent() }
        TextHelper.multiline(text).send()
        dumpDiagnosticsToLog()
    }

    private enum class FetchUnpackResult(val canContinue: Boolean = true) {
        SUCCESS,
        SWITCHED_TO_BACKUP,
        FAILED(false),
    }

    /**
     * Returns a [RepoComparison] object that represents the 'diff' between the local commit,
     * and the latest commit from GitHub.
     * May return null if the latest commit could not be fetched.
     *
     * @param silentError If true, will not show errors to the user.
     */
    private suspend fun getCommitComparison(
        silentError: Boolean,
    ): RepoComparison? = gitRepo.getLatestCommit(silentError)?.let { latestCommit ->
        RepoComparison(
            commonName,
            readLocalCommit(),
            latestCommit,
        )
    }

    /**
     * Checks if the repo tar.gz exists and has some content. This is a sanity check to avoid trying to
     *  load from an empty or non-existent repo directory.
     * @return true if the repo file exists and has content, false otherwise.
     */
    private fun repoTgzHasContent() = repoTgzFile.exists() && repoTgzFile.length() > 0

    /**
     * Determines the latest commit on the GitHub repo and compares it to the current commit.
     * If out of date, will download the latest commit tar.gz file and unpack it into the repo directory.
     * Will automatically switch to the backup repo if the download fails or the unpacking fails,
     * unless `switchToBackupOnFail` is false.
     *
     * @param command If true, will report the status of the repo to the user.
     * @param silentError If true, will not log errors to the console.
     * @param forceReset If true, will always download the latest commit tar.gz file, even if the repo is up to date.
     * @param switchToBackupOnFail If true, will switch to the backup repo if the download or unpacking fails.
     * @return [FetchUnpackResult.SUCCESS] if the repo was successfully fetched and unpacked,
     *         [FetchUnpackResult.SWITCHED_TO_BACKUP] if the backup repo was used,
     *         [FetchUnpackResult.FAILED] if the repo could not be fetched or unpacked and no backup repo is available.
     */
    private suspend fun fetchAndUnpackRepo(
        progress: ChatProgressUpdates,
        command: Boolean,
        silentError: Boolean = true,
        forceReset: Boolean = false,
        switchToBackupOnFail: Boolean = true,
    ): FetchUnpackResult {
        progress.update("fetchAndUnpackRepo")

        val comparison = getCommitComparison(silentError) ?: run {
            return if (switchToBackupOnFail) switchToBackupRepo(progress)
            else FetchUnpackResult.FAILED
        }

        if (comparison.hashesMatch && !forceReset && repoTgzHasContent() && unsuccessfulConstants.isEmpty()) {
            if (command) {
                comparison.reportRepoUpToDate()
                shouldManuallyReload = false
            }

            return if (loadRepoFiles(progress)) {
                FetchUnpackResult.SUCCESS
            } else if (switchToBackupOnFail) {
                switchToBackupRepo(progress)
            } else {
                FetchUnpackResult.FAILED
            }
        }

        if (command) {
            if (!comparison.hashesMatch) {
                progress.update("hashes don't match, outdated!")
                comparison.reportRepoOutdated()
            } else if (forceReset) comparison.reportForceRebuild()
        }

        progress.update("downloadCommitTgzToFile")
        if (!gitRepo.downloadCommitTgzToFile(repoTgzFile)) {
            progress.update("Failed to download the repo tar.gz file from GitHub.")
            logger.error("Failed to download the repo tar.gz file from GitHub.")
            dumpDiagnosticsToLog("operation" to "download tar.gz", "destination" to repoTgzFile.name)
            return if (switchToBackupOnFail) switchToBackupRepo(progress)
            else {
                progress.update("FetchUnpackResult.FAILED")
                FetchUnpackResult.FAILED
            }
        }

        if (!loadRepoFiles(progress, isNewTgz = true)) {
            return if (switchToBackupOnFail) switchToBackupRepo(progress)
            else FetchUnpackResult.FAILED
        }

        progress.update("writeToFile: fetchAndUnpackRepo")
        writeLocalCommit(comparison.latest)
        isUsingBackup = false
        return FetchUnpackResult.SUCCESS
    }

    private suspend fun loadRepoFiles(progress: ChatProgressUpdates, isNewTgz: Boolean = false): Boolean {
        if (!loadFromDisk) return loadRepoFromTgz(progress)
        val shouldExtract = isNewTgz || !repoDirectory.exists()
        return with(repoFileSystem) {
            if (shouldExtract && !repoTgzFile.extractTgzTo(repoDirectory, progress)) false
            else repoDirectory.loadFromDirectory(progress)
        }
    }

    // TODO `loadRepoFromTgz` should take the `switchToBackupOnFail` param, and be the central
    //  handler + dispatcher for doing so, instead of having each caller handle it "themselves".
    //  Return type should then change to `FetchUnpackResult`.
    private suspend fun loadRepoFromTgz(progress: ChatProgressUpdates): Boolean = with(repoFileSystem) {
        progress.update("loadFromTgz")
        if (repoTgzFile.loadFromTgz(progress)) {
            progress.update("Repo tar.gz loaded successfully")
            return true
        }

        progress.update("Failed to unpack the repo tar.gz file.")
        logger.error("Failed to unpack the repo tar.gz file.")
        dumpDiagnosticsToLog(
            "operation" to "unpack tar.gz",
            "tgzFile" to repoTgzFile.name,
            "tgzSize" to repoTgzFile.length(),
        )

        return false
    }

    /**
     * Called before the repo reload event is fired, but inside the IO coroutine.
     */
    open suspend fun extraReloadCoroutineWork(progress: ChatProgressUpdates) = Unit

    private suspend fun reloadRepository(progress: ChatProgressUpdates, answerMessage: String = "") {
        progress.update("reloadRepository")
        if (!shouldManuallyReload) {
            progress.end("should not manually reload")
            return
        }
        shouldManuallyReload = false
        loadingError = false
        successfulConstants.clear()
        unsuccessfulConstants.clear()
        progress.update("extraReloadCoroutineWork")
        extraReloadCoroutineWork(progress)

        val event = eventCtor.newInstance(this)
        progress.update("posting events: ${event.javaClass.simpleName}")
        event.post { error ->
            if (loadingError) return@post
            progress.update("Error while posting repo reload event: ${error.message}")
            logger.errorWithData(error, "Error while posting repo reload event")
            loadingError = true
        }
        progress.update("post done")

        if (answerMessage.isNotEmpty() && !loadingError) {
            progress.end("answerMessage: $answerMessage")
            logger.chat("§a$answerMessage")
        } else if (loadingError) {
            progress.end("Error with the $commonShortName repo detected")
            ChatUtils.clickableChat(
                "Error with the $commonShortName repo detected, try /$updateCommand to fix it!",
                onClick = { updateRepo("click on chat after error") },
                "§eClick to update the repo!",
                prefixColor = "§c",
            )
            if (unsuccessfulConstants.isEmpty()) unsuccessfulConstants.add("All Constants")
        } else {
            progress.end("done reloading $commonShortName repo")
        }
    }

    // TODO: Remove in 10.0.0
    private fun deleteLegacyFiles() {
        if (!loadFromDisk) repoDirectory.deleteRecursivelySafe()
        val configDirectory = legacyConfigDirectory ?: return
        configDirectory.resolve("repo").deleteRecursivelySafe()
        configDirectory.resolve("currentCommit.json").delete()
    }

    internal fun dumpDiagnosticsToLog(vararg extraData: Pair<String, Any?>) = with(logger) {
        val loc = config.location
        debug("Diagnostic dump for $commonName:")
        debug("  config: autoUpdate=${config.repoAutoUpdate}")
        debug("  location: ${loc.user}/${loc.repoName}@${loc.branch} (default=${loc.hasDefaultSettings()})")
        debug("  localCommit: sha=${localRepoCommit.sha ?: "none"}, time=${localRepoCommit.time ?: "none"}")
        debug("  usingBackup: $isUsingBackup")
        debug("  tgzFile: exists=${repoTgzFile.exists()}, size=${repoTgzFile.length()}, path=${repoTgzFile.absolutePath}")
        debug("  fileSystem: ${repoFileSystem::class.simpleName}")
        debug("  successful: ${successfulConstants.size}, failed: ${unsuccessfulConstants.size}")
        if (unsuccessfulConstants.isNotEmpty()) {
            debug("  failedConstants: ${unsuccessfulConstants.joinToString()}")
        }
        if (extraData.isNotEmpty()) {
            debug("  extra:")
            for ([key, value] in extraData) debug("    $key: $value")
        }
    }
}
