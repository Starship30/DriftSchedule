package com.drift.schedule.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

// Default Drift partner sync server base URL (resolves /sync/:id and /share/:code).
const val SHARE_API_BASE_URL = "https://starbase401.top/api/drift"

sealed class ShareCodeResult {
    data class ShortCode(val code: String, val expiresInSeconds: Int) : ShareCodeResult()
    data class OfflineToken(val token: String, val reason: String) : ShareCodeResult()
}

sealed class PartnerSyncFetchResult {
    data class Updated(val rawJson: String, val updatedAt: Long) : PartnerSyncFetchResult()
    data object NotModified : PartnerSyncFetchResult()
    data object Stopped : PartnerSyncFetchResult()
    data class Error(val message: String) : PartnerSyncFetchResult()
}

object ScheduleShareClient {

    private const val OFFLINE_PREFIX = "DRIFT1:"
    private const val MAX_UPLOAD_BYTES = 200 * 1024
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // Excludes 0/O/1/I
    private val SHORT_CODE_REGEX = Regex("""^[A-HJ-NP-Z2-9]{6}$""")
    private val SYNC_ID_REGEX = Regex("""^[A-HJ-NP-Z2-9]{8}$""")
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val secureRandom = SecureRandom()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    fun isShortCode(input: String): Boolean {
        return SHORT_CODE_REGEX.matches(input.trim().uppercase())
    }

    fun isSyncId(input: String): Boolean {
        return SYNC_ID_REGEX.matches(input.trim().uppercase())
    }

    fun generateSyncId(): String {
        val sb = StringBuilder(8)
        repeat(8) {
            sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }

    fun generateWriteToken(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun isOfflineToken(input: String): Boolean {
        return input.trim().startsWith(OFFLINE_PREFIX)
    }

    private fun resolveBaseUrl(configuredBaseUrl: String): String {
        val raw = configuredBaseUrl.trim().ifBlank { SHARE_API_BASE_URL }.trimEnd('/')
        return if (raw.endsWith("/sync")) raw.removeSuffix("/sync").trimEnd('/') else raw
    }

    /**
     * Privacy isolation: strips any local `scheduleOverrides` / custom events before uploading
     * or encoding a share token so private custom events never leave the device.
     */
    fun stripPrivateCustomEvents(rawJson: String): String {
        return runCatching {
            val root = JSONObject(rawJson)
            root.remove("scheduleOverrides")
            val ov = root.opt("overrides")
            if (ov is org.json.JSONArray) {
                root.remove("overrides")
            }
            root.toString()
        }.getOrElse { rawJson }
    }

    fun encodeLocalToken(rawJson: String): String {
        val safeJson = stripPrivateCustomEvents(rawJson)
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gz ->
            gz.write(safeJson.toByteArray(Charsets.UTF_8))
        }
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(baos.toByteArray())
        return "$OFFLINE_PREFIX$b64"
    }

    fun decodeLocalToken(token: String): Result<String> = runCatching {
        val trimmed = token.trim()
        require(trimmed.startsWith(OFFLINE_PREFIX)) { "无效的离线课表口令格式" }
        val payload = trimmed.removePrefix(OFFLINE_PREFIX).replace(Regex("""\s+"""), "")
        val compressed = Base64.getUrlDecoder().decode(payload)
        GZIPInputStream(ByteArrayInputStream(compressed)).bufferedReader(Charsets.UTF_8).use {
            it.readText()
        }
    }

    /**
     * Generates a 6-character short invite code via Cloudflare Worker when configured & online;
     * automatically falls back to a pure local Gzip+Base64 token if unconfigured or offline.
     */
    suspend fun createShareCode(rawJson: String, configuredBaseUrl: String): ShareCodeResult =
        withContext(Dispatchers.IO) {
            val safeJson = stripPrivateCustomEvents(rawJson)
            val baseUrl = resolveBaseUrl(configuredBaseUrl)
            if (!baseUrl.startsWith("https://")) {
                return@withContext ShareCodeResult.OfflineToken(
                    token = encodeLocalToken(safeJson),
                    reason = "未配置中转服务器，已生成纯本地离线压缩口令。"
                )
            }
            val bytes = safeJson.toByteArray(Charsets.UTF_8)
            if (bytes.size > MAX_UPLOAD_BYTES) {
                return@withContext ShareCodeResult.OfflineToken(
                    token = encodeLocalToken(safeJson),
                    reason = "课表超过 200KB 中转限制，已降级为本地压缩口令。"
                )
            }

            try {
                val req = Request.Builder()
                    .url("$baseUrl/share")
                    .post(safeJson.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val obj = JSONObject(body)
                    val code = obj.optString("code", "").uppercase()
                    val ttl = obj.optInt("expiresIn", 86400)
                    if (!isShortCode(code)) {
                        throw IllegalStateException("服务器未返回有效 6 位短码")
                    }
                    ShareCodeResult.ShortCode(code = code, expiresInSeconds = ttl)
                }
            } catch (_: Exception) {
                ShareCodeResult.OfflineToken(
                    token = encodeLocalToken(rawJson),
                    reason = "中转服务暂不可达，已自动降级为本地压缩口令。"
                )
            }
        }

    suspend fun fetchByShortCode(code: String, configuredBaseUrl: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanCode = code.trim().uppercase()
                require(isShortCode(cleanCode)) { "请输入有效的 6 位大写字母/数字邀请码" }
                val baseUrl = resolveBaseUrl(configuredBaseUrl)
                require(baseUrl.startsWith("https://")) {
                    "请先在下方「高级：中转服务器地址」填入 Cloudflare Worker 的 HTTPS 域名"
                }
                val req = Request.Builder()
                    .url("$baseUrl/share/$cleanCode")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 404) {
                        throw IllegalStateException("邀请码不存在或已超过 24 小时失效")
                    }
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("拉取失败（HTTP ${resp.code}）")
                    }
                    val body = resp.body?.string().orEmpty()
                    require(body.isNotBlank()) { "服务器返回了空课表" }
                    body
                }
            }
        }

    /**
     * Publishes or updates schedule JSON (strictly without course_notes.json) to `PUT /sync/:syncId`.
     */
    suspend fun pushSyncSchedule(
        syncId: String,
        writeToken: String,
        rawJson: String,
        configuredBaseUrl: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanId = syncId.trim().uppercase()
            require(isSyncId(cleanId)) { "无效的 8 位同步码" }
            require(writeToken.length >= 16) { "无效的写入密钥" }
            val baseUrl = resolveBaseUrl(configuredBaseUrl)
            require(baseUrl.startsWith("https://")) {
                "请先在「高级：中转服务器」填入同步服务器 HTTPS 域名"
            }
            val safeJson = stripPrivateCustomEvents(rawJson)
            val bytes = safeJson.toByteArray(Charsets.UTF_8)
            require(bytes.size in 1..MAX_UPLOAD_BYTES) { "课表体积超出 200KB 上限" }

            val req = Request.Builder()
                .url("$baseUrl/sync/$cleanId")
                .header("X-Write-Token", writeToken)
                .put(safeJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("推送失败（HTTP ${resp.code}）")
                }
                val obj = runCatching { JSONObject(body) }.getOrNull()
                obj?.optLong("updatedAt", System.currentTimeMillis()) ?: System.currentTimeMillis()
            }
        }
    }

    /**
     * Read-only pull from `GET /sync/:syncId?since=<timestamp>`.
     */
    suspend fun fetchSyncSchedule(
        syncId: String,
        since: Long,
        configuredBaseUrl: String
    ): PartnerSyncFetchResult = withContext(Dispatchers.IO) {
        val cleanId = syncId.trim().uppercase()
        if (!isSyncId(cleanId)) {
            return@withContext PartnerSyncFetchResult.Error("无效的 8 位同步码")
        }
        val baseUrl = resolveBaseUrl(configuredBaseUrl)
        if (!baseUrl.startsWith("https://")) {
            return@withContext PartnerSyncFetchResult.Error("请先在「高级：中转服务器」填入 Cloudflare Worker 的 HTTPS 域名")
        }
        val url = if (since > 0L) "$baseUrl/sync/$cleanId?since=$since" else "$baseUrl/sync/$cleanId"
        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                when (resp.code) {
                    304 -> PartnerSyncFetchResult.NotModified
                    404 -> PartnerSyncFetchResult.Stopped
                    in 200..299 -> {
                        val body = resp.body?.string().orEmpty()
                        if (body.isBlank()) {
                            PartnerSyncFetchResult.Error("服务器返回了空课表")
                        } else {
                            val updatedAt = resp.header("X-Updated-At")?.toLongOrNull()
                                ?: System.currentTimeMillis()
                            PartnerSyncFetchResult.Updated(rawJson = body, updatedAt = updatedAt)
                        }
                    }
                    else -> PartnerSyncFetchResult.Error("拉取失败（HTTP ${resp.code}）")
                }
            }
        } catch (e: Exception) {
            PartnerSyncFetchResult.Error(e.localizedMessage ?: "网络连接失败")
        }
    }

    /**
     * Deletes cloud sync record via `DELETE /sync/:syncId` so the sync code expires immediately.
     */
    suspend fun deleteSyncSchedule(
        syncId: String,
        writeToken: String,
        configuredBaseUrl: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanId = syncId.trim().uppercase()
            val baseUrl = resolveBaseUrl(configuredBaseUrl)
            if (!isSyncId(cleanId) || writeToken.length < 16 || !baseUrl.startsWith("https://")) {
                return@runCatching
            }
            val req = Request.Builder()
                .url("$baseUrl/sync/$cleanId")
                .header("X-Write-Token", writeToken)
                .delete()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404) {
                    throw IllegalStateException("销毁云端同步失败（HTTP ${resp.code}）")
                }
            }
        }
    }
}
