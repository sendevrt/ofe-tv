package com.ofetv.desktop

import com.ofetv.desktop.data.DesktopM3uParser
import com.ofetv.desktop.data.DesktopMediaType
import com.ofetv.desktop.data.DesktopPinHasher
import com.ofetv.desktop.data.DesktopXmltvParser
import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopParsersTest {

    @Test
    fun `parses M3U and XMLTV cleanly on JVM desktop`() {
        val m3u = """
            #EXTM3U x-tvg-url="https://example.com/guide.xml"
            #EXTINF:-1 tvg-id="ch.1" group-title="News",Global News HD
            https://example.com/live/news.m3u8
        """.trimIndent()

        val parsed = DesktopM3uParser.parse(m3u.byteInputStream(), playlistId = "pl1")
        assertEquals("https://example.com/guide.xml", parsed.discoveredEpgUrl)
        assertEquals(1, parsed.channels.size)
        assertEquals(DesktopMediaType.LIVE, parsed.channels[0].mediaType)

        val xml = """
            <tv>
              <programme start="20261229140000 +0000" stop="20261229150000 +0000" channel="ch.1">
                <title>Afternoon Live</title>
              </programme>
            </tv>
        """.trimIndent()
        val epg = DesktopXmltvParser.parse(xml.byteInputStream())
        assertEquals("Afternoon Live", epg["ch.1"]?.first()?.title)
        assertEquals(64, DesktopPinHasher.hashPin("1234").length)
    }
}
