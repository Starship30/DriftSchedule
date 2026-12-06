package com.drift.schedule.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Fetches live dormitory water & electricity balances from the school Smart Energy platform
 * (`zhny.hstc.edu.cn`) by reusing the existing CAS `idToken` (no extra login required).
 */
class UtilitySyncClient(
    private val credentialStore: CredentialStore,
    private val utilityRepository: UtilityRepository,
    private val schoolSyncClient: SchoolSyncClient
) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun fetchAndCache(): Result<UtilitySnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val idToken = schoolSyncClient.ensureValidIdToken().getOrElse { err ->
                throw IllegalStateException(err.message ?: "请先登录学校账号。")
            }
            val userNumber = resolveStudentNumber(idToken)
            if (userNumber.isBlank()) {
                throw IllegalStateException("无法从当前登录凭证解析学号，请重新登录。")
            }

            // Step 1: Exchange CAS idToken via 302 redirects to obtain `sca.token` from zhny.hstc.edu.cn
            val scaToken = exchangeScaToken(idToken)

            // Step 2: Auto-query all bound dormitory & AC rooms for this student
            val roomsBody = JSONObject().apply {
                put("user_number", userNumber)
                put("isHaveAir", true)
            }.toString()
            val roomsRaw = postZhnyJson(
                url = "$ZHNY_HOST/cpp/payRecordStudentMobile/getRoomAndStudentDatas",
                jsonBody = roomsBody,
                scaToken = scaToken
            )
            val roomsJson = JSONObject(roomsRaw)
            if (roomsJson.optInt("errcode", 0) != 1) {
                val msg = roomsJson.optString("errmsg", "获取绑定宿舍信息失败")
                throw IllegalStateException(msg)
            }
            val roomsArr = roomsJson.optJSONArray("data") ?: JSONArray()
            val roomIds = mutableListOf<String>()
            var primaryRoomName = ""
            for (i in 0 until roomsArr.length()) {
                val item = roomsArr.optJSONObject(i) ?: continue
                val rid = item.opt("room_id")?.toString().orEmpty().trim()
                if (rid.isNotEmpty() && rid != "null") {
                    roomIds.add(rid)
                }
                val rname = item.optString("room_name", "").trim()
                if (primaryRoomName.isBlank() && rname.isNotBlank()) {
                    primaryRoomName = rname
                }
            }
            if (roomIds.isEmpty()) {
                throw IllegalStateException("当前账号未绑定宿舍水电表。")
            }

            // Step 3: Fetch live balances for all bound rooms in one call
            val balBody = JSONObject().apply {
                put("roomId", roomIds.joinToString(","))
                put("state", 1)
            }.toString()
            val balRaw = postZhnyJson(
                url = "$ZHNY_HOST/cpp/payRecordMobile/getWaterUserInfoByOpenIdDatas",
                jsonBody = balBody,
                scaToken = scaToken
            )
            val balJson = JSONObject(balRaw)
            if (balJson.optInt("errcode", 0) != 1) {
                val msg = balJson.optString("errmsg", "获取水电余额失败")
                throw IllegalStateException(msg)
            }
            val dataArr = balJson.optJSONArray("data") ?: JSONArray()
            val meters = mutableListOf<UtilityMeter>()
            var areaPrefix = ""

            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                val area = item.optString("area_name", "").trim()
                if (areaPrefix.isBlank() && area.isNotBlank()) areaPrefix = area

                val category = item.optString("category_name", "").trim()
                val eqptName = item.optString("eqpt_name", "").trim()
                val catId = item.optString("category_id", "").trim()
                val isWater = category.contains("水") || catId.startsWith("002") || eqptName.contains("水表")
                val unit = if (isWater) "吨" else "度"
                val shortLabel = when {
                    isWater -> "生活用水"
                    category.contains("空调") || eqptName.contains("空调") -> "空调电费"
                    category.contains("照明") || category.contains("插座") -> "照明插座"
                    category.isNotBlank() -> category.take(4)
                    else -> "宿舍用电"
                }

                val rawSurplus = item.optString("surplus_data", "0.00").trim()
                val surplusVal = rawSurplus.toDoubleOrNull() ?: 0.0
                val formatted = String.format("%.2f", surplusVal)

                meters.add(
                    UtilityMeter(
                        areaName = area,
                        roomId = item.opt("room_id")?.toString().orEmpty(),
                        eqptId = item.opt("eqpt_id")?.toString().orEmpty(),
                        categoryName = category,
                        shortLabel = shortLabel,
                        eqptName = eqptName,
                        surplus = surplusVal,
                        surplusText = formatted,
                        unit = unit,
                        isWater = isWater
                    )
                )
            }

            // Sort consistently: 照明插座 -> 空调电费 -> 生活用水
            val sortedMeters = meters.sortedBy {
                when {
                    !it.isWater && !it.shortLabel.contains("空调") -> 0
                    !it.isWater -> 1
                    else -> 2
                }
            }

            val roomLabel = buildString {
                if (areaPrefix.isNotBlank()) append(areaPrefix)
                if (primaryRoomName.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(primaryRoomName)
                }
            }

            val snapshot = UtilitySnapshot(
                roomLabel = roomLabel.ifBlank { "宿舍水电" },
                meters = sortedMeters,
                updatedAtMillis = System.currentTimeMillis()
            )
            utilityRepository.save(snapshot)
            snapshot
        }.recoverCatching { err ->
            val friendly = when (err) {
                is SocketTimeoutException -> "智慧能源平台连接超时，请稍后重试。"
                is UnknownHostException -> "无法解析智慧能源域名，请检查网络连接。"
                is IOException -> "水电网络请求失败：${err.message ?: "请检查网络"}"
                else -> err.message ?: "获取水电余额失败。"
            }
            throw IllegalStateException(friendly, err)
        }
    }

    private fun exchangeScaToken(idToken: String): String {
        val serviceEncoded = URLEncoder.encode(ZHNY_SSO_SERVICE, "UTF-8")
        var currentUrl = "$CAS_HOST/cas/login?idToken=${URLEncoder.encode(idToken, "UTF-8")}&service=$serviceEncoded"
        var scaToken = ""
        var jsessionId = ""

        for (hop in 0 until 6) {
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("User-Agent", USER_AGENT)
                .get()

            if (currentUrl.startsWith(ZHNY_HOST) && jsessionId.isNotEmpty()) {
                reqBuilder.header("Cookie", "JSESSIONID=$jsessionId")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                for (sc in resp.headers("Set-Cookie")) {
                    val pair = sc.substringBefore(";").trim()
                    when {
                        pair.startsWith("sca.token=") -> {
                            val v = pair.removePrefix("sca.token=").trim()
                            if (v.isNotEmpty()) scaToken = v
                        }
                        pair.startsWith("JSESSIONID=") -> {
                            val v = pair.removePrefix("JSESSIONID=").trim()
                            if (v.isNotEmpty()) jsessionId = v
                        }
                    }
                }
                if (scaToken.isNotEmpty()) {
                    return scaToken
                }
                val location = resp.header("Location").orEmpty().trim()
                if (resp.code in 300..399 && location.isNotEmpty()) {
                    currentUrl = when {
                        location.startsWith("http://") || location.startsWith("https://") -> location
                        location.startsWith("/") -> {
                            val origin = if (currentUrl.startsWith(CAS_HOST)) CAS_HOST else ZHNY_HOST
                            "$origin$location"
                        }
                        else -> location
                    }
                } else {
                    break
                }
            }
        }

        if (scaToken.isBlank()) {
            throw IllegalStateException("智慧能源单点换票失败，请确认学校账号登录态有效。")
        }
        return scaToken
    }

    private fun postZhnyJson(url: String, jsonBody: String, scaToken: String): String {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "*/*")
            .header("Content-Type", "application/json;charset=UTF-8")
            .header("token", scaToken)
            .header("Origin", ZHNY_HOST)
            .header("Referer", "$ZHNY_HOST/cpp/payRecordStudentMobile/payRecordStudentMobile.html")
            .header("Cookie", "sca.token=$scaToken; systemSign=")
            .header("User-Agent", USER_AGENT)
            .post(jsonBody.toByteArray(Charsets.UTF_8).toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("智慧能源接口返回 HTTP ${resp.code}")
            }
            return body
        }
    }

    private fun resolveStudentNumber(idToken: String): String {
        val savedUser = credentialStore.getCredentials().username.trim()
        if (savedUser.isNotBlank()) return savedUser
        return runCatching {
            val parts = idToken.split(".")
            if (parts.size < 2) return ""
            val payload = JSONObject(SchoolSyncClient.decodeBase64Utf8(parts[1]))
            payload.optString("ATTR_userNo", "")
                .ifBlank { payload.optString("sub", "") }
                .ifBlank { payload.optString("ATTR_uid", "") }
                .trim()
        }.getOrDefault("")
    }

    companion object {
        private const val CAS_HOST = "https://hscas.hstc.edu.cn"
        private const val ZHNY_HOST = "https://zhny.hstc.edu.cn"
        private const val ZHNY_SSO_SERVICE =
            "https://zhny.hstc.edu.cn/hssfcas/sso/mlogin.jsp?targetUrl={base64}aHR0cHM6Ly96aG55LmhzdGMuZWR1LmNuL2hzc2ZjYXMvc3NvL2luZGV4LmpzcA=="
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
