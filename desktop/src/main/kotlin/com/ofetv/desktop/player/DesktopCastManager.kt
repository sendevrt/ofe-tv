package com.ofetv.desktop.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.renderer.RendererDiscoverer
import uk.co.caprica.vlcj.player.renderer.RendererDiscovererEventListener
import uk.co.caprica.vlcj.player.renderer.RendererItem
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList

enum class CastProtocol(val label: String) {
    CHROMECAST("Chromecast / VLC"),
    DLNA("DLNA / Smart TV"),
}

data class DesktopCastDevice(
    val id: String,
    val name: String,
    val protocol: CastProtocol,
    val dlnaControlUrl: String? = null,
    val vlcRendererItem: RendererItem? = null,
)

/**
 * Discovers and casts live/VOD streams from macOS & Windows to Smart TVs:
 * - DLNA / UPnP MediaRenderer (Hisense VIDAA, Samsung, LG, Sony, etc.) via SSDP + AVTransport SOAP
 * - Chromecast / Google TV renderers via libVLC RendererDiscoverer (when VLC is installed)
 */
class DesktopCastManager(
    private val okHttpClient: OkHttpClient,
) {
    private val vlcRenderers = CopyOnWriteArrayList<RendererItem>()
    private var vlcFactory: MediaPlayerFactory? = null
    private var vlcDiscoverer: RendererDiscoverer? = null

    fun startVlcRendererDiscovery() {
        if (!DesktopVlcSupport.isLibVlcAvailable || vlcDiscoverer != null) return
        runCatching {
            val factory = MediaPlayerFactory()
            val descriptions = factory.renderers().discoverers()
            val targetName = descriptions.firstOrNull {
                it.name().contains("microdns", ignoreCase = true) ||
                    it.name().contains("bonjour", ignoreCase = true)
            }?.name() ?: descriptions.firstOrNull()?.name() ?: return

            val discoverer = factory.renderers().discoverer(targetName) ?: return
            discoverer.events().addRendererDiscovererEventListener(object : RendererDiscovererEventListener {
                override fun rendererDiscovererItemAdded(discoverer: RendererDiscoverer, itemAdded: RendererItem) {
                    if (vlcRenderers.none { it.name() == itemAdded.name() }) {
                        itemAdded.hold()
                        vlcRenderers.add(itemAdded)
                    }
                }

                override fun rendererDiscovererItemDeleted(discoverer: RendererDiscoverer, itemDeleted: RendererItem) {
                    vlcRenderers.removeIf { it.name() == itemDeleted.name() }
                }
            })
            discoverer.start()
            vlcFactory = factory
            vlcDiscoverer = discoverer
        }
    }

    suspend fun discoverDevices(timeoutMs: Int = 2_500): List<DesktopCastDevice> = withContext(Dispatchers.IO) {
        startVlcRendererDiscovery()

        val found = mutableListOf<DesktopCastDevice>()

        // 1. Add any libVLC Chromecast / mDNS renderers
        vlcRenderers.forEach { item ->
            found += DesktopCastDevice(
                id = "vlc_${item.name()}",
                name = item.name(),
                protocol = CastProtocol.CHROMECAST,
                vlcRendererItem = item,
            )
        }

        // 2. Discover DLNA / UPnP MediaRenderers via SSDP multicast
        val locations = discoverSsdpLocations(timeoutMs)
        locations.forEach { locationUrl ->
            runCatching {
                val req = Request.Builder().url(locationUrl).get().build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val xml = resp.body?.string().orEmpty()
                    val parsed = parseDlnaDescriptionXml(locationUrl, xml) ?: return@use
                    if (found.none { it.id == parsed.id }) {
                        found += parsed
                    }
                }
            }
        }

        found.sortedBy { it.name.lowercase() }
    }

    suspend fun castToDlna(device: DesktopCastDevice, streamUrl: String, title: String) = withContext(Dispatchers.IO) {
        val controlUrl = device.dlnaControlUrl
            ?: throw IOException("Device ${device.name} has no DLNA AVTransport control URL")

        val safeUrl = escapeXml(streamUrl)
        val safeTitle = escapeXml(title)
        val didl = escapeXml(
            """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">""" +
                """<item id="0" parentID="-1" restricted="1"><dc:title>$safeTitle</dc:title><upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:video/*:*">$safeUrl</res></item></DIDL-Lite>""",
        )

        val setUriBody = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:SetAVTransportURI xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                  <InstanceID>0</InstanceID>
                  <CurrentURI>$safeUrl</CurrentURI>
                  <CurrentURIMetaData>$didl</CurrentURIMetaData>
                </u:SetAVTransportURI>
              </s:Body>
            </s:Envelope>
        """.trimIndent()

        postSoap(controlUrl, "SetAVTransportURI", setUriBody)

        val playBody = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Play xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                  <InstanceID>0</InstanceID>
                  <Speed>1</Speed>
                </u:Play>
              </s:Body>
            </s:Envelope>
        """.trimIndent()

        postSoap(controlUrl, "Play", playBody)
    }

    suspend fun stopDlna(device: DesktopCastDevice) = withContext(Dispatchers.IO) {
        val controlUrl = device.dlnaControlUrl ?: return@withContext
        val stopBody = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Stop xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                  <InstanceID>0</InstanceID>
                </u:Stop>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        runCatching { postSoap(controlUrl, "Stop", stopBody) }
    }

    fun release() {
        runCatching { vlcDiscoverer?.stop() }
        vlcRenderers.forEach { runCatching { it.release() } }
        vlcRenderers.clear()
        runCatching { vlcFactory?.release() }
        vlcDiscoverer = null
        vlcFactory = null
    }

    private fun postSoap(controlUrl: String, action: String, xmlBody: String) {
        val req = Request.Builder()
            .url(controlUrl)
            .header("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
            .post(xmlBody.toRequestBody("text/xml; charset=utf-8".toMediaType()))
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("DLNA $action failed with HTTP ${resp.code}")
            }
        }
    }

    private fun discoverSsdpLocations(timeoutMs: Int): Set<String> {
        val locations = LinkedHashSet<String>()
        val searchPayload = (
            "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 2\r\n" +
                "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n"
            ).toByteArray(Charsets.UTF_8)

        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = 600
                val group = InetAddress.getByName("239.255.255.250")
                socket.send(DatagramPacket(searchPayload, searchPayload.size, group, 1900))

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(4096)
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        extractSsdpLocation(text)?.let { locations.add(it) }
                    } catch (_: SocketTimeoutException) {
                        // Continue until deadline
                    }
                }
            }
        }
        return locations
    }

    companion object {
        private val LOCATION_REGEX = Regex("""(?im)^LOCATION:\s*(\S+)""")
        private val FRIENDLY_NAME_REGEX = Regex("""<friendlyName>([^<]+)</friendlyName>""", RegexOption.IGNORE_CASE)
        private val SERVICE_BLOCK_REGEX = Regex("""<service>[\s\S]*?</service>""", RegexOption.IGNORE_CASE)
        private val CONTROL_URL_REGEX = Regex("""<controlURL>([^<]+)</controlURL>""", RegexOption.IGNORE_CASE)

        fun extractSsdpLocation(ssdpResponse: String): String? =
            LOCATION_REGEX.find(ssdpResponse)?.groupValues?.getOrNull(1)?.trim()

        fun parseDlnaDescriptionXml(locationUrl: String, xml: String): DesktopCastDevice? {
            val avTransportService = SERVICE_BLOCK_REGEX.findAll(xml)
                .map { it.value }
                .firstOrNull { it.contains("AVTransport", ignoreCase = true) }
                ?: return null

            val rawControl = CONTROL_URL_REGEX.find(avTransportService)?.groupValues?.getOrNull(1)?.trim()
                ?: return null
            val resolvedControl = runCatching {
                URI(locationUrl).resolve(rawControl).toString()
            }.getOrNull() ?: return null

            val name = FRIENDLY_NAME_REGEX.find(xml)?.groupValues?.getOrNull(1)?.trim()
                ?.ifEmpty { null }
                ?: URI(locationUrl).host
                ?: "Smart TV"

            return DesktopCastDevice(
                id = "dlna_$resolvedControl",
                name = name,
                protocol = CastProtocol.DLNA,
                dlnaControlUrl = resolvedControl,
            )
        }

        fun escapeXml(input: String): String = input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
