package com.ofetv.core.epg

import com.ofetv.core.data.model.EpgProgram
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class XmltvEpgParserTest {

    private val parser = XmltvEpgParser()

    private val sampleXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tv>
          <programme start="20261229140000 +0000" stop="20261229150000 +0000" channel="news.1">
            <title lang="en">Afternoon Report</title>
            <desc lang="en">Live coverage of top stories.</desc>
            <category lang="en">News</category>
          </programme>
          <programme start="20261229150000 +0000" stop="20261229163000 +0000" channel="news.1">
            <title lang="en">Global Focus</title>
          </programme>
        </tv>
    """.trimIndent()

    @Test
    fun `streams plain XMLTV programmes in batches`() = runTest {
        val collected = mutableListOf<EpgProgram>()
        var batchCalls = 0

        val count = parser.parse(sampleXml.byteInputStream(), batchSize = 1) { batch ->
            batchCalls++
            collected.addAll(batch)
        }

        assertEquals(2, count)
        assertEquals(2, batchCalls)
        assertEquals("Afternoon Report", collected[0].title)
        assertEquals("Live coverage of top stories.", collected[0].description)
        assertEquals("News", collected[0].category)
        assertEquals("news.1", collected[0].epgChannelId)
        assertTrue(collected[0].endEpochMs - collected[0].startEpochMs == 3_600_000L)
        assertEquals("Global Focus", collected[1].title)
    }

    @Test
    fun `automatically decompresses gzipped XMLTV streams`() = runTest {
        val gzipped = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { gzip ->
                gzip.write(sampleXml.toByteArray(Charsets.UTF_8))
            }
            baos.toByteArray()
        }

        val collected = mutableListOf<EpgProgram>()
        val count = parser.parse(gzipped.inputStream()) { batch ->
            collected.addAll(batch)
        }

        assertEquals(2, count)
        assertEquals("Afternoon Report", collected.first().title)
    }
}
