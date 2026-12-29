package com.ofetv.core.epg

import com.ofetv.core.data.db.EpgDao
import com.ofetv.core.data.db.EpgProgramEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EpgSyncService @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val epgParser: XmltvEpgParser,
    private val epgDao: EpgDao,
) {
    /**
     * Downloads and streams an XMLTV (.xml or .xml.gz) guide into Room in batches,
     * pruning expired entries older than 24 hours.
     */
    suspend fun syncEpgUrl(epgUrl: String, userAgent: String? = null): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        epgDao.pruneExpired(cutoffEpochMs = now - 24L * 60 * 60 * 1000)

        val requestBuilder = Request.Builder().url(epgUrl).get()
        if (!userAgent.isNullOrBlank()) {
            requestBuilder.header("User-Agent", userAgent)
        }

        okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch EPG ($epgUrl): HTTP ${response.code}")
            }
            val bodyStream = response.body?.byteStream()
                ?: throw IOException("Empty EPG response body")

            epgParser.parse(bodyStream) { batch ->
                if (batch.isNotEmpty()) {
                    epgDao.insertAll(
                        batch.map { program ->
                            EpgProgramEntity(
                                epgChannelId = program.epgChannelId,
                                title = program.title,
                                description = program.description,
                                category = program.category,
                                startEpochMs = program.startEpochMs,
                                endEpochMs = program.endEpochMs,
                            )
                        },
                    )
                }
            }
        }
    }
}
