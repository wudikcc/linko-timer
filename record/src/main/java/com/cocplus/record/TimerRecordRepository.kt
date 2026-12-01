package com.cocplus.record

import android.content.Context
import com.cocplus.model.RecordStatus
import com.cocplus.model.TimerCategory
import com.cocplus.model.TimerRecord
import com.cocplus.model.TimerSource
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class TimerRecordRepository(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun all(): List<TimerRecord> {
        val raw = preferences.getString(KEY_RECORDS, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val now = System.currentTimeMillis()
        return (0 until array.length()).mapNotNull { index ->
            runCatching { fromJson(array.getJSONObject(index)) }.getOrNull()
        }.map { record ->
            if (record.status == RecordStatus.ACTIVE && record.endAtMillis <= now) {
                record.copy(status = RecordStatus.COMPLETED)
            } else {
                record
            }
        }
    }

    fun find(id: String): TimerRecord? {
        val raw = preferences.getString(KEY_RECORDS, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { index ->
            runCatching { fromJson(array.getJSONObject(index)) }.getOrNull()
        }.firstOrNull { it.id == id }
    }

    fun save(record: TimerRecord): TimerRecord {
        val stored = record.copy(updatedAtMillis = System.currentTimeMillis())
        val records = all().filter { it.id != stored.id }.toMutableList()
        records.add(stored)
        persist(records)
        return stored
    }

    fun delete(id: String) {
        persist(all().filterNot { it.id == id })
    }

    fun newId(): String = UUID.randomUUID().toString()

    private fun persist(records: List<TimerRecord>) {
        val array = JSONArray()
        records.forEach { array.put(toJson(it)) }
        preferences.edit().putString(KEY_RECORDS, array.toString()).apply()
    }

    private fun toJson(record: TimerRecord): JSONObject = JSONObject()
        .put("id", record.id)
        .put("name", record.name)
        .put("category", record.category.name)
        .put("rawText", record.rawText)
        .put("durationSeconds", record.durationSeconds)
        .put("endAtMillis", record.endAtMillis)
        .put("source", record.source.name)
        .put("status", record.status.name)
        .put("reminderEnabled", record.reminderEnabled)
        .put("leadTimes", JSONArray().apply { record.leadTimesMinutes.forEach { put(it) } })
        .put("createdAtMillis", record.createdAtMillis)
        .put("updatedAtMillis", record.updatedAtMillis)

    private fun fromJson(json: JSONObject): TimerRecord {
        val leadTimes = json.optJSONArray("leadTimes") ?: JSONArray()
        return TimerRecord(
            id = json.getString("id"),
            name = json.getString("name"),
            category = enumValue(json.optString("category"), TimerCategory.OTHER),
            rawText = json.optString("rawText"),
            durationSeconds = json.getLong("durationSeconds"),
            endAtMillis = json.getLong("endAtMillis"),
            source = enumValue(json.optString("source"), TimerSource.MANUAL),
            status = enumValue(json.optString("status"), RecordStatus.ACTIVE),
            reminderEnabled = json.optBoolean("reminderEnabled", true),
            leadTimesMinutes = (0 until leadTimes.length()).map { leadTimes.getInt(it) }.ifEmpty { listOf(0) },
            createdAtMillis = json.optLong("createdAtMillis"),
            updatedAtMillis = json.optLong("updatedAtMillis"),
        )
    }

    private inline fun <reified T : Enum<T>> enumValue(name: String, fallback: T): T =
        runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)

    private companion object {
        const val PREFS_NAME = "coc_plus_records"
        const val KEY_RECORDS = "records"
    }
}
