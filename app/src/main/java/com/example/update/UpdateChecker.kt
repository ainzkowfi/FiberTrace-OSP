package com.example.update

import com.ainzkowfi.fibertrace.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseUrl: String,
    val tagName: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object NetworkUnavailable : UpdateCheckResult
}

@JsonClass(generateAdapter = true)
internal data class GitHubLatestReleasePayload(
    @Json(name = "tag_name") val tagName: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    val draft: Boolean? = null
)

object UpdateChecker {

    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/ainzkowfi/FiberTrace-OSP/releases/latest"
    const val RELEASES_FALLBACK_URL = "https://github.com/ainzkowfi/FiberTrace-OSP/releases/latest"
    private const val TIMEOUT_MS = 3000

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val releaseAdapter = moshi.adapter(GitHubLatestReleasePayload::class.java)

    suspend fun checkForUpdate(
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): AppUpdateInfo? = when (val result = checkForUpdateDetailed(currentVersionName)) {
        is UpdateCheckResult.UpdateAvailable -> result.info
        UpdateCheckResult.UpToDate, UpdateCheckResult.NetworkUnavailable -> null
    }

    suspend fun checkForUpdateDetailed(
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(LATEST_RELEASE_API_URL).openConnection() as? HttpURLConnection)
                ?: return@withContext UpdateCheckResult.NetworkUnavailable
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "FiberTrace-OSP/$currentVersionName")

            if (connection.responseCode !in 200..299) {
                return@withContext UpdateCheckResult.NetworkUnavailable
            }

            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val info = parseLatestReleaseJson(body, currentVersionName)
            if (info != null) {
                UpdateCheckResult.UpdateAvailable(info)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (_: Throwable) {
            // Silent fallback when offline in the field or unreachable
            UpdateCheckResult.NetworkUnavailable
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    fun parseLatestReleaseJson(
        jsonBody: String,
        currentVersionName: String
    ): AppUpdateInfo? {
        return try {
            val trimmed = jsonBody.trim()
            if (!trimmed.startsWith("{")) return null
            val payload = releaseAdapter.fromJson(trimmed) ?: return null
            if (payload.draft == true) return null

            val rawTag = payload.tagName?.trim().orEmpty()
            if (rawTag.isEmpty()) return null

            val normalizedRemote = normalizeVersion(rawTag)
            if (normalizedRemote.isEmpty()) return null

            if (!isRemoteVersionNewer(normalizedRemote, currentVersionName)) {
                return null
            }

            val rawUrl = payload.htmlUrl?.trim().orEmpty()
            val safeUrl = if (rawUrl.startsWith("https://")) rawUrl else RELEASES_FALLBACK_URL

            AppUpdateInfo(
                latestVersion = normalizedRemote,
                releaseUrl = safeUrl,
                tagName = rawTag
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun normalizeVersion(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V").trim()
    }

    fun isRemoteVersionNewer(remoteVersion: String, currentVersion: String): Boolean {
        val cleanRemote = normalizeVersion(remoteVersion)
        val cleanCurrent = normalizeVersion(currentVersion)
        if (cleanRemote.isEmpty() || cleanCurrent.isEmpty()) return false

        val (remoteNums, remotePre) = splitVersionParts(cleanRemote)
        val (currentNums, currentPre) = splitVersionParts(cleanCurrent)
        if (remoteNums.isEmpty() || currentNums.isEmpty()) return false

        val maxLen = maxOf(remoteNums.size, currentNums.size)
        for (i in 0 until maxLen) {
            val r = remoteNums.getOrElse(i) { 0 }
            val c = currentNums.getOrElse(i) { 0 }
            if (r != c) return r > c
        }

        // Same numeric major.minor.patch: stable > prerelease
        if (remotePre == null && currentPre != null) return true
        return false
    }

    private fun splitVersionParts(cleanVersion: String): Pair<List<Int>, String?> {
        val hyphenIdx = cleanVersion.indexOf('-')
        val core = if (hyphenIdx >= 0) cleanVersion.substring(0, hyphenIdx) else cleanVersion
        val prerelease = if (hyphenIdx >= 0 && hyphenIdx + 1 < cleanVersion.length) {
            cleanVersion.substring(hyphenIdx + 1)
        } else {
            null
        }
        val nums = core.split('.').mapNotNull { part ->
            val digits = part.takeWhile { it.isDigit() }
            digits.toIntOrNull()
        }
        return nums to prerelease
    }
}
