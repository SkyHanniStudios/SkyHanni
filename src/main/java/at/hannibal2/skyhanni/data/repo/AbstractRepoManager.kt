package at.hannibal2.skyhanni.data.repo

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.repo.ChatProgressUpdates.ChatProgressCategory
import at.hannibal2.skyhanni.data.repo.filesystem.DiskRepoFileSystem
import at.hannibal2.skyhanni.data.repo.filesystem.MemoryRepoFileSystem
import at.hannibal2.skyhanni.data.repo.filesystem.RepoFileSystem
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.OSUtils.deleteRecursivelySafe
import at.hannibal2.skyhanni.utils.OSUtils.isLinkOrJunction
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.chat.TextHelper
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.chat.TextHelper.send
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.json.fromJson
import at.hannibal2.skyhanni.utils.json.getJson
import at.hannibal2.skyhanni.utils.system.LazyVar
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.mojang.brigadier.arguments.BoolArgumentType
import java.io.File
import java.lang.reflect.ParameterizedType
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.CopyActionResult
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.OnErrorResult
import kotlin.io.path.copyToRecursively
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

@Suppress("TooManyFunctions", "LargeClass")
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
     * The resource path of the backup repo. (e.g., "assets/skyhanni/shrepo.tar.gz")
     * This MUST be provided for the backup repo to work.
     */
    open val backupRepoResourcePath: String? = null

    /** Name of the repo folder, also used for its commit file, archive and log file. */
    abstract val repoFolderName: String

    /**
     * Directory the repo is migrated out of, relative to the working directory and not to
     * [SkyHanniMod.configDir]. Null disables the migration.
     */
    open val legacyConfigDirectory: File? = null

    abstract val config: AbstractRepoConfig

    /**
     * The root directory for this specific repo.
     *
     * For example:
     * `.minecraft/skyhanni/shrepo` or `.minecraft/skyhanni/neurepo`
     */
    val repoDirectory: File by lazy {
        SkyHanniMod.dataDir.resolve(repoFolderName)
    }

    /**
     * Stores the currently checked-out commit for this repo.
     *
     * For example:
     * `.minecraft/skyhanni/shrepo.meta.json`
     */
    private val commitFile: File by lazy {
        SkyHanniMod.dataDir.resolve("$repoFolderName.meta.json")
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

    /**
     * Stores commit metadata for this repo.
     */
    private val commitStorage: RepoCommitStorage by lazy {
        RepoCommitStorage(commitFile)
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
    private val repoIOCoroutineConfig = repoCoroutineConfig("IO")
    private val repoInitCoroutineConfig = repoCoroutineConfig("Init", repoMutex)
    private val repoReloadCoroutineConfig = repoCoroutineConfig("Reload", repoMutex)
    private val repoUpdateCoroutineConfig = repoCoroutineConfig("Update", repoMutex)

    // A timeout cannot interrupt the blocking copy.
    private val repoMigrationCoroutineConfig = repoCoroutineConfig("Migration", repoMutex, timeout = Duration.INFINITE)
    private val commandConfig = CoroutineSettings("$commonName command")

    abstract val updateCommand: String
    abstract val statusCommand: String
    abstract val reloadCommand: String

    var repoFileSystem: RepoFileSystem by LazyVar { DiskRepoFileSystem(repoDirectory, logger) }
        private set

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

    private fun repoCoroutineConfig(
        repoAction: String,
        repoMutex: Mutex? = null,
        timeout: Duration = 2.minutes,
    ) = CoroutineSettings(
        name = "$commonName Repo $repoAction Coroutine",
        timeout = timeout,
        withIOContext = true,
    ).withMutex(repoMutex)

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
            coroutineSimpleCallback(commandConfig) {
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
                repoReloadCoroutineConfig.launch {
                    reloadRepository(progress, "$commonName repo loaded from local files successfully.")
                }
            }
        }
    }

    @PublishedApi
    internal fun resolvePath(dir: String, name: String) = "$dir/$name.json"

    @PublishedApi
    internal fun readJsonElement(path: String): JsonElement? {
        if (repoFileSystem.exists(path)) return repoFileSystem.readJson(path)
        val fallback = repoDirectory.resolve(path)
        if (fallback.isFile) return fallback.getJson()
        val repoDiagnostic = when {
            !repoDirectory.exists() -> "repo directory does not exist at '${repoDirectory.absolutePath}'"
            !repoDirectory.isDirectory -> "repo path exists but is not a directory: '${repoDirectory.absolutePath}'"
            else -> repoDirectory.list()?.size?.let { "$it top-level entries in repo directory" }
                ?: "repo directory exists but could not be listed"
        }
        logger.error("Repo file not found: $path ($repoDiagnostic)")
        return null
    }

    @PublishedApi
    @Suppress("InjectDispatcher")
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

        repoUpdateCoroutineConfig.launch {
            if (!fetchAndUnpackRepo(progress, command = true, forceReset = forceReset).canContinue) {
                logger.warn("Failed to fetch & unpack repo - aborting repository reload.")
                dumpDiagnosticsToLog("operation" to "fetchAndUnpack", "forceReset" to forceReset)
                return@launch
            }
            reloadRepository(progress, "$commonName repo updated successfully.")
            if (unsuccessfulConstants.isEmpty() && !isUsingBackup) return@launch
            val informed = logger.errorStateWithData(
                "Error updating reading $commonName repo",
                "no success",
                "usingBackupRepo" to isUsingBackup,
                "unsuccessfulConstants" to unsuccessfulConstants,
            )
            if (informed) return@launch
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
        // TODO: Remove in 10.0.0
        repoMigrationCoroutineConfig.launch {
            progress.update("updateLegacyFiles")
            updateLegacyFiles()
        }.invokeOnCompletion {
            // Launched afterwards, so the migration does not use up the init timeout.
            launchInit(progress)
        }
    }

    private fun launchInit(progress: ChatProgressUpdates) {
        repoInitCoroutineConfig.launch {
            if (config.repoAutoUpdate) {
                if (!fetchAndUnpackRepo(progress, command = false).canContinue) {
                    progress.end("Failed to fetch & unpack repo - aborting.")
                    return@launch
                }
            } else if (!repoDirectoryHasContent()) {
                if (!switchToBackupRepo(progress).canContinue) {
                    progress.end("No repo on disk and backup failed.")
                    return@launch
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
    private suspend fun switchToBackupRepo(progress: ChatProgressUpdates): FetchUnpackResult = runCatching {
        progress.update("switchToBackupRepo")
        if (PlatformUtils.isDevEnvironment) {
            progress.end("Can not use backup repo in dev env.")
            return@runCatching FetchUnpackResult.FAILED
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

        progress.update("prepCleanRepoFileSystem")
        if (!prepCleanRepoFileSystem(progress)) {
            progress.update("Could not prepare the repo directory, cannot switch to backup repo.")
            return@runCatching FetchUnpackResult.FAILED
        }

        @Suppress("InjectDispatcher")
        withContext(Dispatchers.IO) {
            Files.copy(inputStream, repoTgzFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        if (!repoFileSystem.loadFromTgz(progress, repoTgzFile)) {
            progress.update("Failed to load backup repo from tar.gz file: ${repoTgzFile.absolutePath}")
            logger.throwError("Failed to load backup repo from tar.gz file: ${repoTgzFile.absolutePath}")
        }
        deleteArchiveFiles()

        isUsingBackup = true
        progress.update("writeToFile: switchToBackupRepo")
        commitStorage.writeToFile(RepoCommit("backup-repo", time = null))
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
            val result = fetchAndUnpackRepo(progress, command = false)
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
    private suspend fun getCommitComparison(silentError: Boolean): RepoComparison? {
        localRepoCommit = commitStorage.readFromFile() ?: RepoCommit()
        val latestRepoCommit = gitRepo.getLatestCommit(silentError) ?: return null
        return RepoComparison(commonName, localRepoCommit, latestRepoCommit)
    }

    /**
     * Checks if the repo directory exists and has any .json files in it. This is a sanity check to avoid trying to
     *  load from an empty or non-existent repo directory.
     * @return true if the repo directory exists and has .json files, false otherwise.
     */
    private fun repoDirectoryHasContent() = repoDirectory.exists() &&
        repoDirectory.walkTopDown().any { it.isFile && it.extension == "json" }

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
     *         [FetchUnpackResult.FAILED] if the repo directory could not be prepared,
     *         or if the repo could not be fetched or unpacked and no backup repo is available.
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
        if (comparison.hashesMatch && !forceReset && repoDirectoryHasContent() && unsuccessfulConstants.isEmpty()) {
            if (command) {
                comparison.reportRepoUpToDate()
                shouldManuallyReload = false
            }
            return FetchUnpackResult.SUCCESS
        } else if (command) {
            if (!comparison.hashesMatch) {
                progress.update("hashes don't match, outdated!")
                comparison.reportRepoOutdated()
            } else if (forceReset) comparison.reportForceRebuild()
        }

        progress.update("prepCleanRepoFileSystem")
        if (!prepCleanRepoFileSystem(progress)) {
            // The backup would need the same directory.
            progress.update("FetchUnpackResult.FAILED")
            return FetchUnpackResult.FAILED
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

        progress.update("loadFromTgz")
        // Actually unpack the repo tar.gz file into our local 'file system'
        return if (!repoFileSystem.loadFromTgz(progress, repoTgzFile)) {
            progress.update("Failed to unpack the downloaded tar.gz file.")
            logger.error("Failed to unpack the downloaded tar.gz file.")
            dumpDiagnosticsToLog(
                "operation" to "unpack tar.gz",
                "tgzFile" to repoTgzFile.name,
                "tgzSize" to repoTgzFile.length(),
            )
            if (switchToBackupOnFail) switchToBackupRepo(progress)
            else FetchUnpackResult.FAILED
        } else {
            deleteArchiveFiles()
            progress.update("writeToFile: fetchAndUnpackRepo")
            commitStorage.writeToFile(comparison.latest)
            isUsingBackup = false
            FetchUnpackResult.SUCCESS
        }
    }

    /**
     * Empties the repo directory and creates a fresh file system for it.
     *
     * @return false if it is a link that could not be deleted.
     */
    private fun prepCleanRepoFileSystem(progress: ChatProgressUpdates): Boolean {
        progress.update("deleteRecursively")
        if (repoDirectory.toPath().isLinkOrJunction()) {
            // Only the link, never what it points at.
            if (!repoDirectory.deleteRecursivelySafe()) {
                logger.error("Could not delete the link at ${repoDirectory.absolutePath}, leaving its target untouched.")
                return false
            }
            val message = "Deleted the link at ${repoDirectory.absolutePath}, the files it pointed at are untouched. " +
                "Re-create the link with repo auto update off to keep using it, /$updateCommand replaces it again."
            logger.warn(message)
            SkyHanniMod.logger.warn(message)
        } else {
            repoDirectory.listFiles()?.forEach { it.deleteRecursivelySafe() }
        }

        progress.update("createAndClean")
        repoFileSystem = repoDirectory.let { root ->
            if (config.unzipToMemory) MemoryRepoFileSystem(root, logger, repoIOCoroutineConfig)
            else DiskRepoFileSystem(root, logger)
        }.apply { deleteRecursively("") }

        progress.update("mkdirs")
        repoDirectory.mkdirs()
        progress.update("createNewFile")
        repoTgzFile.createNewFile()
        progress.update("done with prepCleanRepoFileSystem")
        return true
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
        deleteArchiveFiles()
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
        // Only check if we can dispose after the event has been posted, as we may see speed increases using
        // the MemoryRepoFileSystem for the event, and writing to disk after the event.
        progress.update("transitionAfterReload")
        repoFileSystem = repoFileSystem.transitionAfterReload(progress)

        progress.update("transitionAfterReload done")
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

    private fun deleteArchiveFiles() {
        repoTgzFile.delete()
    }

    /**
     * Moves the repo and its commit file out of [legacyConfigDirectory].
     * The commit file only moves once the legacy repo directory is gone.
     */
    private fun updateLegacyFiles() {
        val configDirectory = legacyConfigDirectory ?: return
        val legacyRepoDirectory = configDirectory.resolve("repo").toPath()
        // Also finds dead links.
        if (Files.exists(legacyRepoDirectory, LinkOption.NOFOLLOW_LINKS)) {
            if (!migrateLegacyRepoDirectory(legacyRepoDirectory)) return
        }
        migrateLegacyCommitFile(configDirectory)
    }

    /**
     * Moves or copies the legacy repo directory to [repoDirectory] without following links.
     * A linked legacy directory is only deleted, a linked [repoDirectory] blocks the migration.
     *
     * @return false if the legacy directory is neither migrated nor removed.
     */
    private fun migrateLegacyRepoDirectory(legacy: Path): Boolean {
        if (legacy.isLinkOrJunction()) {
            val deleted = legacy.toFile().deleteRecursivelySafe()
            val message = if (deleted) {
                "Deleted the legacy repo link at ${legacy.toAbsolutePath()} instead of copying what it points at. " +
                    "Re-create it at ${repoDirectory.absolutePath} with repo auto update off if it is still needed."
            } else {
                "Could not delete the legacy repo link at ${legacy.toAbsolutePath()}, keeping it."
            }
            logger.warn(message)
            SkyHanniMod.logger.warn(message)
            return deleted
        }

        val target = repoDirectory.toPath()
        if (target.isLinkOrJunction()) {
            // Copying would write into the link target.
            val message = "${repoDirectory.absolutePath} is a link, so the legacy repo directory at " +
                "${legacy.toAbsolutePath()} stays in place. Delete it by hand if it is no longer needed."
            logger.warn(message)
            SkyHanniMod.logger.warn(message)
            return false
        }

        logger.warn("Migrating legacy repo directory to: ${repoDirectory.absolutePath}")
        repoDirectory.parentFile?.mkdirs()
        if (!moveLegacyRepoDirectory(legacy, target) && !copyLegacyRepoDirectory(legacy, target)) {
            logger.error("Failed to migrate legacy repo directory from ${legacy.toAbsolutePath()}")
            return false
        }
        // Leftover log files.
        target.resolve("logs").toFile().deleteRecursivelySafe()
        return true
    }

    // Only a rename, so links inside stay links.
    private fun moveLegacyRepoDirectory(legacy: Path, target: Path): Boolean {
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) return false
        return runCatching {
            Files.move(legacy, target)
        }.onFailure { e ->
            logger.warn("Could not move the legacy repo directory, copying it instead: ${e.message}")
        }.isSuccess
    }

    // Merges into an existing target and skips links and junctions.
    @OptIn(ExperimentalPathApi::class)
    private fun copyLegacyRepoDirectory(legacy: Path, target: Path): Boolean {
        // TERMINATE does not throw.
        var terminated = false
        val copied = runCatching {
            legacy.copyToRecursively(
                target,
                onError = { source, _, exception ->
                    // Qualified, kotlin.io has its own FileAlreadyExistsException.
                    if (exception is java.nio.file.FileAlreadyExistsException) {
                        OnErrorResult.SKIP_SUBTREE
                    } else {
                        logger.error("Failed to copy legacy repo entry $source: ${exception.message}")
                        terminated = true
                        OnErrorResult.TERMINATE
                    }
                },
                followLinks = false,
            ) { source, destination ->
                if (source.isLinkOrJunction()) {
                    logger.warn("Skipped the link $source while copying the legacy repo directory.")
                    return@copyToRecursively CopyActionResult.SKIP_SUBTREE
                }
                val sourceIsDirectory = Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)
                val destinationIsDirectory = Files.isDirectory(destination, LinkOption.NOFOLLOW_LINKS)
                // A skipped type mismatch would lose the entry.
                if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS) && sourceIsDirectory != destinationIsDirectory) {
                    logger.error("$destination exists with a different type, keeping the legacy repo directory.")
                    terminated = true
                    return@copyToRecursively CopyActionResult.TERMINATE
                }
                source.copyToIgnoringExistingDirectory(destination, followLinks = false)
            }
        }.onFailure { e ->
            logger.error("Uncaught exception while copying the legacy repo directory: ${e.message}")
        }.isSuccess && !terminated
        if (copied) legacy.toFile().deleteRecursivelySafe()
        return copied
    }

    private fun migrateLegacyCommitFile(configDirectory: File) {
        val legacyCommitFile = configDirectory.resolve("currentCommit.json").takeIf { it.exists() } ?: return
        if (commitFile.exists()) {
            legacyCommitFile.delete()
            return
        }
        logger.warn("Moving legacy commit file to: ${commitFile.absolutePath}")
        commitFile.parentFile?.mkdirs()
        runCatching {
            Files.move(legacyCommitFile.toPath(), commitFile.toPath())
        }.onFailure { moveError ->
            runCatching {
                legacyCommitFile.copyTo(commitFile, overwrite = false)
            }.onSuccess {
                legacyCommitFile.delete()
            }.onFailure { copyError ->
                logger.error(
                    "Failed to move or copy legacy commit file; keeping original: ${legacyCommitFile.absolutePath} " +
                        "(move: ${moveError.message}, copy: ${copyError.message})",
                )
            }
        }
    }

    internal fun dumpDiagnosticsToLog(vararg extraData: Pair<String, Any?>) = with(logger) {
        val loc = config.location
        val fileCount = repoDirectory.walkTopDown().count { it.isFile }
        debug("Diagnostic dump for $commonName:")
        debug("  config: autoUpdate=${config.repoAutoUpdate}, unzipToMemory=${config.unzipToMemory}")
        debug("  location: ${loc.user}/${loc.repoName}@${loc.branch} (default=${loc.hasDefaultSettings()})")
        debug("  localCommit: sha=${localRepoCommit.sha ?: "none"}, time=${localRepoCommit.time ?: "none"}")
        debug("  usingBackup: $isUsingBackup")
        debug("  repoDir: exists=${repoDirectory.exists()}, files=$fileCount, path=${repoDirectory.absolutePath}")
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
