package com.sensescan.scanner.document

/** One image entry to read, and the slide it sits on when the format says so. */
internal data class PlannedImage(val entryName: String, val slide: Int?)

/**
 * Decides which image entries of an OOXML or ODF package to read and in what order,
 * from the package's own bookkeeping parts. Pure string work over names and small XML
 * parts, so it needs no Android classes and nothing is ever extracted to disk.
 *
 * Order, per format:
 * - docx: order of first reference in `word/document.xml`, then any other the `word/media/` folder.
 * - pptx: by slide number from `ppt/slides/_rels/slideN.xml.rels`, in each slide's
 *   relationship order. Media no slide refers to (layouts, masters) is left out.
 * - xlsx: the `xl/media/` folder in natural file-name order.
 * - odt/ods: order of first `xlink:href` in `content.xml`, then any other the `Pictures/` folder.
 * - odp: by `draw:page` order in `content.xml`; images no page refers to are left out.
 */
internal object ArchiveImagePlan {

    /** Image formats `BitmapFactory` decodes; anything else is counted as skipped. */
    val supportedExtensions = setOf("png", "jpg", "jpeg", "gif", "bmp", "webp")

    /**
     * Entry names the reader will look at: no absolute paths, no `..` or `.` segments, no
     * backslashes or NULs. Entries are never written to disk, but names stay inert anyway.
     */
    fun isSafeName(name: String): Boolean {
        if (name.isEmpty() || name.startsWith("/") || name.contains('\\') || name.contains('\u0000')) return false
        return name.split('/').none { it == ".." || it == "." }
    }

    fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    /**
     * @param names the safe entry names present in the package
     * @param readXml a bounded read of one XML part as text, or null if absent/oversized
     */
    fun plan(kind: DocumentKind, names: Set<String>, readXml: (String) -> String?): List<PlannedImage> =
        when (kind) {
            DocumentKind.Docx -> docx(names, readXml)
            DocumentKind.Pptx -> pptx(names, readXml)
            DocumentKind.Xlsx -> naturalSorted(names.filter { it.startsWith("xl/media/") }).map { PlannedImage(it, null) }
            DocumentKind.Odt, DocumentKind.Ods -> odfFlat(names, readXml)
            DocumentKind.Odp -> odp(names, readXml)
            DocumentKind.Pdf -> emptyList()
        }

    private fun docx(names: Set<String>, readXml: (String) -> String?): List<PlannedImage> {
        val rels = imageRelationships(readXml("word/_rels/document.xml.rels"), baseDir = "word/")
        val body = readXml("word/document.xml").orEmpty()
        val referenced = EMBED_REFERENCE.findAll(body)
            .mapNotNull { rels[it.groupValues[1]] }
            .filter { it in names }
            .distinct()
            .toList()
        return withLeftovers(referenced, names, "word/media/")
    }

    private fun pptx(names: Set<String>, readXml: (String) -> String?): List<PlannedImage> {
        val slideRels = names
            .mapNotNull { name -> SLIDE_RELS.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()?.let { it to name } }
            .sortedBy { it.first }
        return slideRels.flatMap { (slide, relsName) ->
            imageRelationships(readXml(relsName), baseDir = "ppt/slides/").values
                .filter { it in names }
                .distinct()
                .map { PlannedImage(it, slide) }
        }
    }

    private fun odfFlat(names: Set<String>, readXml: (String) -> String?): List<PlannedImage> {
        val referenced = hrefs(readXml("content.xml").orEmpty()).filter { it in names }.distinct().toList()
        return withLeftovers(referenced, names, "Pictures/")
    }

    private fun odp(names: Set<String>, readXml: (String) -> String?): List<PlannedImage> {
        val pages = ODF_PAGE.split(readXml("content.xml").orEmpty()).drop(1)
        return pages.flatMapIndexed { index, page ->
            hrefs(page).filter { it in names }.distinct().map { PlannedImage(it, index + 1) }.toList()
        }
    }

    private fun withLeftovers(referenced: List<String>, names: Set<String>, folder: String): List<PlannedImage> {
        val rest = naturalSorted(names.filter { it.startsWith(folder) && it !in referenced })
        return (referenced + rest).map { PlannedImage(it, null) }
    }

    /** `Id` to resolved target for the image relationships in [xml]; targets leaving the package are dropped. */
    private fun imageRelationships(xml: String?, baseDir: String): Map<String, String> {
        if (xml == null) return emptyMap()
        val result = LinkedHashMap<String, String>()
        RELATIONSHIP.findAll(xml).forEach { tag ->
            val text = tag.value
            val type = attribute(text, "Type") ?: return@forEach
            if (!type.endsWith("/image")) return@forEach
            if (attribute(text, "TargetMode").equals("External", ignoreCase = true)) return@forEach
            val id = attribute(text, "Id") ?: return@forEach
            val target = attribute(text, "Target") ?: return@forEach
            resolve(baseDir, target)?.let { result[id] = it }
        }
        return result
    }

    private fun hrefs(xml: String): Sequence<String> =
        HREF.findAll(xml).mapNotNull { resolve("", it.groupValues[1].removePrefix("./")) }

    private fun attribute(tag: String, name: String): String? =
        Regex("""\b$name="([^"]*)"""").find(tag)?.groupValues?.get(1)

    /** [target] relative to [baseDir] (or from the package root when it starts with `/`), normalised; null if it climbs out. */
    internal fun resolve(baseDir: String, target: String): String? {
        val combined = if (target.startsWith("/")) target.drop(1) else baseDir + target
        val stack = ArrayDeque<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (stack.isEmpty()) return null else stack.removeLast()
                else -> stack.addLast(segment)
            }
        }
        return stack.joinToString("/").ifEmpty { null }
    }

    /** File names ordered so `image2` comes before `image10`. */
    internal fun naturalSorted(names: List<String>): List<String> = names.sortedWith(NATURAL)

    private val NATURAL = Comparator<String> { a, b -> compareNatural(a, b) }

    private fun compareNatural(a: String, b: String): Int {
        val left = CHUNKS.findAll(a).map { it.value }.toList()
        val right = CHUNKS.findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(left.size, right.size)) {
            val x = left[i]
            val y = right[i]
            val byValue = if (x[0].isDigit() && y[0].isDigit()) compareDigits(x.trimStart('0'), y.trimStart('0')) else 0
            val order = if (byValue != 0) byValue else x.compareTo(y)
            if (order != 0) return order
        }
        return left.size.compareTo(right.size)
    }

    /** Compares two digit strings without parsing them, so a huge run of digits cannot overflow. */
    private fun compareDigits(a: String, b: String): Int = if (a.length != b.length) a.length.compareTo(b.length) else a.compareTo(b)

    private val CHUNKS = Regex("""\d+|\D+""")
    private val EMBED_REFERENCE = Regex("""r:(?:embed|id)="([^"]+)"""")
    private val SLIDE_RELS = Regex("""ppt/slides/_rels/slide(\d+)\.xml\.rels""")
    private val RELATIONSHIP = Regex("""<Relationship\b[^>]*>""")
    private val HREF = Regex("""xlink:href="([^"]+)"""")
    private val ODF_PAGE = Regex("""<draw:page(?=[\s>])""")
}
