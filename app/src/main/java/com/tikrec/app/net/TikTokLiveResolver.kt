package com.tikrec.app.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class LiveInfo(
    val username: String,
    val roomId: String,
    val streamUrl: String,
)

class NotLiveException : IOException("User is not live right now")

object TikTokLiveResolver {

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** Resolves a TikTok username to a playable live stream URL. */
    suspend fun resolve(username: String): LiveInfo = withContext(Dispatchers.IO) {
        val clean = username.trim().removePrefix("@")
        if (clean.isEmpty()) throw IOException("Empty username")

        val page = httpGet("https://www.tiktok.com/@$clean/live/")

        val roomId = firstMatch(
            page,
            listOf(
                "\"roomId\"\\s*:\\s*\"(\\d+)\"",
                "\"roomID\"\\s*:\\s*\"(\\d+)\"",
            )
        ) ?: throw IOException("No live room found — is the username correct?")

        val detail = try {
            httpGet("https://www.tiktok.com/api/live/detail/?aid=1988&region=US&roomID=$roomId")
        } catch (e: IOException) {
            page // fallback: the live page itself embeds the stream info
        }

        val status = firstMatch(detail, listOf("\"status\"\\s*:\\s*(\\d+)"))?.toIntOrNull()
        if (status != null && status != 2) throw NotLiveException()

        val hls = unescape(
            firstMatch(
                detail,
                listOf(
                    "\"hls_manifest_url\"\\s*:\\s*\"([^\"]+)\"",
                    "\"hlsManifestUrl\"\\s*:\\s*\"([^\"]+)\"",
                )
            )
        )
        val flv = unescape(
            firstMatch(
                detail,
                listOf(
                    "\"flv_pull_url\"\\s*:\\s*\"([^\"]+)\"",
                    "\"flvPullUrl\"\\s*:\\s*\"([^\"]+)\"",
                )
            )
        )

        // FLV is a single continuous connection — preferred for recording.
        val url = when {
            !flv.isNullOrBlank() -> flv
            !hls.isNullOrBlank() -> hls
            else -> throw IOException("Live stream URL not found")
        }
        LiveInfo(clean, roomId, url)
    }

    private fun httpGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        client.newCall(request).execute().use { resp ->
            if (resp.code == 404) throw IOException("User not found")
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body?.string() ?: throw IOException("Empty response")
        }
    }

    private fun firstMatch(text: String, patterns: List<String>): String? {
        for (p in patterns) {
            val m = Pattern.compile(p).matcher(text)
            if (m.find()) return m.group(1)
        }
        return null
    }

    private fun unescape(s: String?): String? = s
        ?.replace("\\/", "/")
        ?.replace("\\u0026", "&")
        ?.replace("\\u003d", "=")
        ?.replace("&amp;", "&")
}
