package com.ofetv.desktop

import com.ofetv.desktop.player.CastProtocol
import com.ofetv.desktop.player.DesktopCastManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DesktopCastManagerTest {

    @Test
    fun `extracts SSDP LOCATION header and parses Hisense DLNA AVTransport description`() {
        val ssdp = """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=1800
            LOCATION: http://192.168.1.45:38400/description.xml
            ST: urn:schemas-upnp-org:device:MediaRenderer:1
        """.trimIndent()

        val location = DesktopCastManager.extractSsdpLocation(ssdp)
        assertEquals("http://192.168.1.45:38400/description.xml", location)

        val xml = """
            <?xml version="1.0"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>Hisense 55U7K Living Room</friendlyName>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/upnp/control/AVTransport1</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()

        val device = DesktopCastManager.parseDlnaDescriptionXml(location!!, xml)
        assertNotNull(device)
        assertEquals("Hisense 55U7K Living Room", device!!.name)
        assertEquals(CastProtocol.DLNA, device.protocol)
        assertEquals("http://192.168.1.45:38400/upnp/control/AVTransport1", device.dlnaControlUrl)
    }

    @Test
    fun `escapes XML special characters safely for SOAP payloads`() {
        assertEquals(
            "http://example.com/live?a=1&amp;b=2",
            DesktopCastManager.escapeXml("http://example.com/live?a=1&b=2"),
        )
    }
}
