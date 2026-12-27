package ru.nya.nyeios.data.share

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import ru.nya.nyeios.data.history.ScoreHistoryCodec

/**
 * Внешний конверт передачи: `{"schema":1,"app":"NyEIOS","exportedAt":...,
 * "schedule":{...}?,"scoreHistory":{...}?}`.
 *
 * Вложенные объекты — существующие wire-форматы [ScheduleShareCodec] и [ScoreHistoryCodec].
 */
data class SharePayload(
    val exportedAtMs: Long,
    val schedule: ScheduleShareCodec.ExportPayload?,
    val scoreHistory: ScoreHistoryCodec.ExportPayload?
)

object SharePayloadCodec {

    const val SCHEMA_VERSION = 1
    const val APP_NAME = "NyEIOS"

    private val gson = Gson()

    fun encode(payload: SharePayload): String {
        val root = JsonObject()
        root.addProperty("schema", SCHEMA_VERSION)
        root.addProperty("app", APP_NAME)
        root.addProperty("exportedAt", payload.exportedAtMs)
        payload.schedule?.let {
            root.add("schedule", JsonParser.parseString(ScheduleShareCodec.encode(it)))
        }
        payload.scoreHistory?.let {
            root.add("scoreHistory", JsonParser.parseString(ScoreHistoryCodec.encode(it)))
        }
        return gson.toJson(root)
    }

    fun decode(json: String): SharePayload? {
        if (json.isBlank()) return null
        val parsed = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return null
        val root = parsed.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val schema = root.get("schema")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asInt ?: return null
        if (schema != SCHEMA_VERSION) return null
        val app = root.get("app")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString ?: return null
        if (app != APP_NAME) return null
        val exportedAt = root.get("exportedAt")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asLong ?: 0L

        val scheduleEl = root.get("schedule")?.takeIf { !it.isJsonNull }
        val schedule = if (scheduleEl != null) {
            ScheduleShareCodec.decode(gson.toJson(scheduleEl)) ?: return null
        } else null

        val historyEl = root.get("scoreHistory")?.takeIf { !it.isJsonNull }
        val scoreHistory = if (historyEl != null) {
            ScoreHistoryCodec.decode(gson.toJson(historyEl)) ?: return null
        } else null

        if (schedule == null && scoreHistory == null) return null
        return SharePayload(
            exportedAtMs = exportedAt,
            schedule = schedule,
            scoreHistory = scoreHistory
        )
    }
}
