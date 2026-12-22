package com.nuvio.tv.core.player

import java.util.Locale

enum class MpvConfigStatus { COMMENT, APPLIED, IGNORED, ERROR }

enum class MpvConfigIssue {
    INVALID_SYNTAX,
    NOT_SUPPORTED,
    APP_MANAGED,
    BLOCKED,
    INVALID_VALUE,
    DUPLICATE_KEY,
    CACHE_DISABLED,
    CACHE_TOO_SMALL,
    CACHE_TOO_LARGE
}

/** One line of the user's mpv.conf with the result of validating it. */
data class MpvConfigLine(
    val number: Int,
    val text: String,
    val key: String? = null,
    val value: String? = null,
    val status: MpvConfigStatus = MpvConfigStatus.COMMENT,
    val issue: MpvConfigIssue? = null
)

data class MpvConfigValidation(val lines: List<MpvConfigLine>) {
    val errors: List<MpvConfigLine> get() = lines.filter { it.status == MpvConfigStatus.ERROR }
    val warnings: List<MpvConfigLine>
        get() = lines.filter { it.issue != null && it.issue in WARNING_ISSUES }
    val hasErrors: Boolean get() = errors.isNotEmpty()
    val appliedOptions: List<Pair<String, String>>
        get() = lines
            .filter { it.status == MpvConfigStatus.APPLIED }
            .map { it.key!! to it.value!! }

    private companion object {
        val WARNING_ISSUES = setOf(
            MpvConfigIssue.DUPLICATE_KEY,
            MpvConfigIssue.CACHE_DISABLED,
            MpvConfigIssue.CACHE_TOO_SMALL,
            MpvConfigIssue.CACHE_TOO_LARGE
        )
    }
}

/**
 * Parses and validates the user's mpv.conf. Only [allowedKeys] are ever handed to libmpv, on top of
 * the app's own options, so buffer settings really apply while playback-critical options stay
 * under the app's control. Lines that are not applied are reported per line.
 */
object MpvUserConfig {
    const val RAW_FILE_NAME = "mpv.conf.user"
    const val EFFECTIVE_FILE_NAME = "mpv.conf"

    /** Options the user may override, on top of the app defaults, for every stream type. */
    val allowedKeys: Set<String> = setOf(
        "cache",
        "cache-pause",
        "cache-pause-initial",
        "cache-pause-wait",
        "demuxer-max-bytes",
        "demuxer-max-back-bytes",
        "demuxer-readahead-secs",
        "demuxer-thread",
        "demuxer-seekable-cache",
        "demuxer-lavf-buffer-size",
        "demuxer-lavf-analyzeduration",
        "demuxer-lavf-probe-info",
        "stream-buffer-size",
        "network-timeout",
        "stream-open-timeout",
        "hls-bitrate",
        "sub-auto"
    )

    /** Options the app sets itself for playback, subtitles or security; the user value would lie. */
    val appManagedKeys: Set<String> = setOf(
        "vo",
        "ao",
        "gpu-context",
        "opengl-es",
        "hwdec",
        "hwdec-codecs",
        "audio-set-media-role",
        "tls-verify",
        "tls-ca-file",
        "user-agent",
        "http-header-fields",
        "demuxer-lavf-o",
        "msg-level",
        "force-window",
        "idle",
        "keep-open",
        "softvol",
        "volume-max",
        "save-position-on-quit",
        "sub-ass-override",
        "sub-codepage",
        "sub-font",
        "sub-use-margins",
        "sub-ass-force-margins",
        "profile"
    )

    /** Options that must never be applied: they write to disk, load code or replace the sources. */
    val blockedKeys: Set<String> = setOf(
        "cache-on-disk",
        "demuxer-cache-dir",
        "watch-later-dir",
        "script",
        "scripts",
        "input-conf",
        "input-default-bindings",
        "input-ipc-server",
        "audio-file",
        "sub-file",
        "sub-file-paths",
        "external-file",
        "ytdl",
        "ytdl-format",
        "log-file",
        "gpu-shader-cache-dir",
        "screenshot-directory"
    )

    private val sizeKeys = setOf(
        "demuxer-max-bytes",
        "demuxer-max-back-bytes",
        "demuxer-lavf-buffer-size",
        "stream-buffer-size"
    )

    private val secondsKeys = setOf(
        "demuxer-readahead-secs",
        "cache-pause-wait",
        "network-timeout",
        "stream-open-timeout",
        "demuxer-lavf-analyzeduration"
    )

    private val booleanKeys = setOf("cache-pause", "cache-pause-initial", "demuxer-thread")

    private val sizePattern = Regex(
        "^(\\d+(?:\\.\\d+)?)\\s*(b|k|kb|kib|m|mb|mib|g|gb|gib|t|tb|tib)?$",
        RegexOption.IGNORE_CASE
    )

    fun validate(text: String): MpvConfigValidation {
        val lines = mutableListOf<MpvConfigLine>()
        val appliedKeys = mutableSetOf<String>()
        text.lineSequence().forEachIndexed { index, raw ->
            val number = index + 1
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                lines += MpvConfigLine(number, raw)
                return@forEachIndexed
            }
            val separator = trimmed.indexOf('=')
            if (separator <= 0) {
                lines += MpvConfigLine(
                    number = number,
                    text = raw,
                    status = MpvConfigStatus.ERROR,
                    issue = MpvConfigIssue.INVALID_SYNTAX
                )
                return@forEachIndexed
            }
            val key = trimmed.substring(0, separator).trim().lowercase(Locale.ROOT)
            val value = unquote(trimmed.substring(separator + 1).trim())
            val line = when {
                key in blockedKeys -> MpvConfigLine(
                    number, raw, key, value, MpvConfigStatus.ERROR, MpvConfigIssue.BLOCKED
                )
                key in appManagedKeys -> MpvConfigLine(
                    number, raw, key, value, MpvConfigStatus.ERROR, MpvConfigIssue.APP_MANAGED
                )
                key !in allowedKeys -> MpvConfigLine(
                    number, raw, key, value, MpvConfigStatus.IGNORED, MpvConfigIssue.NOT_SUPPORTED
                )
                !isValidValue(key, value) -> MpvConfigLine(
                    number, raw, key, value, MpvConfigStatus.ERROR, MpvConfigIssue.INVALID_VALUE
                )
                else -> {
                    val issue = when {
                        !appliedKeys.add(key) -> MpvConfigIssue.DUPLICATE_KEY
                        else -> riskIssue(key, value)
                    }
                    MpvConfigLine(number, raw, key, value, MpvConfigStatus.APPLIED, issue)
                }
            }
            lines += line
        }
        return MpvConfigValidation(lines)
    }

    /** Size in bytes for the byte-valued options mpv accepts, or null when it would be rejected. */
    fun parseSizeBytes(value: String): Long? {
        val match = sizePattern.matchEntire(value.trim()) ?: return null
        val amount = match.groupValues[1].toDoubleOrNull() ?: return null
        val multiplier = when (match.groupValues[2].lowercase(Locale.ROOT)) {
            "", "b" -> 1L
            "k", "kb", "kib" -> 1024L
            "m", "mb", "mib" -> 1024L * 1024L
            "g", "gb", "gib" -> 1024L * 1024L * 1024L
            else -> 1024L * 1024L * 1024L * 1024L
        }
        return (amount * multiplier).toLong()
    }

    private fun isValidValue(key: String, value: String): Boolean {
        if (value.isEmpty()) return false
        return when (key) {
            "cache" -> value in setOf("yes", "no", "auto")
            "demuxer-seekable-cache" -> value in setOf("yes", "no", "auto")
            "demuxer-lavf-probe-info" -> value in setOf("yes", "no", "auto", "nostreams")
            in booleanKeys -> value in setOf("yes", "no")
            "sub-auto" -> value in setOf("no", "exact", "fuzzy", "all")
            "hls-bitrate" -> value in setOf("no", "min", "max") || value.toLongOrNull() != null
            in sizeKeys -> parseSizeBytes(value) != null
            in secondsKeys -> value.toDoubleOrNull()?.let { it >= 0.0 } == true
            else -> true
        }
    }

    private fun riskIssue(key: String, value: String): MpvConfigIssue? = when (key) {
        "cache" -> if (value == "no") MpvConfigIssue.CACHE_DISABLED else null
        "demuxer-max-bytes" -> parseSizeBytes(value)?.let { bytes ->
            when {
                bytes < 16L * 1024L * 1024L -> MpvConfigIssue.CACHE_TOO_SMALL
                bytes > 1024L * 1024L * 1024L -> MpvConfigIssue.CACHE_TOO_LARGE
                else -> null
            }
        }
        else -> null
    }

    private fun unquote(value: String): String = when {
        value.length >= 2 && value.startsWith('"') && value.endsWith('"') ->
            value.substring(1, value.length - 1)
        value.length >= 2 && value.startsWith('\'') && value.endsWith('\'') ->
            value.substring(1, value.length - 1)
        else -> value
    }
}
