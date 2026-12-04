package com.drift.schedule.data

import android.content.Context
import org.json.JSONObject
import java.io.File

class ScheduleRepository(private val context: Context) {

    private val cacheFile: File
        get() = File(context.filesDir, CACHE_FILE_NAME)

    fun loadSchedule(): CachedSchedule {
        val file = cacheFile
        if (file.exists()) {
            runCatching {
                val text = file.readText(Charsets.UTF_8)
                val parsed = ScheduleParser.parseScheduleJson(text)
                return CachedSchedule(
                    rawJson = text,
                    schedule = parsed,
                    rawOverrides = ScheduleParser.rawMember(text, "overrides"),
                    isDemo = false
                )
            }
        }
        return loadDemoSchedule()
    }

    fun loadDemoSchedule(): CachedSchedule {
        val text = context.assets.open(DEFAULT_ASSET_NAME)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val parsed = ScheduleParser.parseScheduleJson(text)
        return CachedSchedule(
            rawJson = text,
            schedule = parsed,
            rawOverrides = ScheduleParser.rawMember(text, "overrides"),
            isDemo = true
        )
    }

    fun hasUserCache(): Boolean = cacheFile.exists()

    fun saveJson(rawJson: String, preserveRawOverrides: String? = null): Result<CachedSchedule> {
        return runCatching {
            val finalText = if (preserveRawOverrides != null) {
                ScheduleParser.setRawMember(rawJson, "overrides", preserveRawOverrides)
            } else {
                rawJson
            }
            val parsed = ScheduleParser.parseScheduleJson(finalText)
            val target = cacheFile
            val tmp = File(context.filesDir, "$CACHE_FILE_NAME.tmp")
            tmp.writeText(finalText, Charsets.UTF_8)
            if (target.exists() && !target.delete()) {
                // Fallback direct overwrite if delete fails
                target.writeText(finalText, Charsets.UTF_8)
                tmp.delete()
            } else if (!tmp.renameTo(target)) {
                target.writeText(finalText, Charsets.UTF_8)
                tmp.delete()
            }
            CachedSchedule(
                rawJson = finalText,
                schedule = parsed,
                rawOverrides = ScheduleParser.rawMember(finalText, "overrides"),
                isDemo = false
            )
        }
    }

    fun updateSemesterStartDate(newMonday: String): Result<CachedSchedule> {
        return runCatching {
            ScheduleParser.parseMonday(newMonday)
            val current = loadSchedule()
            val root = JSONObject(current.rawJson)
            val updatedText = if (root.has("semesterStartDate")) {
                val overridesObj = root.optJSONObject("overrides") ?: JSONObject()
                overridesObj.put("semesterStartDate", newMonday)
                root.put("overrides", overridesObj)
                var raw = current.rawOverrides
                if (raw != null && raw.trimStart().startsWith("{")) {
                    raw = ScheduleParser.setRawMember(raw, "semesterStartDate", JSONObject.quote(newMonday))
                    ScheduleParser.setRawMember(root.toString(), "overrides", raw)
                } else {
                    root.toString()
                }
            } else {
                root.put("semester_start", newMonday)
                root.toString()
            }
            saveJson(updatedText).getOrThrow()
        }
    }

    fun clearUserCache() {
        cacheFile.delete()
    }

    companion object {
        private const val CACHE_FILE_NAME = "hsnu_schedule_cache.json"
        private const val DEFAULT_ASSET_NAME = "default_schedule.json"
    }
}
