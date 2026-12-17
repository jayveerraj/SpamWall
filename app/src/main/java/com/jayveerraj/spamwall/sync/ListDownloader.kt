package com.jayveerraj.spamwall.sync

import com.jayveerraj.spamwall.rules.ParseResult
import com.jayveerraj.spamwall.rules.RuleListParser
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class DownloadResult {
    data object NotModified : DownloadResult()
    data class Updated(val parsed: ParseResult, val etag: String?) : DownloadResult()
}

/** Downloads and parses a rule list. Throws [IOException] with a user-readable message on failure. */
object ListDownloader {
    /** Plenty for ~200k rules; protects the phone from a wrong URL pointing at a huge file. */
    const val MAX_BYTES = 10L * 1024 * 1024

    fun download(url: String, etag: String?): DownloadResult {
        requireHttps(url)
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "SpamWall")
            if (etag != null) connection.setRequestProperty("If-None-Match", etag)

            return when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> DownloadResult.NotModified
                HttpURLConnection.HTTP_OK -> {
                    val parsed = LimitedInputStream(connection.inputStream, MAX_BYTES)
                        .bufferedReader(Charsets.UTF_8)
                        .useLines { RuleListParser.parse(it) }
                    DownloadResult.Updated(parsed, connection.getHeaderField("ETag"))
                }
                else -> throw IOException("Server answered HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    fun requireHttps(url: String) {
        if (!url.trim().startsWith("https://", ignoreCase = true)) {
            throw IOException("Only https:// addresses are allowed")
        }
    }

    private class LimitedInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
        private var count = 0L

        override fun read(): Int = super.read().also { if (it >= 0) count(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count(it) }

        private fun count(n: Int) {
            count += n
            if (count > limit) throw IOException("List is larger than ${limit / 1024 / 1024} MB")
        }
    }
}
