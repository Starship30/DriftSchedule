package com.drift.schedule.data

import android.content.Context
import org.json.JSONObject
import java.io.File

class ScheduleRepository(private val context: Context) {

    private val cacheFile: File
        get() = File(context.filesDir, CACHE_FILE_NAME)

    private val partnerCacheFile: File
        get() = File(context.filesDir, PARTNER_CACHE_FILE_NAME)

    fun loadSchedule(source: String = SOURCE_SELF): CachedSchedule {
        if (source == SOURCE_PARTNER) {
            val pFile = partnerCacheFile
            if (pFile.exists()) {
                runCatching {
                    val text = pFile.readText(Charsets.UTF_8)
                    val parsed = ScheduleParser.parseScheduleJson(text)
                    return CachedSchedule(
                        rawJson = text,
                        schedule = parsed,
                        rawOverrides = ScheduleParser.rawMember(text, "overrides"),
                        isDemo = false
                    )
                }
            }
        }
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

    fun hasPartnerSchedule(): Boolean = partnerCacheFile.exists()

    fun savePartnerJson(rawJson: String): Result<CachedSchedule> {
        return runCatching {
            val parsed = ScheduleParser.parseScheduleJson(rawJson)
            val target = partnerCacheFile
            val tmp = File(context.filesDir, "$PARTNER_CACHE_FILE_NAME.tmp")
            tmp.writeText(rawJson, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(rawJson, Charsets.UTF_8)
                tmp.delete()
            }
            CachedSchedule(
                rawJson = rawJson,
                schedule = parsed,
                rawOverrides = ScheduleParser.rawMember(rawJson, "overrides"),
                isDemo = false
            )
        }
    }

    fun clearPartnerSchedule() {
        partnerCacheFile.delete()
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
            val aligned = ScheduleParser.parseAndAlignMonday(newMonday)
                .format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
            val current = loadSchedule()
            val root = JSONObject(current.rawJson)
            val updatedText = if (root.has("semesterStartDate")) {
                val overridesObj = root.optJSONObject("overrides") ?: JSONObject()
                overridesObj.put("semesterStartDate", aligned)
                root.put("overrides", overridesObj)
                var raw = current.rawOverrides
                if (raw != null && raw.trimStart().startsWith("{")) {
                    raw = ScheduleParser.setRawMember(raw, "semesterStartDate", JSONObject.quote(aligned))
                    ScheduleParser.setRawMember(root.toString(), "overrides", raw)
                } else {
                    root.toString()
                }
            } else {
                root.put("semester_start", aligned)
                root.toString()
            }
            saveJson(updatedText).getOrThrow()
        }
    }

    fun clearSemesterStartOverride(): Result<CachedSchedule> {
        return runCatching {
            val current = loadSchedule()
            val cleaned = ScheduleParser.removeOverrideSemesterStart(current.rawJson)
            saveJson(cleaned).getOrThrow()
        }
    }

    fun hasSemesterStartOverride(): Boolean {
        if (!cacheFile.exists()) return false
        return runCatching {
            val root = JSONObject(cacheFile.readText(Charsets.UTF_8))
            val overrides = root.optJSONObject("overrides")
            overrides != null && overrides.has("semesterStartDate") && !overrides.isNull("semesterStartDate")
        }.getOrDefault(false)
    }

    fun clearUserCache() {
        cacheFile.delete()
    }

    companion object {
        const val SOURCE_SELF = "self"
        const val SOURCE_PARTNER = "partner"
        private const val CACHE_FILE_NAME = "hsnu_schedule_cache.json"
        private const val PARTNER_CACHE_FILE_NAME = "partner_schedule.json"
        private const val DEFAULT_ASSET_NAME = "default_schedule.json"
    }
}
