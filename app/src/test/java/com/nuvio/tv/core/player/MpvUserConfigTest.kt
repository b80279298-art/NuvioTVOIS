package com.nuvio.tv.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MpvUserConfigTest {

    @Test fun `comments and blank lines are kept without options`() {
        val validation = MpvUserConfig.validate("# buffer\n\n  \n")
        assertFalse(validation.hasErrors)
        assertTrue(validation.appliedOptions.isEmpty())
        assertEquals(3, validation.lines.size)
        assertTrue(validation.lines.all { it.status == MpvConfigStatus.COMMENT })
    }

    @Test fun `buffer options are applied`() {
        val validation = MpvUserConfig.validate(
            """
            demuxer-max-bytes=512MiB
            demuxer-max-back-bytes=128MiB
            demuxer-readahead-secs=60
            cache=yes
            """.trimIndent()
        )
        assertFalse(validation.hasErrors)
        assertEquals(
            listOf(
                "demuxer-max-bytes" to "512MiB",
                "demuxer-max-back-bytes" to "128MiB",
                "demuxer-readahead-secs" to "60",
                "cache" to "yes"
            ),
            validation.appliedOptions
        )
    }

    @Test fun `values may be quoted`() {
        val validation = MpvUserConfig.validate("demuxer-max-bytes=\"512MiB\"")
        assertEquals(listOf("demuxer-max-bytes" to "512MiB"), validation.appliedOptions)
    }

    @Test fun `app managed options are errors`() {
        val validation = MpvUserConfig.validate("hwdec=mediacodec\nvo=gpu\nsub-font=Arial")
        assertEquals(3, validation.errors.size)
        assertTrue(validation.errors.all { it.issue == MpvConfigIssue.APP_MANAGED })
        assertTrue(validation.appliedOptions.isEmpty())
    }

    @Test fun `blocked options are errors`() {
        val validation = MpvUserConfig.validate(
            "cache-on-disk=yes\nscript=/tmp/x.lua\naudio-file=/tmp/a.m4a\nsub-file=/tmp/s.srt"
        )
        assertEquals(4, validation.errors.size)
        assertTrue(validation.errors.all { it.issue == MpvConfigIssue.BLOCKED })
    }

    @Test fun `unknown options are ignored but do not block saving`() {
        val validation = MpvUserConfig.validate("sub-visibility=yes\nfoo=bar")
        assertFalse(validation.hasErrors)
        assertEquals(2, validation.lines.count { it.status == MpvConfigStatus.IGNORED })
        assertTrue(validation.appliedOptions.isEmpty())
    }

    @Test fun `missing separator is a syntax error`() {
        val validation = MpvUserConfig.validate("demuxer-max-bytes 512MiB")
        assertEquals(MpvConfigIssue.INVALID_SYNTAX, validation.errors.single().issue)
    }

    @Test fun `invalid values are errors`() {
        val validation = MpvUserConfig.validate(
            "demuxer-max-bytes=abc\ncache=maybe\ndemuxer-readahead-secs=-1\nnetwork-timeout=x"
        )
        assertEquals(4, validation.errors.size)
        assertTrue(validation.errors.all { it.issue == MpvConfigIssue.INVALID_VALUE })
    }

    @Test fun `duplicates keep the last one and warn`() {
        val validation = MpvUserConfig.validate("cache=yes\ncache=auto")
        assertEquals(
            listOf("cache" to "yes", "cache" to "auto"),
            validation.appliedOptions
        )
        assertEquals(MpvConfigIssue.DUPLICATE_KEY, validation.lines.last().issue)
    }

    @Test fun `risky buffer values are applied with a warning`() {
        val disabled = MpvUserConfig.validate("cache=no")
        assertFalse(disabled.hasErrors)
        assertEquals(MpvConfigIssue.CACHE_DISABLED, disabled.warnings.single().issue)

        val small = MpvUserConfig.validate("demuxer-max-bytes=8MiB")
        assertEquals(MpvConfigIssue.CACHE_TOO_SMALL, small.warnings.single().issue)

        val large = MpvUserConfig.validate("demuxer-max-bytes=2GiB")
        assertEquals(MpvConfigIssue.CACHE_TOO_LARGE, large.warnings.single().issue)
    }

    @Test fun `size parser understands mpv suffixes`() {
        assertEquals(1024L, MpvUserConfig.parseSizeBytes("1024"))
        assertEquals(1024L, MpvUserConfig.parseSizeBytes("1K"))
        assertEquals(64L * 1024 * 1024, MpvUserConfig.parseSizeBytes("64M"))
        assertEquals(512L * 1024 * 1024, MpvUserConfig.parseSizeBytes("512MiB"))
        assertEquals(2L * 1024 * 1024 * 1024, MpvUserConfig.parseSizeBytes("2G"))
        assertNull(MpvUserConfig.parseSizeBytes("lots"))
        assertNull(MpvUserConfig.parseSizeBytes(""))
    }
}
