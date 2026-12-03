package skyhannibuildsystem

import com.google.gson.Gson
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * HTML report of per file package references. [layers] lists top level segments from lowest to highest, comma separated.
 */
abstract class PackageGraphReport : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val graphFile: RegularFileProperty

    @get:Input
    abstract val rootPackage: Property<String>

    @get:Input
    abstract val layers: ListProperty<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun report() {
        val layout = Layout(rootPackage.get(), layers.get())
        val files = graphFile.get().asFile.readLines().filter(String::isNotBlank).map(layout::parse).filter { layout.contains(it.packageName) }
        val ranked = Ranking(layout, files).packages
        val rank = ranked.withIndex().associate { it.value to it.index }
        val outDir = outputDirectory.get().asFile
        outDir.deleteRecursively()
        outDir.mkdirs()
        val template = PackageGraphReport::class.java.getResource(TEMPLATE)?.readText() ?: error("Missing $TEMPLATE")
        val html = outDir.resolve("index.html")
        html.writeText(template)
        val json = Gson().toJson(reportData(layout, files, ranked, rank))
        outDir.resolve(REPORT_FILE).writeText(json)
        outDir.resolve(REPORT_SCRIPT).writeText("$REPORT_SCRIPT_PREFIX$json;\n")

        logger.lifecycle("Report: ${html.toURI()}")
    }

    private fun reportData(layout: Layout, files: List<FileEntry>, ranked: List<String>, rank: Map<String, Int>): ReportData {
        val symbols = files.flatMap(FileEntry::references).distinct()
            .sortedWith(compareBy({ rank.getValue(it.packageName) }, Reference::symbol))
        val symbolIndex = symbols.withIndex().associate { it.value to it.index }
        val fileRows = files.map { file ->
            val pkg = rank.getValue(file.packageName)
            val references = file.references.distinct()
            val targets = file.packages.map(rank::getValue).sorted()
            FileJson(
                path = file.path,
                name = file.path.substringAfterLast('/'),
                pkg = pkg,
                nanos = file.nanos,
                lines = file.lines,
                refs = references.map(symbolIndex::getValue),
                upRefs = references.filter { rank.getValue(it.packageName) > pkg }.map(symbolIndex::getValue),
                targets = targets,
                ups = targets.count { it > pkg },
            )
        }
        val tree = PackageTree(ranked.map(layout::relative), fileRows)
        return ReportData(
            checkerNanos = files.sumOf(FileEntry::nanos),
            layers = layout.layerNames,
            nodes = tree.nodes,
            packages = ranked.mapIndexed { index, name ->
                PackageJson(layout.relative(name), layout.layer(name), tree.leafOf(index), tree.groupOf(index))
            },
            symbols = symbols.map { SymbolJson(rank.getValue(it.packageName), it.symbol) },
            files = fileRows,
        )
    }

    private class Layout(val root: String, layers: List<String>) {
        val layerNames = layers.map { it.split(',').map(String::trim).joinToString(", ") }
        private val layerOfSegment = layers.flatMapIndexed { index, entry -> entry.split(',').map { it.trim() to index } }.toMap()
        private val lastLayer = layers.size - 1

        fun parse(line: String): FileEntry {
            val fields = line.split('\t', limit = 5).let { it + List(5 - it.size) { "" } }
            val path = fields[0].replace('\\', '/').let { it.substringAfter("/main/java/", it) }
            val references = fields[4].split(',').filter(String::isNotBlank).map { Reference(it.substringBefore('#'), it.substringAfter('#', "")) }
            val own = references.filter { it.packageName != fields[1] }
            return FileEntry(path, fields[1], fields[2].toLongOrNull() ?: 0L, fields[3].toIntOrNull() ?: 0, own)
        }

        fun contains(pkg: String) = pkg == root || pkg.startsWith("$root.")

        fun relative(pkg: String) = pkg.removePrefix(root).removePrefix(".").ifEmpty { ROOT_LABEL }

        fun layer(pkg: String) = layerOfSegment[relative(pkg).substringBefore('.')] ?: lastLayer
    }

    /**
     * Orders packages so that references mostly point at earlier entries. Layers fix the order of top level segments,
     * every other set of sibling packages is ordered to minimize the files that reference a later sibling.
     */
    private class Ranking(private val layout: Layout, files: List<FileEntry>) {
        private val names = files.flatMap { it.packages + it.packageName }.toSet()
        private val references = files.map { it.packageName to it.packages }
        val packages = rank(layout.root)

        private fun rank(parent: String): List<String> {
            val keyOf = names.filter { it == parent || it.startsWith("$parent.") }.associateWith { key(parent, it) }
            val keys = keyOf.values.toSortedSet().toList()
            if (keys.size == 1) return if (keys.single() == parent) keys else rank(keys.single())
            val weights = HashMap<Pair<String, String>, Int>()
            for ((from, targets) in references) {
                val source = keyOf[from] ?: continue
                targets.mapNotNullTo(HashSet(), keyOf::get).minus(source).forEach { weights.merge(source to it, 1, Int::plus) }
            }
            val ordered = if (parent == layout.root) {
                keys.groupBy(layout::layer).toSortedMap().values.flatMap { order(it, weights) }
            } else {
                order(keys, weights)
            }
            return ordered.flatMap { if (it == parent) listOf(parent) else rank(it) }
        }

        private fun key(parent: String, pkg: String) = if (pkg == parent) parent else "$parent." + pkg.removePrefix("$parent.").substringBefore('.')

        private fun order(keys: List<String>, weights: Map<Pair<String, String>, Int>): List<String> {
            fun weight(from: String, to: String) = weights[from to to] ?: 0
            val remaining = keys.toMutableList()
            val low = mutableListOf<String>()
            val high = ArrayDeque<String>()
            while (remaining.isNotEmpty()) {
                val outbound = remaining.associateWith { key -> remaining.sumOf { weight(key, it) } }
                val inbound = remaining.associateWith { key -> remaining.sumOf { weight(it, key) } }
                val sink = remaining.firstOrNull { outbound.getValue(it) == 0 }
                val source = remaining.firstOrNull { inbound.getValue(it) == 0 }.takeIf { sink == null }
                val pick = sink ?: source ?: remaining.maxBy { inbound.getValue(it) - outbound.getValue(it) }
                if (pick == source) high.addFirst(pick) else low += pick
                remaining -= pick
            }
            val result = (low + high).toMutableList()
            var index = 0
            while (index < result.size - 1) {
                if (weight(result[index], result[index + 1]) > weight(result[index + 1], result[index])) {
                    result[index] = result[index + 1].also { result[index + 1] = result[index] }
                    index = maxOf(index - 1, 0)
                } else {
                    index++
                }
            }
            return result
        }
    }

    private class PackageTree(names: List<String>, files: List<FileJson>) {
        private val root = Node("all", "", null)
        private val leaves = HashMap<Int, Node>()
        val nodes: List<NodeJson>

        init {
            names.forEachIndexed { index, name -> name.split('.').fold(root) { node, part -> node.child(part) }.pkg = index }
            for (node in root.descendants().filter { it.pkg >= 0 && it.children.isNotEmpty() }) {
                val own = node.add(OWN_LABEL, node.full)
                own.pkg = node.pkg
                own.own = true
                node.pkg = -1
            }
            groupMinor(names, files)
            order(root)
            val ordered = mutableListOf<Node>()
            number(root, depth = -1, minor = false, ordered)
            for (file in files) {
                generateSequence(leaves.getValue(file.pkg)) { it.parent }.forEach { it.count(file) }
            }
            nodes = ordered.map { node ->
                NodeJson(
                    label = node.label,
                    full = node.full,
                    parent = node.parent?.index ?: -1,
                    children = node.children.map(Node::index),
                    pkg = node.pkg,
                    own = node.own,
                    minor = node.minor,
                    ord = node.ord,
                    depth = node.depth,
                    stat = StatJson(node.files, node.lines, node.nanos, node.small, node.up),
                )
            }
        }

        fun leafOf(pkg: Int) = leaves.getValue(pkg).index

        fun groupOf(pkg: Int) = generateSequence(leaves.getValue(pkg)) { it.parent }.first { it.depth == 0 }.full

        private fun groupMinor(names: List<String>, files: List<FileJson>) {
            fun top(pkg: Int) = names[pkg].substringBefore('.')
            val own = files.groupingBy { top(it.pkg) }.eachCount()
            val inbound = files.flatMap { file -> file.targets.mapTo(HashSet()) { top(it) } - top(file.pkg) }.groupingBy { it }.eachCount()
            val limit = maxOf(MINOR_MIN_FILES, files.size * MINOR_SHARE)
            val minor = root.children.filter { (own[it.label] ?: 0) <= limit && (inbound[it.label] ?: 0) <= limit }
            minor.forEach { it.minor = true }
            if (minor.size < 2) return
            val name = minor.joinToString(", ") { it.label }
            val merged = root.add(name, name)
            merged.minor = true
            root.children -= minor.toSet()
            merged.children += minor
            minor.forEach { it.parent = merged }
        }

        private fun order(node: Node) {
            if (node.children.isEmpty()) {
                node.ord = node.pkg
                return
            }
            node.children.forEach(::order)
            node.ord = node.children.minOf { it.ord }
            node.children.sortWith(compareBy<Node>({ it.minor }, { it.ord }))
        }

        private fun number(node: Node, depth: Int, minor: Boolean, out: MutableList<Node>) {
            node.index = out.size
            node.depth = depth
            node.minor = node.minor || minor
            out += node
            if (node.pkg >= 0) leaves[node.pkg] = node
            node.children.forEach { number(it, depth + 1, node.minor, out) }
        }
    }

    private class Node(val label: String, val full: String, var parent: Node?) {
        val children = mutableListOf<Node>()
        var pkg = -1
        var own = false
        var minor = false
        var ord = 0
        var depth = -1
        var index = 0
        var files = 0
        var lines = 0
        var nanos = 0L
        var small = 0
        var up = 0

        fun add(label: String, full: String) = Node(label, full, this).also { children += it }

        fun child(part: String) = children.firstOrNull { it.label == part } ?: add(part, if (full.isEmpty()) part else "$full.$part")

        fun descendants(): List<Node> = children.flatMap { listOf(it) + it.descendants() }

        fun count(file: FileJson) {
            files++
            lines += file.lines
            nanos += file.nanos
            if (file.lines in 1..SMALL_LINES) small++
            if (file.ups > 0) up++
        }
    }

    private data class Reference(val packageName: String, val symbol: String)

    private data class FileEntry(val path: String, val packageName: String, val nanos: Long, val lines: Int, val references: List<Reference>) {
        val packages = references.mapTo(HashSet()) { it.packageName }
    }

    private data class ReportData(
        val checkerNanos: Long,
        val layers: List<String>,
        val nodes: List<NodeJson>,
        val packages: List<PackageJson>,
        val symbols: List<SymbolJson>,
        val files: List<FileJson>,
    )

    private data class NodeJson(
        val label: String,
        val full: String,
        val parent: Int,
        val children: List<Int>,
        val pkg: Int,
        val own: Boolean,
        val minor: Boolean,
        val ord: Int,
        val depth: Int,
        val stat: StatJson,
    )

    private data class StatJson(val files: Int, val lines: Int, val nanos: Long, val small: Int, val up: Int)

    private data class PackageJson(val name: String, val layer: Int, val node: Int, val group: String)

    private data class SymbolJson(val pkg: Int, val name: String)

    private data class FileJson(
        val path: String,
        val name: String,
        val pkg: Int,
        val nanos: Long,
        val lines: Int,
        val refs: List<Int>,
        val upRefs: List<Int>,
        val targets: List<Int>,
        val ups: Int,
    )

    private companion object {
        const val TEMPLATE = "/skyhannibuildsystem/package-graph.html"
        const val REPORT_FILE = "report.json"
        const val REPORT_SCRIPT = "report.js"
        const val REPORT_SCRIPT_PREFIX = "window.PACKAGE_GRAPH_REPORT = "
        const val OWN_LABEL = "*.kt"
        const val SMALL_LINES = 20
        const val MINOR_MIN_FILES = 5.0
        const val MINOR_SHARE = 0.005
        const val ROOT_LABEL = "(root)"
    }
}
