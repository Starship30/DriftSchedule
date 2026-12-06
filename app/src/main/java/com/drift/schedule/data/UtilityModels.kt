package com.drift.schedule.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class UtilityMeter(
    val areaName: String,
    val roomId: String,
    val eqptId: String,
    val categoryName: String,
    val shortLabel: String,
    val eqptName: String,
    val surplus: Double,
    val surplusText: String,
    val unit: String,
    val isWater: Boolean
) {
    val isLowBalance: Boolean
        get() = surplus < LOW_BALANCE_THRESHOLD

    companion object {
        const val LOW_BALANCE_THRESHOLD = 10.0
    }
}

data class UtilitySnapshot(
    val roomLabel: String = "",
    val meters: List<UtilityMeter> = emptyList(),
    val updatedAtMillis: Long = 0L
) {
    val hasData: Boolean get() = meters.isNotEmpty()
    val hasLowBalance: Boolean get() = meters.any { it.isLowBalance }

    fun compactSummary(): String {
        if (meters.isEmpty()) return "未获取"
        val water = meters.firstOrNull { it.isWater }
        val elec = meters.filter { !it.isWater }
        val parts = mutableListOf<String>()
        if (elec.isNotEmpty()) {
            parts.add("电${elec.first().surplusText}°")
        }
        if (water != null) {
            parts.add("水${water.surplusText}吨")
        }
        return parts.joinToString(" · ").ifBlank { "${meters.size}项表具" }
    }
}

class UtilityRepository(context: Context) {

    private val cacheFile = File(context.applicationContext.filesDir, CACHE_FILE_NAME)

    fun load(): UtilitySnapshot {
        if (!cacheFile.exists()) return UtilitySnapshot()
        return runCatching {
            val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
            val roomLabel = root.optString("roomLabel", "")
            val updatedAt = root.optLong("updatedAtMillis", 0L)
            val arr = root.optJSONArray("meters") ?: JSONArray()
            val meters = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val surplusText = o.optString("surplusText", "0.00")
                    add(
                        UtilityMeter(
                            areaName = o.optString("areaName", ""),
                            roomId = o.optString("roomId", ""),
                            eqptId = o.optString("eqptId", ""),
                            categoryName = o.optString("categoryName", ""),
                            shortLabel = o.optString("shortLabel", ""),
                            eqptName = o.optString("eqptName", ""),
                            surplus = o.optDouble("surplus", surplusText.toDoubleOrNull() ?: 0.0),
                            surplusText = surplusText,
                            unit = o.optString("unit", "度"),
                            isWater = o.optBoolean("isWater", false)
                        )
                    )
                }
            }
            UtilitySnapshot(roomLabel = roomLabel, meters = meters, updatedAtMillis = updatedAt)
        }.getOrDefault(UtilitySnapshot())
    }

    fun save(snapshot: UtilitySnapshot) {
        runCatching {
            val arr = JSONArray()
            for (m in snapshot.meters) {
                arr.put(
                    JSONObject().apply {
                        put("areaName", m.areaName)
                        put("roomId", m.roomId)
                        put("eqptId", m.eqptId)
                        put("categoryName", m.categoryName)
                        put("shortLabel", m.shortLabel)
                        put("eqptName", m.eqptName)
                        put("surplus", m.surplus)
                        put("surplusText", m.surplusText)
                        put("unit", m.unit)
                        put("isWater", m.isWater)
                    }
                )
            }
            val root = JSONObject().apply {
                put("roomLabel", snapshot.roomLabel)
                put("updatedAtMillis", snapshot.updatedAtMillis)
                put("meters", arr)
            }
            val tmp = File(cacheFile.parentFile, "$CACHE_FILE_NAME.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(root.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    fun clear() {
        runCatching { if (cacheFile.exists()) cacheFile.delete() }
    }

    companion object {
        private const val CACHE_FILE_NAME = "utility_cache.json"
    }
}
