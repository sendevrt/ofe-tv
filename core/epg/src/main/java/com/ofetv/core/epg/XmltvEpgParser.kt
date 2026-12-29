package com.ofetv.core.epg

import com.ofetv.core.data.model.EpgProgram
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Contract for streaming XMLTV Electronic Program Guide parsing.
 * Full streaming implementation (including .xml.gz support) lands in Phase 2.
 */
interface EpgParser {
    suspend fun parse(
        inputStream: InputStream,
        onBatch: suspend (List<EpgProgram>) -> Unit,
    )
}

@Singleton
class XmltvEpgParser @Inject constructor() : EpgParser {
    override suspend fun parse(
        inputStream: InputStream,
        onBatch: suspend (List<EpgProgram>) -> Unit,
    ) {
        // Streaming XmlPullParser implementation will be added in Phase 2.
        onBatch(emptyList())
    }
}
