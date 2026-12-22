package com.readalarm.readalarm

import com.readalarm.readalarm.services.BookExtractor
import com.readalarm.readalarm.services.BookImportException
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BookExtractorTest {
    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, text) in files) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private val container = "META-INF/container.xml" to """<?xml version="1.0"?>
        <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
          <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
        </container>"""

    private val opf = "OEBPS/content.opf" to """<?xml version="1.0"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>The Test Book</dc:title><dc:creator>A. Writer</dc:creator>
          </metadata>
          <manifest>
            <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
            <item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
            <item id="c2" href="text/ch%202.xhtml" media-type="application/xhtml+xml"/>
          </manifest>
          <spine><itemref idref="c1"/><itemref idref="c2"/></spine>
        </package>"""

    private val nav = "OEBPS/nav.xhtml" to """<html><body><nav epub:type="toc"><ol>
        <li><a href="text/ch1.xhtml">Chapter One</a></li>
        <li><a href="text/ch%202.xhtml#start">Chapter Two</a></li></ol></nav></body></html>"""

    @Test
    fun epub() {
        val bytes = zip(
            container, opf, nav,
            "OEBPS/text/ch1.xhtml" to "<html><body><h1>Heading</h1><p>First sentence. Second one!</p><script>x()</script></body></html>",
            "OEBPS/text/ch 2.xhtml" to "<html><body><p>Third <b>bold</b> sentence</p></body></html>",
        )
        val book = BookExtractor.epub(bytes)
        assertEquals("The Test Book", book.title)
        assertEquals("A. Writer", book.author)
        assertEquals(listOf("Heading.", "First sentence.", "Second one!", "Third bold sentence."), book.text.sentences)
        assertEquals(listOf("Chapter One" to 0, "Chapter Two" to 3), book.text.chapters.map { it.title to it.start })
    }

    @Test
    fun drmIsRefused() {
        val bytes = zip(
            container, opf,
            "META-INF/encryption.xml" to """<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                <EncryptedData xmlns="http://www.w3.org/2001/04/xmlenc#"><EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes128-cbc"/></EncryptedData></encryption>""",
        )
        try {
            BookExtractor.epub(bytes)
            throw AssertionError("expected a refusal")
        } catch (e: BookImportException) {
            assertTrue(e.message!!.contains("DRM"))
        }
    }

    @Test
    fun notAZip() {
        try {
            BookExtractor.epub("hello".toByteArray())
            throw AssertionError("expected a refusal")
        } catch (e: BookImportException) {
            assertTrue(e.message!!.contains("could not be opened"))
        }
    }

    @Test
    fun pdfLines() {
        assertEquals("A hyphenated word and a wrapped line.", BookExtractor.joinPdfLines("A hyphen-\nated word and a\nwrapped line."))
    }

    @Test
    fun htmlBlocksEndSentences() {
        val text = BookExtractor.htmlText(Jsoup.parse("<body><h2>Title</h2><p>Body text</p><p>Ends here?</p></body>").body())
        assertEquals(listOf("Title.", "Body text.", "Ends here?"), com.readalarm.readalarm.model.splitSentences(text))
    }
}
