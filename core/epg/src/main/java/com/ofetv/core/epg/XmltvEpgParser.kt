package com.ofetv.core.epg

import com.ofetv.core.data.model.EpgProgram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton
import javax.xml.parsers.SAXParserFactory

interface EpgParser {
    suspend fun parse(
        inputStream: InputStream,
        batchSize: Int = 500,
        onBatch: suspend (List<EpgProgram>) -> Unit,
    ): Int
}

/**
 * Low-memory streaming XMLTV parser using SAX with automatic GZIP detection.
 * Safe for large EPG files on memory-constrained TV devices.
 */
@Singleton
class XmltvEpgParser @Inject constructor() : EpgParser {

    override suspend fun parse(
        inputStream: InputStream,
        batchSize: Int,
        onBatch: suspend (List<EpgProgram>) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val stream = unwrapGzipIfNeeded(inputStream)
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching {
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", false)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
        }
        val saxParser = factory.newSAXParser()

        val batch = ArrayList<EpgProgram>(batchSize)
        var totalParsed = 0

        val handler = object : DefaultHandler() {
            private var inProgramme = false
            private var channelId = ""
            private var startMs = 0L
            private var endMs = 0L
            private var currentTag: String? = null
            private val textBuffer = StringBuilder()

            private var title = ""
            private var description: String? = null
            private var category: String? = null

            override fun startElement(
                uri: String?,
                localName: String?,
                qName: String,
                attributes: Attributes,
            ) {
                when (qName.lowercase(Locale.ROOT)) {
                    "programme" -> {
                        inProgramme = true
                        channelId = attributes.getValue("channel").orEmpty().trim()
                        startMs = parseXmltvTimestamp(attributes.getValue("start"))
                        endMs = parseXmltvTimestamp(attributes.getValue("stop"))
                        title = ""
                        description = null
                        category = null
                    }
                    "title", "desc", "category" -> {
                        if (inProgramme) {
                            currentTag = qName.lowercase(Locale.ROOT)
                            textBuffer.setLength(0)
                        }
                    }
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inProgramme && currentTag != null) {
                    textBuffer.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                val tag = qName.lowercase(Locale.ROOT)
                if (!inProgramme) return

                when (tag) {
                    "title" -> {
                        if (title.isEmpty()) title = textBuffer.toString().trim()
                        currentTag = null
                    }
                    "desc" -> {
                        if (description == null) {
                            description = textBuffer.toString().trim().ifEmpty { null }
                        }
                        currentTag = null
                    }
                    "category" -> {
                        if (category == null) {
                            category = textBuffer.toString().trim().ifEmpty { null }
                        }
                        currentTag = null
                    }
                    "programme" -> {
                        if (channelId.isNotEmpty() && title.isNotEmpty() && startMs > 0L && endMs > startMs) {
                            batch.add(
                                EpgProgram(
                                    epgChannelId = channelId,
                                    title = title,
                                    description = description,
                                    category = category,
                                    startEpochMs = startMs,
                                    endEpochMs = endMs,
                                ),
                            )
                            totalParsed++
                            if (batch.size >= batchSize) {
                                val toEmit = batch.toList()
                                batch.clear()
                                runBlocking { onBatch(toEmit) }
                            }
                        }
                        inProgramme = false
                        currentTag = null
                    }
                }
            }
        }

        stream.use { saxParser.parse(it, handler) }

        if (batch.isNotEmpty()) {
            onBatch(batch.toList())
            batch.clear()
        }

        totalParsed
    }

    private fun unwrapGzipIfNeeded(inputStream: InputStream): InputStream {
        val pushback = PushbackInputStream(BufferedInputStream(inputStream), 2)
        val header = ByteArray(2)
        val read = pushback.read(header)
        if (read > 0) {
            pushback.unread(header, 0, read)
        }
        val isGzip = read == 2 &&
            (header[0].toInt() and 0xFF) == 0x1F &&
            (header[1].toInt() and 0xFF) == 0x8B
        return if (isGzip) GZIPInputStream(pushback) else pushback
    }

    companion object {
        private val FORMAT_WITH_TZ = ThreadLocal.withInitial {
            SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply {
                isLenient = false
            }
        }
        private val FORMAT_NO_TZ = ThreadLocal.withInitial {
            SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
        }

        fun parseXmltvTimestamp(raw: String?): Long {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.length < 14) return 0L
            return runCatching {
                if (trimmed.length > 14) {
                    FORMAT_WITH_TZ.get()?.parse(trimmed)?.time ?: 0L
                } else {
                    FORMAT_NO_TZ.get()?.parse(trimmed)?.time ?: 0L
                }
            }.getOrElse {
                runCatching {
                    FORMAT_NO_TZ.get()?.parse(trimmed.substring(0, 14))?.time ?: 0L
                }.getOrDefault(0L)
            }
        }
    }
}
