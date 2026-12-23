package com.nuvio.tv.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalTrackUrlTest {

    @Test fun `accepts http and https urls`() {
        assertTrue(ExternalTrackUrl.isValid("https://example.com/audio.m4a"))
        assertTrue(ExternalTrackUrl.isValid("http://example.com/sub.srt"))
        assertTrue(ExternalTrackUrl.isValid("  https://example.com/a/b/c.ass  "))
    }

    @Test fun `rejects blanks, other schemes and missing hosts`() {
        assertFalse(ExternalTrackUrl.isValid(""))
        assertFalse(ExternalTrackUrl.isValid("   "))
        assertFalse(ExternalTrackUrl.isValid("exemplo.com/a.m4a"))
        assertFalse(ExternalTrackUrl.isValid("ftp://example.com/a.m4a"))
        assertFalse(ExternalTrackUrl.isValid("magnet:?xt=urn:btih:abc"))
        assertFalse(ExternalTrackUrl.isValid("https://"))
    }

    @Test fun `title uses the file name and never the query`() {
        assertEquals(
            "URL · audio.m4a",
            ExternalTrackUrl.titleFor("https://example.com/path/audio.m4a?token=secret")
        )
        assertEquals("URL · example.com", ExternalTrackUrl.titleFor("https://example.com"))
    }

    @Test fun `external titles are recognized by their prefix`() {
        assertTrue(
            ExternalTrackUrl.isExternalTrackTitle(
                ExternalTrackUrl.titleFor("https://example.com/sub.srt")
            )
        )
        assertFalse(ExternalTrackUrl.isExternalTrackTitle("English"))
        assertFalse(ExternalTrackUrl.isExternalTrackTitle(null))
    }
}
