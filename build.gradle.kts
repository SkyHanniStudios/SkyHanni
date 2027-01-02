import at.hannibal2.skyhanni.skyhannimodule.VirtualEnumWriter
import at.skyhanni.sharedvariables.ProjectTarget
import dev.detekt.gradle.Detekt
import dev.detekt.gradle.DetektCreateBaselineTask
import net.fabricmc.loom.task.RemapSourcesJarTask
import net.fabricmc.loom.task.ValidateAccessWidenerTask
import net.fabricmc.loom.task.prod.ClientProductionRunTask
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.build.event.BuildEventsListenerRegistry
import org.gradle.kotlin.dsl.support.serviceOf
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.CompilerPluginConfig
import org.jetbrains.kotlin.gradle.plugin.InternalSubpluginOption
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import skyhannibuildsystem.BuildProgress
import skyhannibuildsystem.BuildProgressService
import skyhannibuildsystem.ChangelogVerification
import skyhannibuildsystem.JavacProgressArgument
import skyhannibuildsystem.DownloadBackupRepo
import skyhannibuildsystem.KotlinAotCache
import skyhannibuildsystem.NestedJarsFilter
import skyhannibuildsystem.PublishToModrinth
import skyhannibuildsystem.progress.KspProgressProbe
import com.google.devtools.ksp.gradle.KspAATask
import kotlin.jvm.java
import org.gradle.jvm.tasks.Jar as GradleJar

plugins {
    idea
    java
    alias(libs.plugins.shadow)
    id("net.fabricmc.fabric-loom")
    kotlin("jvm")
    id("com.google.devtools.ksp")
    `maven-publish`
    id("me.daecole.daetekt")
}

val target = ProjectTarget.entries.find { it.projectPath == project.path }!!
val primaryTarget = ProjectTarget.MODERN_26300

// Toolchains:
java {
    toolchain.languageVersion.set(target.minecraftVersion.javaLanguageVersion)
}
val runDirectory = rootProject.file("run")
runDirectory.mkdirs()

// Minecraft configuration:
loom.apply {
    val classTweakerFile = sc.process(
        rootProject.file("src/main/resources/skyhanni.classtweaker"),
        "build/skyhanni.classtweaker",
    )
    if (classTweakerFile.exists()) {
        accessWidenerPath = classTweakerFile
    } else {
        println("No classTweaker file for ${target.minecraftVersion}")
    }

    runs {
        named("client") {
            generateRunConfig = true
            preferGradleTask = true
            appendProjectPathToDisplayName.set(true)
            this.runDirectory = rootProject.file("versions/${target.projectName}/run").relativeTo(projectDir)
            if (System.getenv("repo_action") != "true") {
                systemProperties.put("devauth.configDir", rootProject.file(".devauth").absolutePath)
            }
            jvmArguments.add("-Xmx4G")
        }
        removeIf { it.name == "server" }
    }
}

val shadowImpl = configurations.create("shadowImpl") {
    configurations.implementation.get().extendsFrom(this)
}

val shadowOnly = configurations.create("shadowOnly")

val buildSrcJar = files(rootProject.layout.projectDirectory.file("buildSrc/build/libs/buildSrc.jar"))

val buildProgressService = gradle.sharedServices.registerIfAbsent("buildProgress", BuildProgressService::class.java) {}
serviceOf<BuildEventsListenerRegistry>().onTaskCompletion(buildProgressService)
val buildProgressDirectory = layout.projectDirectory.dir(BuildProgress.DIRECTORY).asFile
val buildProgressTimings = System.getenv("CI") != null || findProperty(BuildProgress.TIMING_PROPERTY) == "true"
val kspProcessorCount = rootProject.layout.projectDirectory
    .file("buildSrc/src/main/resources/META-INF/services/com.google.devtools.ksp.processing.SymbolProcessorProvider")
    .asFile.readLines().count(String::isNotBlank)

val virtualEnums = ":${VirtualEnumWriter.TASK}"

val buildProgressPlugin = configurations.create("buildProgressPlugin") {
    isCanBeConsumed = false
    isTransitive = false
}

val buildProgressJavacPlugin = configurations.create("buildProgressJavacPlugin") {
    isCanBeConsumed = false
    isTransitive = false
    extendsFrom(buildProgressPlugin)
}

val mixinTestRuntime = configurations.create("mixinTestRuntime") {
    isCanBeConsumed = false
    extendsFrom(configurations.testRuntimeClasspath.get())
}

val includeBackupRepo = tasks.register<DownloadBackupRepo>("includeBackupRepo") {
    description = "Download the SH repo archive, bundled as the backup repo"
    this.user = "SkyHanniStudios"
    this.repo = "SkyHanni-REPO"
    this.branch = "main"
    this.resourcePath = "assets/skyhanni/shrepo.tar.gz"
    this.outputDirectory.set(layout.buildDirectory.dir("downloadedRepo"))
}

val includeBackupNeuRepo = tasks.register<DownloadBackupRepo>("includeBackupNeuRepo") {
    description = "Download the NEU repo archive, bundled as the backup repo"
    this.user = "NotEnoughUpdates"
    this.repo = "NotEnoughUpdates-Repo"
    this.branch = "master"
    this.resourcePath = "assets/skyhanni/neurepo.tar.gz"
    this.outputDirectory.set(layout.buildDirectory.dir("downloadedNeuRepo"))
}

val publishToModrinth = tasks.register<PublishToModrinth>("publishToModrinth") {
    description = "Publish the mod to Modrinth"
}

tasks.named<JavaExec>("runClient") {
    this.javaLauncher.set(javaToolchains.launcherFor(java.toolchain))
}

@Suppress("UnstableApiUsage")
abstract class ArgFileClientProductionRunTask : ClientProductionRunTask() {
    override fun configureClasspath(exec: ExecSpec) {
        val argFile = temporaryDir.resolve("classpath.args")
        val classpath = streamClasspath().toList().joinToString(File.pathSeparator) { it.absolutePath }
        argFile.writeText("-cp \"${classpath.replace("\\", "\\\\")}\"")
        exec.args("@${argFile.absolutePath}")
    }
}

@Suppress("UnstableApiUsage")
tasks.register<ArgFileClientProductionRunTask>("prodClient") {
    description = "Interactive Minecraft client"
    notCompatibleWithConfigurationCache("Interactive client launches must start a new process every time.")
    outputs.upToDateWhen { false }
    runDir = file("run")
    mods.setFrom(tasks.shadowJar, configurations.named("productionRuntimeMods"))
}

if (target == primaryTarget) {
    tasks.register("checkPrDescription", ChangelogVerification::class) {
        description = "Check PR title + body against SH changelog format"
        this.prTitle = System.getenv("PR_TITLE") ?: project.findProperty("prTitle") as? String ?: ""
        this.prBody = System.getenv("PR_BODY") ?: project.findProperty("prBody") as? String ?: ""
        this.outputDirectory.set(
            layout.buildDirectory.dir("changelog-verification")
        )
    }
}

dependencies {
    val versionName = target.minecraftVersion.versionNameOverride ?: target.minecraftVersion.versionName
    minecraft("com.mojang:minecraft:$versionName")

    compileOnly(libs.jbAnnotations)
    ksp(buildSrcJar)
    buildProgressPlugin(buildSrcJar)
    buildProgressJavacPlugin(libs.kotlin.stdlib)

    ksp(libs.autoservice.ksp)
    implementation(libs.autoservice.annotations)

    target.fabricLoaderVersion.let {
        implementation(it)
        "productionRuntimeMods"(it)
        mixinTestRuntime("net.fabricmc:fabric-loader-junit:${it.substringAfterLast(':')}")
    }
    target.fabricApiVersion.let {
        implementation(it)
        "productionRuntimeMods"(it)
    }
    implementation(libs.fabricLanguageKotlin)
    "productionRuntimeMods"(libs.fabricLanguageKotlin)

    implementation("maven.modrinth:modmenu:${target.modMenuVersion}")

    runtimeOnly(libs.devauth)
    "productionRuntimeMods"(libs.devauth)

    val moulconfigVersion = target.minecraftVersion.moulconfigMinecraftVersionOverride ?: target.minecraftVersion.versionName
    shadowImpl("org.notenoughupdates.moulconfig:modern-$moulconfigVersion:${libs.versions.moulconfig.get()}") {
        exclude("org.jetbrains.kotlin")
        exclude("org.jetbrains.kotlinx")
    }
    "minecraftTestClientRuntimeLibraries"(
        "org.notenoughupdates.moulconfig:modern-$moulconfigVersion:${libs.versions.moulconfig.get()}"
    )

    shadowImpl(libs.libautoupdate) {
        exclude(module = "gson")
    }
    "minecraftTestClientRuntimeLibraries"(libs.libautoupdate)

    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
    testImplementation(libs.mockk)
    testImplementation(libs.mockk.agent)

    implementation(target.hypixelModApiVersion)
    runtimeOnly(target.hypixelModApiFabricVersion)
    "productionRuntimeMods"(target.hypixelModApiFabricVersion)

    val reiVersion = target.reiVersion
    if (reiVersion != null) {
        val reiApi = "me.shedaniel:RoughlyEnoughItems-api:$reiVersion"
        compileOnly(reiApi) { isTransitive = false }
        "minecraftTestClientRuntimeLibraries"(reiApi) {
            isTransitive = false
        }
        compileOnly(libs.basicMath)
        "minecraftTestClientRuntimeLibraries"(libs.basicMath)
    }

    // getting clock offset
    shadowImpl(libs.commons.net)
    "minecraftTestClientRuntimeLibraries"(libs.commons.net)

    // Calculator
    shadowImpl(libs.keval) {
        exclude(group = "org.jetbrains.kotlin")
    }
    "minecraftTestClientRuntimeLibraries"(libs.keval)

    detektPlugins(libs.detektrules.neu)
    detektPlugins(project(":detekt"))
    detektPlugins(libs.detektrules.ktlint)

    shadowImpl(libs.httpclient)
    "minecraftTestClientRuntimeLibraries"(libs.httpclient)

    target.renderChestVersion?.let {
        includeImplementation("net.azureaaron:render-chest:$it")
        "productionRuntimeMods"("net.azureaaron:render-chest:$it")
        "minecraftTestClientRuntimeLibraries"("net.azureaaron:render-chest:$it") {
            isTransitive = false
        }
    }
}

/**
 * Includes [dep] as jar-in-jar (puts the .jar into `skyhanni.jar/META-INF/jars`).
 * Use this when you intentionally want to deduplicate a dependency between mods;
 * prefer `shadowImpl` if it's local to us and shouldn't interfere with other mods.
 *
 * A configuration block is intentionally not provided, as it is not possible to
 * exclude something from a nested jar without a manual repackage step.
 */
fun DependencyHandler.includeImplementation(dep: Any) {
    include(dep)
    implementation(dep)
}

afterEvaluate {
    loom.runs.named("client") {
        programArguments.addAll("--quickPlayMultiplayer", "hypixel.net")
    }

    ksp {
        arg("skyhanni.modver", version.toString())
        arg("skyhanni.mcver", target.minecraftVersion.versionName)
        arg("skyhanni.buildpaths", project.file("buildpaths-excluded.txt").absolutePath)
        arg("skyhanni.cachedir", layout.buildDirectory.get().asFile.absolutePath)
        arg(KspProgressProbe.REPORT_FILE_OPTION, buildProgressDirectory.resolve("kspKotlin.txt").absolutePath)
        arg(KspProgressProbe.PROCESSOR_COUNT_OPTION, kspProcessorCount.toString())
    }
}

tasks.withType<KspAATask> {
    dependsOn(virtualEnums)
    kspClasspath.from(layout.buildDirectory.file("ksp-loader-${target.minecraftVersion.versionName}"))
    BuildProgress.watch(
        this,
        buildProgressDirectory.resolve("$name.txt"),
        buildProgressService,
        objects,
        buildProgressTimings,
    )
}

tasks.withType<Test> {
    useJUnitPlatform()
    testLogging {
        showStackTraces = true
        exceptionFormat = TestExceptionFormat.FULL
    }
    javaLauncher.set(javaToolchains.launcherFor(java.toolchain))
    workingDir(file(runDirectory))
    systemProperty("junit.jupiter.extensions.autodetection.enabled", "true")
    systemProperty("joml.nounsafe", "true")
    systemProperty("net.bytebuddy.safe", "true")
    jvmArgs(
        "--add-opens", "java.base/java.lang=ALL-UNNAMED",
        "--add-opens", "java.base/java.util=ALL-UNNAMED",
        "-XX:+EnableDynamicAgentLoading",
        // Fixes the "bootstrap class append" warnings post J-25
        "-Xshare:off",
        // Tests start NPE-ing without this on Java 25
        "-Dnet.bytebuddy.experimental=true",
    )
}

val mixinTest = tasks.register<Test>("mixinTest") {
    description = "Audits mixin application under Fabric Loader."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().output + sourceSets.main.get().output + mixinTestRuntime
    filter {
        includeTestsMatching("at.hannibal2.skyhanni.test.MixinTest")
    }
}

tasks.test {
    dependsOn(mixinTest)
    exclude("at/hannibal2/skyhanni/test/MixinTest.class")
    exclude("at/hannibal2/skyhanni/test/RepoPatternDumpTest.class")
}

kotlin {
    coreKotlinLibrariesVersion = libs.versions.fabricLanguageKotlin.map { it.substringAfter("+kotlin.") }
    sourceSets.all {
        languageSettings {
            languageVersion = "2.5"
        }
    }
}

// Tasks:
tasks.processResources {
    from(includeBackupRepo)
    from(includeBackupNeuRepo)
    val fabLoaderVersion = target.fabricLoaderVersion.split(":").last()
    val fapiVersion = target.fabricApiVersion.split(":").last()
    val fabLangKotlinVersion = target.fabricLanguageKotlinVersion.split(":").last()
    val hypixelModApiVersion = target.hypixelModApiFabricVersion.split(":").last()
    val minecraftVersion = target.minecraftVersion.fabricModJsonVersion
    val renderChestVersion = target.renderChestVersion ?: ""
    val props = buildMap {
        put("version", version)
        put("minecraft", minecraftVersion)
        put("fapi", fapiVersion)
        put("fabloader", fabLoaderVersion)
        put("fablangkotlin", fabLangKotlinVersion)
        put("hypixelmodapi", hypixelModApiVersion)
        put("renderchest", renderChestVersion)
    }

    props.forEach(inputs::property)

    filesMatching("fabric.mod.json") {
        expand(props)
    }
}

if (target == primaryTarget) {
    tasks.register<Test>("generateRepoPatterns") {
        description = "Dumps RepoPatterns to build/regexes/constants.json without launching a client"
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        val outputFile = layout.buildDirectory.file("regexes/constants.json")
        outputs.file(outputFile)
        val gitHash = providers.exec { commandLine("git", "rev-parse", "--short", "HEAD") }.standardOutput.asText.map(String::trim)
        inputs.property("gitHash", gitHash)
        doFirst { (this as Test).systemProperty("skyhanni.regexDump.label", gitHash.get()) }
        systemProperty("skyhanni.regexDump.file", outputFile.get().asFile.absolutePath)
        filter {
            includeTestsMatching("at.hannibal2.skyhanni.test.RepoPatternDumpTest")
        }
    }
}

fun excludeBuildPaths(buildPathsFile: File, sourceSet: Provider<SourceSet>) {
    if (buildPathsFile.exists()) {
        sourceSet.get().apply {
            val buildPaths = buildPathsFile.readText().lineSequence()
                .map { it.substringBefore("#").trim().replace(Regex("\\.(?!kt|java|\\()"), "/") }
                .filter { it.isNotBlank() }
                .toSet()
            kotlin.exclude(buildPaths)
            java.exclude(buildPaths)
        }
    }
}
excludeBuildPaths(file("buildpaths-excluded.txt"), sourceSets.main)
excludeBuildPaths(file("buildpaths-excluded.txt"), sourceSets.test)

tasks.withType<KotlinCompile> {
    dependsOn(virtualEnums)
    val reportFile = buildProgressDirectory.resolve("$name.txt")
    val reportFileOption = InternalSubpluginOption(BuildProgress.KOTLIN_REPORT_FILE_OPTION, reportFile.absolutePath)
    pluginClasspath.from(buildProgressPlugin)
    pluginOptions.add(CompilerPluginConfig().apply { addPluginArgument(BuildProgress.KOTLIN_PLUGIN_ID, reportFileOption) })
    BuildProgress.watch(this, reportFile, buildProgressService, objects, buildProgressTimings)
    compilerOptions {
        val jvmTargetStr = target.minecraftVersion.formattedKotlinJvmTarget
        jvmTarget.set(JvmTarget.fromTarget(jvmTargetStr))
        allWarningsAsErrors = true
        optIn.addAll(
            "kotlin.concurrent.atomics.ExperimentalAtomicApi",
            "kotlin.io.path.ExperimentalPathApi",
            "kotlin.time.ExperimentalTime"
        )
        freeCompilerArgs.addAll(
            "-Xbackend-threads=0",
            // This is so that workflows logs look cleaner, IntelliJ shows the warnings in the IDE anyway
            "-Xwarning-level=DEPRECATION:disabled",
            "-Xcontext-sensitive-resolution",
            "-Xname-based-destructuring=complete"
        )
    }
}

if (target == primaryTarget) {
    tasks.register<KotlinAotCache>("kotlinAotCache") {
        description = "Record the Java startup cache for the Kotlin daemon"
        val compileKotlin = tasks.compileKotlin.get()
        val options = compileKotlin.compilerOptions
        daemonClasspath.from(configurations.named("kotlinBuildToolsApiClasspath"))
        daemonArguments.addAll(providers.gradleProperty("kotlin.daemon.jvmargs").map { it.split(" ") })
        daemonArguments.add("--add-exports=java.base/sun.nio.ch=ALL-UNNAMED")
        javaVersion = providers.systemProperty("java.runtime.version")
        javaHome = providers.systemProperty("java.home")
        compilerArguments.addAll("-no-stdlib", "-no-reflect", "-jvm-target")
        compilerArguments.add(options.jvmTarget.map { it.target })
        compilerArguments.addAll(options.optIn.map { markers -> markers.map { "-opt-in=$it" } })
        compilerArguments.addAll(options.freeCompilerArgs)
        libraries.from(compileKotlin.libraries)
        sources.from(compileKotlin.sources, compileKotlin.javaSources)
        cacheFile = rootProject.layout.projectDirectory.file(".gradle/kotlin-daemon.aot")
        dependsOn(libraries, sources)
    }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    val reportFile = buildProgressDirectory.resolve("$name.txt")
    options.annotationProcessorPath = (options.annotationProcessorPath ?: files()) + buildProgressJavacPlugin
    options.compilerArgumentProviders.add(JavacProgressArgument(reportFile))
    BuildProgress.watch(this, reportFile, buildProgressService, objects, buildProgressTimings)
}

tasks.withType<GradleJar> {
    archiveBaseName.set("SkyHanni")
    archiveVersion.set("$version-mc${target.minecraftVersion.versionName}")
}

tasks.shadowJar {
    destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
    archiveClassifier.set("")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    filesMatching("META-INF/services/**") {
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
    }
    configurations = buildList {
        add(shadowImpl)
        add(shadowOnly)
    }
    exclude("META-INF/versions/**")
    exclude("META-INF/*.kotlin_module")
    mergeServiceFiles()
    relocate("io.github.notenoughupdates.moulconfig", "at.hannibal2.skyhanni.deps.moulconfig")
    relocate("moe.nea.libautoupdate", "at.hannibal2.skyhanni.deps.libautoupdate")
    relocate("com.notkamui.keval", "at.hannibal2.skyhanni.deps.keval")

    val nestedJars = files(tasks.named("processIncludeJars")).asFileTree
    from(nestedJars) {
        into("META-INF/jars")
    }
    filesMatching("fabric.mod.json") {
        filter<NestedJarsFilter>("nestedJars" to nestedJars.files)
    }
}
tasks.jar {
    archiveClassifier.set("nodeps")
    destinationDirectory.set(layout.buildDirectory.dir("badjars"))
    // Tests still run this task. This drops Loom's ManifestModificationAction and NestJarsAction, which rewrite the finished jar
    actions = actions.take(1)
}

tasks.assemble.get().setDependsOn(listOf(tasks.shadowJar))

val sourcesJar = tasks.register<Jar>("sourcesJar") {
    description = "Assemble main source set into a jar, for Maven publication"
    destinationDirectory.set(layout.buildDirectory.dir("badjars"))
    archiveClassifier.set("src")
    from(sourceSets.main.get().allSource)
}

publishing.publications {
    create<MavenPublication>("maven") {
        artifact(tasks.shadowJar)
        artifact(sourcesJar) { classifier = "sources" }
        pom {
            name.set("SkyHanni")
            licenses {
                license {
                    name.set("GNU Lesser General Public License")
                    url.set("https://github.com/SkyHanniStudios/SkyHanni/blob/HEAD/LICENSE")
                }
            }
            developers {
                developer { name.set("hannibal2") }
                developer { name.set("The SkyHanni contributors") }
            }
        }
    }
}

detekt {
    buildUponDefaultConfig = true
    if (!providers.gradleProperty("detekt.analysisSessions").isPresent) {
        val runtime = Runtime.getRuntime()
        val heapMegabytes = runtime.maxMemory() / (1024 * 1024)
        analysisSessions = minOf(runtime.availableProcessors() / 2L, heapMegabytes / 1536).toInt().coerceAtLeast(1)
    }
    config.setFrom(rootProject.layout.projectDirectory.file("detekt/detekt.yml"))
    baseline = file(rootProject.layout.projectDirectory.file("detekt/baseline-main.xml"))
    source.setFrom(
        project.sourceSets.named("main").map {
            it.allSource.matching {
                exclude { elem -> elem.file.absolutePath.replace('\\', '/').contains("/build/generated/") }
            }
        }
    )
}

// Detekt is handled by a dedicated CI workflow; exclude it from the check/build lifecycle
// so it doesn't slow down normal builds. It still runs when invoked explicitly.
afterEvaluate {
    tasks.findByName("check")?.setDependsOn(
        tasks.getByName("check").dependsOn.filterNot { dep ->
            (dep is Task && dep.name.startsWith("detekt")) ||
                (dep is TaskProvider<*> && dep.name.startsWith("detekt"))
        }
    )
}

tasks.withType<Detekt>().configureEach {
    if (target != primaryTarget) {
        enabled = false
        setSource(files())
        libraries.setFrom()
        friendPaths.setFrom()
        return@configureEach
    }
    source = source.matching {
        exclude { it.file.absolutePath.replace('\\', '/').contains("/build/generated/") }
    }
    val skipDetekt = project.findProperty("skipDetekt") == "true"
    onlyIf { !skipDetekt }

    val detektBasePath = basePath.map(::File).getOrElse(rootProject.layout.projectDirectory.asFile)
    val reportFile = detektBasePath.resolve(BuildProgress.DIRECTORY).resolve(BuildProgress.DETEKT_REPORT_FILE_NAME)
    BuildProgress.watch(
        this,
        reportFile,
        buildProgressService,
        objects,
        buildProgressTimings,
        BuildProgress.DETEKT_FILE_PROPERTY,
        showMemory = true,
    )

    val isDetektMain = name == "detektMain"
    val outputFileName = if (isDetektMain) "main" else "detekt"
    val detektDir = rootProject.layout.buildDirectory.dir("reports/detekt").get().asFile.absolutePath
    reports {
        html.required.set(true)
        html.outputLocation.set(file("$detektDir/$outputFileName.html"))
        sarif.required.set(true)
        sarif.outputLocation.set(file("$detektDir/$outputFileName.sarif"))
    }
}

tasks.withType<DetektCreateBaselineTask>().configureEach {
    val isTargetVersion = target == primaryTarget
    jvmTarget = target.minecraftVersion.formattedJavaLanguageVersion
    outputs.cacheIf { false }
    onlyIf { isTargetVersion }

    val isMainBaseline = name == "detektBaselineMain"
    val outputFileName = if (isMainBaseline) "baseline-main" else "baseline"
    baseline.set(file(rootProject.layout.projectDirectory.file("detekt/$outputFileName.xml")))
}

tasks.withType<RemapSourcesJarTask>().configureEach {
    enabled = false
}

tasks.matching { it.name == "kspTestKotlin" || it.name == "kspTestJava" }.configureEach {
    enabled = false
}

apply(from = rootProject.file("gradle/source-change-guard.gradle.kts"))

tasks.matching { it.name.startsWith("stonecutterGenerate") || it.name == "ideaSyncTask" }.configureEach {
    dependsOn(virtualEnums)
}

tasks.withType<ValidateAccessWidenerTask>().configureEach {
    dependsOn("stonecutterGenerate")
}

tasks.withType<ProcessResources>().configureEach {
    // Taken From SkyOcean, this is a workaround since stonecutter does not work in shaders
    if (target == ProjectTarget.MODERN_26200) {
        filesMatching(listOf("**/*.fsh", "**/*.vsh")) {
            filter { if (it.startsWith("#include")) "#moj_import ${it.substringAfter(' ')}" else it }
        }
    }
}

repositories {
    mavenLocal()
    mavenCentral()
}
