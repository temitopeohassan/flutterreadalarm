package com.readalarm.readalarm.services

import android.content.Context
import com.readalarm.readalarm.model.BookText
import com.readalarm.readalarm.model.ChapterMark
import com.readalarm.readalarm.model.splitSentences
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream

/** The result of extracting a PDF or EPUB. Title is empty without metadata. */
class ExtractedBook(val title: String, val author: String, val text: BookText)

/** A file that can't be turned into readable text; [message] is shown as is. */
class BookImportException(message: String) : Exception(message)

private fun noText() = BookImportException(
    "This file has no readable text. Scanned PDFs (pictures of pages) can't be read aloud.",
)

/** Extracts [bytes] as "PDF" or "EPUB". Runs in the background. */
object BookExtractor {
    fun extract(context: Context, bytes: ByteArray, format: String, onProgress: (Float) -> Unit = {}): ExtractedBook {
        val book = when (format) {
            "PDF" -> pdf(context, bytes, onProgress)
            "EPUB" -> epub(bytes, onProgress)
            else -> throw BookImportException("Unsupported file type: $format")
        }
        if (book.text.sentences.isEmpty()) throw noText()
        return book
    }

    // ---- PDF ---------------------------------------------------------------

    private fun pdf(context: Context, bytes: ByteArray, onProgress: (Float) -> Unit): ExtractedBook {
        PDFBoxResourceLoader.init(context.applicationContext)
        val doc = try {
            PDDocument.load(bytes)
        } catch (e: InvalidPasswordException) {
            throw BookImportException("This PDF is password-protected. Remove the password and try again.")
        } catch (e: Exception) {
            val m = e.message.orEmpty().lowercase()
            if ("password" in m || "encrypt" in m) {
                throw BookImportException("This PDF is password-protected. Remove the password and try again.")
            }
            throw BookImportException("This PDF could not be opened.")
        }
        doc.use {
            val stripper = PDFTextStripper()
            val pageCount = doc.numberOfPages
            val sentences = ArrayList<String>()
            val pageStarts = ArrayList<Int>()
            for (i in 1..pageCount) {
                pageStarts += sentences.size
                val text = try {
                    stripper.startPage = i
                    stripper.endPage = i
                    stripper.getText(doc)
                } catch (e: Exception) {
                    ""
                }
                sentences += splitSentences(joinPdfLines(text))
                onProgress(i.toFloat() / pageCount)
            }
            val outline = pdfOutline(doc, pageStarts)
            val info = doc.documentInformation
            return ExtractedBook(
                title = info?.title?.trim().orEmpty(),
                author = info?.author?.trim().orEmpty(),
                text = BookText(
                    sentences,
                    outline.ifEmpty { pageStarts.mapIndexed { i, s -> ChapterMark("Page ${i + 1}", s) } },
                ),
            )
        }
    }

    /** Undoes line-end hyphenation and joins wrapped lines. */
    fun joinPdfLines(text: String): String =
        text.replace(Regex("(\\w)-\\r?\\n(\\w)"), "$1$2").replace(Regex("\\r?\\n"), " ")

    /** Top-level PDF bookmarks mapped to sentence indexes. */
    private fun pdfOutline(doc: PDDocument, pageStarts: List<Int>): List<ChapterMark> = try {
        val marks = ArrayList<ChapterMark>()
        var item = doc.documentCatalog.documentOutline?.firstChild
        while (item != null) {
            val page = item.findDestinationPage(doc)
                ?: (item.destination as? PDPageDestination)?.page
            val index = page?.let { doc.pages.indexOf(it) } ?: -1
            val title = item.title?.trim().orEmpty()
            if (index in pageStarts.indices && title.isNotEmpty()) marks += ChapterMark(title, pageStarts[index])
            item = item.nextSibling
        }
        marks.sortedBy { it.start }
    } catch (e: Exception) {
        emptyList()
    }

    // ---- EPUB --------------------------------------------------------------

    private class Item(val path: String, val type: String, val props: String)

    internal fun epub(bytes: ByteArray, onProgress: (Float) -> Unit = {}): ExtractedBook {
        val files = HashMap<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (!e.isDirectory) files[e.name] = zip.readBytes()
                }
            }
        } catch (e: Exception) {
            throw BookImportException("This EPUB could not be opened.")
        }
        if (files.isEmpty()) throw BookImportException("This EPUB could not be opened.")
        fun readText(path: String): String? = files[path]?.toString(Charsets.UTF_8)

        if (isDrmProtected(readText("META-INF/encryption.xml"))) {
            throw BookImportException("This EPUB is copy-protected (DRM) and can't be read aloud.")
        }
        val container = readText("META-INF/container.xml")
            ?: throw BookImportException("This EPUB is missing its contents list.")
        val opfPath = xml(container).getElementsByTag("rootfile").firstOrNull()?.attr("full-path")?.ifEmpty { null }
        val opfText = opfPath?.let(::readText)
        if (opfPath == null || opfText == null) throw BookImportException("This EPUB is missing its contents list.")
        val opf = xml(opfText)
        val baseDir = opfPath.substringBeforeLast('/', "")

        val manifest = LinkedHashMap<String, Item>()
        for (item in opf.getElementsByTag("item")) {
            val id = item.attr("id"); val href = item.attr("href")
            if (id.isEmpty() || href.isEmpty()) continue
            manifest[id] = Item(resolve(baseDir, href.substringBefore('#')), item.attr("media-type"), item.attr("properties"))
        }
        val spine = opf.getElementsByTag("spine").firstOrNull()
        val order = spine?.getElementsByTag("itemref").orEmpty()
            .filter { it.attr("linear") != "no" }
            .map { it.attr("idref") }
            .filter { it in manifest }
        val toc = tocTitles(::readText, manifest, spine?.attr("toc"))

        val sentences = ArrayList<String>()
        val chapters = ArrayList<ChapterMark>()
        order.forEachIndexed { i, id ->
            val item = manifest.getValue(id)
            val source = readText(item.path)
            onProgress((i + 1).toFloat() / order.size)
            if (source == null) return@forEachIndexed
            val doc = Jsoup.parse(source)
            val chapterSentences = splitSentences(htmlText(doc.body()))
            if (chapterSentences.isEmpty()) return@forEachIndexed
            val title = toc[item.path] ?: firstHeading(doc)
            if (!title.isNullOrEmpty()) chapters += ChapterMark(title, sentences.size)
            sentences += chapterSentences
        }

        fun meta(name: String) = opf.getElementsByTag("dc:$name").firstOrNull()?.text()?.trim()
            ?: opf.getElementsByTag(name).firstOrNull()?.text()?.trim() ?: ""
        return ExtractedBook(meta("title"), meta("creator"), BookText(sentences, chapters))
    }

    private fun xml(text: String) = Jsoup.parse(text, "", Parser.xmlParser())

    private fun decode(s: String) = try {
        URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    } catch (e: Exception) {
        s
    }

    /** [href] relative to [dir], normalised ("a/../b" → "b"). */
    private fun resolve(dir: String, href: String): String {
        val parts = ArrayList<String>()
        for (p in (if (dir.isEmpty() || dir == ".") "" else "$dir/").plus(decode(href)).split('/')) {
            when (p) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts += p
            }
        }
        return parts.joinToString("/")
    }

    private fun isDrmProtected(encryptionXml: String?): Boolean {
        if (encryptionXml == null) return false
        // Font obfuscation also lives in encryption.xml and is harmless.
        val doc = xml(encryptionXml)
        val methods = doc.select("*").filter { it.tagName().substringAfter(':') == "EncryptionMethod" }
        return methods.any { "obfuscation" !in it.attr("Algorithm") }
    }

    private val spaces = Regex("\\s+")

    /** Chapter titles keyed by content path, from the nav document or NCX. */
    private fun tocTitles(readText: (String) -> String?, manifest: Map<String, Item>, ncxId: String?): Map<String, String> {
        val titles = HashMap<String, String>()
        fun add(fromPath: String, href: String?, title: String) {
            if (href.isNullOrEmpty() || title.isBlank()) return
            val path = resolve(fromPath.substringBeforeLast('/', ""), href.substringBefore('#'))
            titles.putIfAbsent(path, title.trim().replace(spaces, " "))
        }
        try {
            val nav = manifest.values.firstOrNull { "nav" in it.props }
            val navText = nav?.let { readText(it.path) }
            if (nav != null && navText != null) {
                val doc = Jsoup.parse(navText)
                val navs = doc.getElementsByTag("nav")
                val toc = navs.firstOrNull { (it.attr("epub:type") + it.attr("type")).contains("toc") } ?: navs.firstOrNull()
                toc?.getElementsByTag("a")?.forEach { add(nav.path, it.attr("href"), it.text()) }
            }
            val ncx = manifest[ncxId] ?: manifest.values.firstOrNull { it.type == "application/x-dtbncx+xml" }
            val ncxText = ncx?.let { readText(it.path) }
            if (ncx != null && ncxText != null) {
                for (point in xml(ncxText).getElementsByTag("navPoint")) {
                    val label = point.getElementsByTag("navLabel").firstOrNull()?.text().orEmpty()
                    val src = point.getElementsByTag("content").firstOrNull()?.attr("src")
                    add(ncx.path, src, label)
                }
            }
        } catch (_: Exception) {
            // A broken table of contents only costs chapter names.
        }
        return titles
    }

    private fun firstHeading(doc: org.jsoup.nodes.Document): String? {
        for (tag in listOf("h1", "h2", "h3", "title")) {
            val text = doc.getElementsByTag(tag).firstOrNull()?.text()?.trim()?.replace(spaces, " ")
            if (!text.isNullOrEmpty() && text.length < 120) return text
        }
        return null
    }

    private val blockTags = setOf(
        "address", "article", "aside", "blockquote", "br", "dd", "div", "dl", "dt", "figcaption", "figure",
        "footer", "h1", "h2", "h3", "h4", "h5", "h6", "header", "hr", "li", "main", "nav", "ol", "p", "pre",
        "section", "table", "td", "th", "tr", "ul",
    )
    private val skipTags = setOf("script", "style", "head", "svg", "math", "rt", "rp")

    /** Visible text, with block elements ending in sentence breaks. */
    fun htmlText(root: Element?): String {
        if (root == null) return ""
        val out = StringBuilder()
        fun walk(node: Node) {
            when (node) {
                is TextNode -> out.append(node.wholeText)
                is Element -> {
                    val tag = node.tagName().lowercase()
                    if (tag in skipTags) return
                    val block = tag in blockTags
                    if (block) out.append('\n')
                    node.childNodes().forEach(::walk)
                    if (block) endBlock(out)
                }
            }
        }
        walk(root)
        return out.toString()
    }

    /** Ends a block with a full stop (unless it ends in punctuation). */
    private fun endBlock(out: StringBuilder) {
        var i = out.length - 1
        while (i >= 0 && out[i].isWhitespace()) i--
        if (i < 0) return
        if (out[i] !in ".!?…:;\"”’)") out.append('.')
        out.append('\n')
    }
}
