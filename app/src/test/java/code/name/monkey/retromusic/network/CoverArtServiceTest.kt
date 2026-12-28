package code.name.monkey.retromusic.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverArtServiceTest {

    @Test
    fun `caaUrl default returns front-500`() {
        val url = CoverArtService.caaUrl("abc-123")
        assertEquals("https://coverartarchive.org/release/abc-123/front-500", url)
    }

    @Test
    fun `caaUrl with resolution 1200`() {
        val url = CoverArtService.caaUrl("abc-123", 1200)
        assertEquals("https://coverartarchive.org/release/abc-123/front-1200", url)
    }

    @Test
    fun `caaUrl trims mbid`() {
        val url = CoverArtService.caaUrl("  abc-123  ")
        assertEquals("https://coverartarchive.org/release/abc-123/front-500", url)
    }

    @Test
    fun `caaUrls returns 1200 first then 500`() {
        val urls = CoverArtService.caaUrls("abc-123")
        assertEquals(2, urls.size)
        assertEquals("https://coverartarchive.org/release/abc-123/front-1200", urls[0])
        assertEquals("https://coverartarchive.org/release/abc-123/front-500", urls[1])
    }

    @Test
    fun `caaUrls trims mbid`() {
        val urls = CoverArtService.caaUrls("  abc-123  ")
        assertTrue(urls[0].contains("/release/abc-123/"))
        assertTrue(urls[1].contains("/release/abc-123/"))
    }
}
