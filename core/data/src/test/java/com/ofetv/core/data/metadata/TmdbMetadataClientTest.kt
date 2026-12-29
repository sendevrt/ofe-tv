package com.ofetv.core.data.metadata

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TmdbMetadataClientTest {

    @Test
    fun `normalizes VOD titles by removing quality and year tags`() {
        assertEquals(
            "Interstellar",
            TmdbMetadataClient.normalizeTitle("[4K] Interstellar (2014) 2160p HEVC"),
        )
        assertEquals(
            "Planet Earth",
            TmdbMetadataClient.normalizeTitle("Planet Earth 1080p HD"),
        )
    }

    @Test
    fun `parses TMDB search response JSON`() {
        val client = TmdbMetadataClient(OkHttpClient())
        val raw = """
            {
              "results": [
                {
                  "title": "Interstellar",
                  "overview": "A team of explorers travel through a wormhole in space.",
                  "vote_average": 8.4,
                  "release_date": "2014-11-05",
                  "poster_path": "/poster.jpg",
                  "backdrop_path": "/backdrop.jpg"
                }
              ]
            }
        """.trimIndent()

        val meta = client.parseFirstResult(raw)
        assertNotNull(meta)
        assertEquals("Interstellar", meta!!.title)
        assertEquals("2014", meta.releaseYear)
        assertEquals(8.4, meta.rating, 0.01)
        assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", meta.posterUrl)
    }
}
