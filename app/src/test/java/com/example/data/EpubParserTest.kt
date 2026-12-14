package com.example.data

import android.content.Context
import android.content.ContextWrapper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubParserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var testContext: Context
    private lateinit var tempDir: File

    private class MockEpubContext(private val baseDir: File) : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getFilesDir(): File = baseDir
        override fun getPackageName(): String = "com.example"
    }

    @Before
    fun setUp() {
        tempDir = tempFolder.newFolder("epub_test")
        testContext = MockEpubContext(tempDir)
    }

    /**
     * Case 1: "chapter_1", "chapter_2", "chapter_10" natural numeric sorting.
     */
    @Test
    fun testNaturalNumericOrderingVsAlphabetical() {
        val list = listOf("chapter_10.xhtml", "chapter_1.xhtml", "chapter_2.xhtml")
        val sorted = list.sortedWith { a, b -> EpubParser.naturalCompare(a, b) }
        assertEquals(
            "Natural comparator must place chapter_1 before chapter_2, and chapter_2 before chapter_10",
            listOf("chapter_1.xhtml", "chapter_2.xhtml", "chapter_10.xhtml"),
            sorted
        )

        // Additional edge cases: multi-digit chapters and alphanumeric chapters
        val complexList = listOf("ch20.html", "ch2.html", "ch10.html", "ch1.html")
        val complexSorted = complexList.sortedWith { a, b -> EpubParser.naturalCompare(a, b) }
        assertEquals("ch1.html", complexSorted[0])
        assertEquals("ch2.html", complexSorted[1])
        assertEquals("ch10.html", complexSorted[2])
        assertEquals("ch20.html", complexSorted[3])
    }

    /**
     * Case 2: Spine order different from ZIP entry order.
     * The OPF spine must be treated as authoritative, regardless of the order in which entries were added to the ZIP.
     */
    @Test
    fun testSpineOrderAuthoritativeOverZipEntryOrder() = runBlocking {
        val epubFile = File(tempDir, "spine_test.epub")
        createZip(epubFile) { zos ->
            // Container
            writeEntry(zos, "META-INF/container.xml", containerXml("OEBPS/content.opf"))

            // ZIP entry order: Ch 3 first, then Ch 1, then Ch 2
            writeEntry(zos, "OEBPS/text/ch3.xhtml", htmlDoc("Chapter Three", "Content of Chapter Three"))
            writeEntry(zos, "OEBPS/text/ch1.xhtml", htmlDoc("Chapter One", "Content of Chapter One"))
            writeEntry(zos, "OEBPS/text/ch2.xhtml", htmlDoc("Chapter Two", "Content of Chapter Two"))

            // OPF with authoritative spine: ch1 -> ch2 -> ch3
            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Spine Authority Test</dc:title>
  </metadata>
  <manifest>
    <item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="c2" href="text/ch2.xhtml" media-type="application/xhtml+xml"/>
    <item id="c3" href="text/ch3.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="c1"/>
    <itemref idref="c2"/>
    <itemref idref="c3"/>
  </spine>
</package>"""
            writeEntry(zos, "OEBPS/content.opf", opf)
        }

        val result = EpubParser.parseEpub(testContext, 101, epubFile)
        assertEquals("Must parse exactly 3 chapters", 3, result.chapterCount)

        val ch0 = EpubParser.getChapterText(testContext, 101, 0)
        val ch1 = EpubParser.getChapterText(testContext, 101, 1)
        val ch2 = EpubParser.getChapterText(testContext, 101, 2)

        assertTrue("First chapter must be Chapter One from spine", ch0.contains("Content of Chapter One"))
        assertTrue("Second chapter must be Chapter Two from spine", ch1.contains("Content of Chapter Two"))
        assertTrue("Third chapter must be Chapter Three from spine", ch2.contains("Content of Chapter Three"))
    }

    /**
     * Case 3: Nested OPF directories and relative hrefs with '../' and '.'
     */
    @Test
    fun testNestedOpfDirectoriesAndRelativeHrefs() = runBlocking {
        assertEquals(
            "OPS/sub/chapter1.xhtml",
            EpubParser.normalizeZipPath("OPS/content/", "../sub/chapter1.xhtml")
        )
        assertEquals(
            "OEBPS/text/chapter1.xhtml",
            EpubParser.normalizeZipPath("OEBPS/xml/", "../text/chapter1.xhtml")
        )

        val epubFile = File(tempDir, "nested_opf.epub")
        createZip(epubFile) { zos ->
            writeEntry(zos, "META-INF/container.xml", containerXml("OPS/package/content.opf"))
            writeEntry(zos, "OPS/text/chapter1.xhtml", htmlDoc("Ch 1", "Nested relative content"))

            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <manifest>
    <item id="c1" href="../text/chapter1.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="c1"/>
  </spine>
</package>"""
            writeEntry(zos, "OPS/package/content.opf", opf)
        }

        val result = EpubParser.parseEpub(testContext, 102, epubFile)
        assertEquals(1, result.chapterCount)
        val text = EpubParser.getChapterText(testContext, 102, 0)
        assertTrue(text.contains("Nested relative content"))
    }

    /**
     * Case 4: URL-encoded hrefs in OPF manifest (e.g. Chapter%201.xhtml).
     */
    @Test
    fun testUrlEncodedHrefs() = runBlocking {
        val epubFile = File(tempDir, "url_encoded.epub")
        createZip(epubFile) { zos ->
            writeEntry(zos, "META-INF/container.xml", containerXml("OEBPS/content.opf"))
            // Actual file in zip has decoded space
            writeEntry(zos, "OEBPS/Chapter 1 Intro.xhtml", htmlDoc("Title", "Decoded space content"))

            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <manifest>
    <item id="c1" href="Chapter%201%20Intro.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="c1"/>
  </spine>
</package>"""
            writeEntry(zos, "OEBPS/content.opf", opf)
        }

        val result = EpubParser.parseEpub(testContext, 103, epubFile)
        assertEquals(1, result.chapterCount)
        val text = EpubParser.getChapterText(testContext, 103, 0)
        assertTrue(text.contains("Decoded space content"))
    }

    /**
     * Case 5: Similar filenames in different directories must not match ambiguously.
     */
    @Test
    fun testSimilarFilenamesInDifferentDirectoriesNotConfused() = runBlocking {
        val epubFile = File(tempDir, "similar_names.epub")
        createZip(epubFile) { zos ->
            writeEntry(zos, "META-INF/container.xml", containerXml("content.opf"))
            writeEntry(zos, "volume1/part1.xhtml", htmlDoc("V1", "Volume 1 Part 1"))
            writeEntry(zos, "volume2/part1.xhtml", htmlDoc("V2", "Volume 2 Part 1"))

            // OPF only includes volume2/part1.xhtml
            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <manifest>
    <item id="v2" href="volume2/part1.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="v2"/>
  </spine>
</package>"""
            writeEntry(zos, "content.opf", opf)
        }

        val result = EpubParser.parseEpub(testContext, 104, epubFile)
        assertEquals(1, result.chapterCount)
        val text = EpubParser.getChapterText(testContext, 104, 0)
        assertTrue("Must strictly resolve volume 2, not volume 1", text.contains("Volume 2 Part 1"))
    }

    /**
     * Case 6: Navigation documents (properties="nav", toc.ncx, linear="no") excluded from reading chapters.
     */
    @Test
    fun testNavigationAndNonReadingDocumentsExcluded() = runBlocking {
        val epubFile = File(tempDir, "nav_exclusion.epub")
        createZip(epubFile) { zos ->
            writeEntry(zos, "META-INF/container.xml", containerXml("OEBPS/content.opf"))
            writeEntry(zos, "OEBPS/toc.ncx", "<ncx><navMap/></ncx>")
            writeEntry(zos, "OEBPS/nav.xhtml", htmlDoc("TOC", "Navigation Document Body"))
            writeEntry(zos, "OEBPS/cover.xhtml", htmlDoc("Cover", "Cover Page"))
            writeEntry(zos, "OEBPS/chapter1.xhtml", htmlDoc("Chapter 1", "Actual Story Chapter 1"))
            writeEntry(zos, "OEBPS/chapter2.xhtml", htmlDoc("Chapter 2", "Actual Story Chapter 2"))

            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <manifest>
    <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    <item id="cov" href="cover.xhtml" media-type="application/xhtml+xml"/>
    <item id="c1" href="chapter1.xhtml" media-type="application/xhtml+xml"/>
    <item id="c2" href="chapter2.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="cov" linear="no"/>
    <itemref idref="nav"/>
    <itemref idref="c1"/>
    <itemref idref="c2"/>
  </spine>
</package>"""
            writeEntry(zos, "OEBPS/content.opf", opf)
        }

        val result = EpubParser.parseEpub(testContext, 105, epubFile)
        assertEquals("Only chapter 1 and 2 should be included in reading flow", 2, result.chapterCount)

        val text1 = EpubParser.getChapterText(testContext, 105, 0)
        val text2 = EpubParser.getChapterText(testContext, 105, 1)

        assertTrue("First chapter should be Chapter 1", text1.contains("Actual Story Chapter 1"))
        assertTrue("Second chapter should be Chapter 2", text2.contains("Actual Story Chapter 2"))
    }

    /**
     * Case 7: Missing or malformed spine falls back to deterministic natural numeric order.
     */
    @Test
    fun testMissingOrMalformedSpineFallsBackToNaturalOrder() = runBlocking {
        val epubFile = File(tempDir, "broken_spine.epub")
        createZip(epubFile) { zos ->
            // Container pointing to OPF with empty spine
            writeEntry(zos, "META-INF/container.xml", containerXml("content.opf"))
            writeEntry(zos, "chapter_10.xhtml", htmlDoc("Ch 10", "Chapter 10 content"))
            writeEntry(zos, "chapter_1.xhtml", htmlDoc("Ch 1", "Chapter 1 content"))
            writeEntry(zos, "chapter_2.xhtml", htmlDoc("Ch 2", "Chapter 2 content"))

            // Corrupt/empty spine in OPF
            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <manifest/>
  <spine/>
</package>"""
            writeEntry(zos, "content.opf", opf)
        }

        val result = EpubParser.parseEpub(testContext, 106, epubFile)
        assertEquals("Must fall back and find all 3 html files", 3, result.chapterCount)

        val ch0 = EpubParser.getChapterText(testContext, 106, 0)
        val ch1 = EpubParser.getChapterText(testContext, 106, 1)
        val ch2 = EpubParser.getChapterText(testContext, 106, 2)

        assertTrue("Fallback must order chapter 1 first", ch0.contains("Chapter 1 content"))
        assertTrue("Fallback must order chapter 2 second", ch1.contains("Chapter 2 content"))
        assertTrue("Fallback must order chapter 10 third", ch2.contains("Chapter 10 content"))
    }

    /**
     * Case 8: Repeated parsing produces an identical, stable chapter sequence.
     */
    @Test
    fun testRepeatedParsingProducesIdenticalStableChapterSequence() = runBlocking {
        val epubFile = File(tempDir, "idempotent.epub")
        createZip(epubFile) { zos ->
            writeEntry(zos, "META-INF/container.xml", containerXml("content.opf"))
            writeEntry(zos, "ch1.xhtml", htmlDoc("Chapter 1", "Repeatable text 1"))
            writeEntry(zos, "ch2.xhtml", htmlDoc("Chapter 2", "Repeatable text 2"))

            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Idempotent Test Book</dc:title>
  </metadata>
  <manifest>
    <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="c2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="c1"/>
    <itemref idref="c2"/>
  </spine>
</package>"""
            writeEntry(zos, "content.opf", opf)
        }

        val run1 = EpubParser.parseEpub(testContext, 107, epubFile)
        val toc1 = EpubParser.getChapterList(testContext, 107)

        val run2 = EpubParser.parseEpub(testContext, 107, epubFile)
        val toc2 = EpubParser.getChapterList(testContext, 107)

        assertEquals(run1.chapterCount, run2.chapterCount)
        assertEquals(toc1.size, toc2.size)
        for (i in toc1.indices) {
            assertEquals(toc1[i].title, toc2[i].title)
            assertEquals(toc1[i].index, toc2[i].index)
        }
    }

    /**
     * Case 9: Plain TXT parsing splits on natural chapter headings.
     */
    @Test
    fun testTxtParsingWithChapterHeadings() = runBlocking {
        val txtFile = File(tempDir, "sample.txt")
        val txtContent = """
Chapter 1: The Beginning
It was a bright cold day in April, and the clocks were striking thirteen.

Chapter 2: The Journey
Winston Smith, his chin nuzzled into his breast in an effort to escape the vile wind, slipped quickly through the glass doors.
        """.trimIndent()
        txtFile.writeText(txtContent)

        val count = EpubParser.parseTxtToText(testContext, 108, txtFile)
        assertEquals(2, count)

        val toc = EpubParser.getChapterList(testContext, 108)
        assertEquals(2, toc.size)
        assertEquals("Chapter 1: The Beginning", toc[0].title)
        assertEquals("Chapter 2: The Journey", toc[1].title)

        val ch1 = EpubParser.getChapterText(testContext, 108, 0)
        assertTrue(ch1.contains("clocks were striking thirteen"))
    }

    /**
     * Case 10: Literal '+' signs in OPF hrefs and ZIP paths must be preserved (not converted to spaces).
     */
    @Test
    fun testLiteralPlusSignPreservedInPathsAndParsedEpub() = runBlocking {
        assertEquals(
            "OEBPS/text/Chapter+1.xhtml",
            EpubParser.normalizeZipPath("OEBPS/", "text/Chapter+1.xhtml")
        )
        assertEquals(
            "OEBPS/Part 1+Notes+Extra.xhtml",
            EpubParser.normalizeZipPath("OEBPS/", "Part%201+Notes%2BExtra.xhtml")
        )

        val epubFile = File(tempDir, "plus_href.epub")
        createZip(epubFile) { zos ->
            writeEntry(zos, "META-INF/container.xml", containerXml("OEBPS/content.opf"))
            writeEntry(zos, "OEBPS/text/chapter+1.xhtml", htmlDoc("Chapter+1", "Content with literal plus filename"))

            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Plus Filename Test</dc:title>
  </metadata>
  <manifest>
    <item id="c1" href="text/chapter+1.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine>
    <itemref idref="c1"/>
  </spine>
</package>"""
            writeEntry(zos, "OEBPS/content.opf", opf)
        }

        val result = EpubParser.parseEpub(testContext, 109, epubFile)
        assertEquals("Must resolve chapter+1.xhtml without turning '+' into space", 1, result.chapterCount)
        val text = EpubParser.getChapterText(testContext, 109, 0)
        assertTrue(text.contains("Content with literal plus filename"))
    }

    /**
     * Case 11: Lazy metadata-first import builds toc.json and cache_manifest.json without extracting chapter_*.txt files upfront.
     */
    @Test
    fun testLazyMetadataFirstImportDoesNotExtractAllChaptersUpfront() = runBlocking {
        val epubFile = File(tempDir, "lazy_200.epub")
        createMultiChapterEpub(epubFile, 50)

        val bookId = 201
        val parsed = EpubParser.parseEpub(testContext, bookId, epubFile)
        assertEquals(50, parsed.chapterCount)

        val outDir = File(tempDir, "book_$bookId")
        val tocFile = File(outDir, "toc.json")
        val manifestFile = File(outDir, "cache_manifest.json")
        assertTrue("toc.json must be created at import", tocFile.exists())
        assertTrue("cache_manifest.json must be created at import", manifestFile.exists())

        val extractedTxtFiles = outDir.listFiles { f -> f.name.startsWith("chapter_") && f.name.endsWith(".txt") } ?: emptyArray()
        assertEquals("Zero chapter_*.txt files should be extracted upfront during lazy import", 0, extractedTxtFiles.size)
    }

    /**
     * Case 12: three-chapter in-memory working set, current-first loading, independent disk retention,
     * and transient search streaming without polluting the active working set.
     */
    @Test
    fun testThreeChapterWorkingSetAndTransientSearch() = runBlocking {
        val epubFile = File(tempDir, "book_200_chapters.epub")
        createMultiChapterEpub(epubFile, 200)

        val bookId = 202
        val parsed = EpubParser.parseEpub(testContext, bookId, epubFile)
        assertEquals(200, parsed.chapterCount)

        // The current chapter is materialized first; neighbour extraction is not on this path.
        val ch50Text = EpubParser.getChapterText(testContext, bookId, 50)
        assertTrue(ch50Text.contains("Body of chapter 50"))
        assertEquals(setOf(50), EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId))
        assertEquals(setOf(50), EpubParser.getCachedChapterIndicesInMemory(bookId))

        // Neighbours are loaded separately and remain memory-only.
        assertEquals(49..51, EpubParser.preloadAdjacentChapters(testContext, bookId, 50))
        assertEquals((49..51).toSet(), EpubParser.getCachedChapterIndicesInMemory(bookId))
        assertEquals(setOf(50), EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId))

        // A one-chapter move shifts the memory working set, while disk retention remains independent.
        EpubParser.getChapterText(testContext, bookId, 51)
        assertEquals(setOf(50, 51), EpubParser.getCachedChapterIndicesInMemory(bookId))
        EpubParser.preloadAdjacentChapters(testContext, bookId, 51)
        assertEquals((50..52).toSet(), EpubParser.getCachedChapterIndicesInMemory(bookId))
        assertTrue(EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId).containsAll(setOf(50, 51)))

        // A distant jump replaces the in-memory set around the destination.
        val ch180Text = EpubParser.getChapterText(testContext, bookId, 180)
        assertTrue(ch180Text.contains("Body of chapter 180"))
        assertEquals(setOf(180), EpubParser.getCachedChapterIndicesInMemory(bookId))
        EpubParser.preloadAdjacentChapters(testContext, bookId, 180)
        assertEquals((179..181).toSet(), EpubParser.getCachedChapterIndicesInMemory(bookId))

        // A transient search read outside the active set does not change memory or disk cache.
        val transientCh5 = EpubParser.readChapterTextTransient(testContext, bookId, 5)
        assertTrue(transientCh5.contains("Body of chapter 5"))
        assertEquals((179..181).toSet(), EpubParser.getCachedChapterIndicesInMemory(bookId))
        assertFalse(EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId).contains(5))

        // Small books obey the same three-chapter memory bound.
        val smallEpub = File(tempDir, "book_15_chapters.epub")
        createMultiChapterEpub(smallEpub, 15)
        val smallBookId = 203
        EpubParser.parseEpub(testContext, smallBookId, smallEpub)
        EpubParser.getChapterText(testContext, smallBookId, 0)
        assertEquals(setOf(0), EpubParser.getCachedChapterIndicesInMemory(smallBookId))
        EpubParser.preloadAdjacentChapters(testContext, smallBookId, 0)
        assertEquals(setOf(0, 1), EpubParser.getCachedChapterIndicesInMemory(smallBookId))
        EpubParser.getChapterText(testContext, smallBookId, 14)
        assertEquals(setOf(14), EpubParser.getCachedChapterIndicesInMemory(smallBookId))
    }

    @Test
    fun cancelledCurrentChapterLoadDoesNotPopulateTheActiveMemoryWindow() = runBlocking {
        val epubFile = File(tempDir, "cancelled_current_load.epub")
        createMultiChapterEpub(epubFile, 3)
        val bookId = 205
        EpubParser.parseEpub(testContext, bookId, epubFile)

        val cancelledText = EpubParser.getChapterText(testContext, bookId, 0) { false }
        assertEquals("", cancelledText)
        assertTrue(EpubParser.getCachedChapterIndicesInMemory(bookId).isEmpty())

        val loadedText = EpubParser.getChapterText(testContext, bookId, 0)
        assertTrue(loadedText.contains("Body of chapter 0"))
        assertEquals(setOf(0), EpubParser.getCachedChapterIndicesInMemory(bookId))
    }

    @Test
    fun oversizedAdjacentChapterIsNotRetainedAndCancelledPrefetchDoesNotStart() = runBlocking {
        val epubFile = File(tempDir, "book_with_oversized_neighbour.epub")
        createMultiChapterEpub(epubFile, 3, largeChapterIndex = 1)

        val bookId = 204
        EpubParser.parseEpub(testContext, bookId, epubFile)
        assertTrue("The oversized chapter should pass the word-count precheck and exercise the character cap",
            EpubParser.getChapterList(testContext, bookId)[1].wordCount < 40_000)
        val oversizedText = EpubParser.readChapterTextTransient(testContext, bookId, 1)
        assertTrue(oversizedText.length > EpubParser.MAX_ADJACENT_PREFETCH_CHARS)
        val currentText = EpubParser.getChapterText(testContext, bookId, 0)
        assertTrue(currentText.contains("Body of chapter 0"))
        assertEquals(setOf(0), EpubParser.getCachedChapterIndicesInMemory(bookId))

        val cancelled = EpubParser.preloadAdjacentChapters(testContext, bookId, 0) { false }
        assertEquals(IntRange.EMPTY, cancelled)
        assertEquals(setOf(0), EpubParser.getCachedChapterIndicesInMemory(bookId))

        EpubParser.preloadAdjacentChapters(testContext, bookId, 0)
        // The oversized neighbour is never retained speculatively.
        assertEquals(setOf(0), EpubParser.getCachedChapterIndicesInMemory(bookId))
    }

    /**
     * Case 13: Very large TXT file (~6 MB across 120 chapters) parses via streaming byte-offsets
     * without materializing chapters upfront, and a current-chapter read materializes only one
     * requested byte range. UTF-8 and UTF-16 boundary handling remains covered.
     */
    @Test
    fun testLargeTxtStreamingAndUtf8BoundarySafetyWithoutFullFileMaterialization() = runBlocking {
        val largeTxt = File(tempDir, "large_novel_utf8.txt")
        val chapterCount = 120
        val sampleParagraph = "Multi-byte test: café — 世界 😀 keeps streaming across buffer cuts cleanly. ".repeat(65)
        largeTxt.bufferedWriter(Charsets.UTF_8).use { writer ->
            for (i in 0 until chapterCount) {
                writer.write("Chapter ${i + 1}: Starlight_${i}\r\n")
                writer.write("$sampleParagraph [TOKEN_CH_${i}]\r\n\r\n")
            }
        }
        val fileBytes = largeTxt.length()
        assertTrue("Generated TXT should be multi-megabyte (> 500 KB)", fileBytes > 500_000L)

        val bookId = 301
        val count = EpubParser.parseTxtToTextInternal(testContext, bookId, largeTxt, bufferSize = 37)
        assertEquals(chapterCount, count)

        val toc = EpubParser.getChapterList(testContext, bookId)
        assertEquals(chapterCount, toc.size)
        assertTrue("TOC must record byte-range sourceRefs", toc[0].sourceRef.startsWith("txt_bytes:"))
        assertEquals(0, EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId).size)

        EpubParser.resetTxtTestCounters()
        val ch90 = EpubParser.getChapterText(testContext, bookId, 90)
        assertTrue(ch90.contains("Chapter 91: Starlight_90"))
        assertTrue(ch90.contains("[TOKEN_CH_90]"))
        assertTrue(ch90.contains("café — 世界 😀"))
        assertFalse("Must not produce replacement character U+FFFD", ch90.contains('\uFFFD'))
        assertEquals(setOf(90), EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId))
        assertTrue(
            "One chapter must read far less than the full file (read=${EpubParser.lastTxtMaterializeBytesReadForTesting}, total=${fileBytes})",
            EpubParser.lastTxtMaterializeBytesReadForTesting < fileBytes / 3
        )

        val parts90 = toc[90].sourceRef.removePrefix("txt_bytes:").split(':')
        val directRead = EpubParser.readTxtByteRange(
            file = largeTxt,
            startByte = parts90[0].toLong(),
            endByte = parts90[1].toLong(),
            charset = Charsets.UTF_8,
            chunkSize = 19
        )
        assertTrue(directRead.contains("café — 世界 😀"))
        assertFalse(directRead.contains('\uFFFD'))

        val utf16File = File(tempDir, "utf16le_book.txt")
        val utf16Body = "\uFEFFChapter 1: Dawn — 世界\r\nFirst UTF-16 chapter content.\r\n\r\nChapter 2: Dusk — café\r\nSecond UTF-16 chapter content."
        utf16File.writeBytes(utf16Body.toByteArray(Charsets.UTF_16LE))
        val utf16Count = EpubParser.parseTxtToTextInternal(testContext, 302, utf16File, bufferSize = 16)
        assertEquals(2, utf16Count)
        val uCh2 = EpubParser.getChapterText(testContext, 302, 1)
        assertTrue(uCh2.contains("Chapter 2: Dusk — café"))
        assertTrue(uCh2.contains("Second UTF-16 chapter content."))
    }

    /**
     * Case 14: Repeated current-chapter changes read only the requested chapter. Neighbour preloads
     * remain separate, and no disk files are deleted as part of memory-window movement.
     */
    @Test
    fun testRepeatedTxtChapterChangesKeepMemoryBoundedAndDiskIndependent() = runBlocking {
        val largeTxt = File(tempDir, "rolling_window_txt.txt")
        val chapterCount = 120
        val bodyBlock = "Rolling window streaming verification paragraph. ".repeat(100)
        largeTxt.bufferedWriter(Charsets.UTF_8).use { writer ->
            for (i in 0 until chapterCount) {
                writer.write("Chapter ${i + 1}\n")
                writer.write("$bodyBlock UNIQUE_SECTION_${i}\n\n")
            }
        }
        val totalBytes = largeTxt.length()
        val bookId = 303
        assertEquals(chapterCount, EpubParser.parseTxtToText(testContext, bookId, largeTxt))

        EpubParser.getChapterText(testContext, bookId, 50)
        assertEquals(setOf(50), EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId))
        assertEquals(setOf(50), EpubParser.getCachedChapterIndicesInMemory(bookId))

        EpubParser.resetTxtTestCounters()
        val ch51 = EpubParser.getChapterText(testContext, bookId, 51)
        assertTrue(ch51.contains("UNIQUE_SECTION_51"))
        assertEquals(setOf(50, 51), EpubParser.getCachedChapterIndicesInMemory(bookId))
        assertEquals(setOf(50, 51), EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId))
        assertEquals(1, EpubParser.txtMaterializeReadCallCountForTesting)
        assertTrue(
            "One chapter read must be < 3% of the whole file (read=${EpubParser.lastTxtMaterializeBytesReadForTesting}, total=${totalBytes})",
            EpubParser.lastTxtMaterializeBytesReadForTesting < (totalBytes / 30)
        )

        EpubParser.resetTxtTestCounters()
        val ch49 = EpubParser.getChapterText(testContext, bookId, 49)
        assertTrue(ch49.contains("UNIQUE_SECTION_49"))
        assertEquals(setOf(49, 50), EpubParser.getCachedChapterIndicesInMemory(bookId))
        assertEquals(setOf(49, 50, 51), EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId))
        assertEquals(1, EpubParser.txtMaterializeReadCallCountForTesting)

        EpubParser.resetTxtTestCounters()
        val ch5 = EpubParser.readChapterTextTransient(testContext, bookId, 5)
        assertTrue(ch5.contains("UNIQUE_SECTION_5"))
        assertEquals(1, EpubParser.txtMaterializeReadCallCountForTesting)
        // Chapter 50 remains inside the active three-chapter window around chapter 49.
        // A transient search read must leave that existing working set unchanged.
        assertEquals(setOf(49, 50), EpubParser.getCachedChapterIndicesInMemory(bookId))
        assertEquals(setOf(49, 50, 51), EpubParser.getCachedChapterIndicesOnDisk(testContext, bookId))
    }

    private fun createMultiChapterEpub(target: File, count: Int, largeChapterIndex: Int? = null) {
        createZip(target) { zos ->
            writeEntry(zos, "META-INF/container.xml", containerXml("OEBPS/content.opf"))
            val manifestItems = StringBuilder()
            val spineItems = StringBuilder()
            for (i in 0 until count) {
                val body = if (i == largeChapterIndex) {
                    "oversized ".repeat(35_000)
                } else {
                    "Body of chapter $i unique token_$i"
                }
                writeEntry(zos, "OEBPS/ch_$i.xhtml", htmlDoc("Chapter ${i + 1}", body))
                manifestItems.append("""    <item id="c$i" href="ch_$i.xhtml" media-type="application/xhtml+xml"/>""").append("\n")
                spineItems.append("""    <itemref idref="c$i"/>""").append("\n")
            }
            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Book With $count Chapters</dc:title>
    <dc:creator>Test Author</dc:creator>
  </metadata>
  <manifest>
$manifestItems  </manifest>
  <spine>
$spineItems  </spine>
</package>"""
            writeEntry(zos, "OEBPS/content.opf", opf)
        }
    }

    // --- Helper methods to generate test ZIP archives ---

    private fun createZip(target: File, writer: (ZipOutputStream) -> Unit) {
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            writer(zos)
        }
    }

    private fun writeEntry(zos: ZipOutputStream, path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun containerXml(opfPath: String): String {
        return """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>"""
    }

    private fun htmlDoc(title: String, body: String): String {
        return """<!DOCTYPE html>
<html>
<head><title>$title</title></head>
<body>
<h1>$title</h1>
<p>$body</p>
</body>
</html>"""
    }
}
