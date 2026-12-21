package vn.post247.autohelper

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class RunHistoryEntry(
    val id: String,
    val baseCode: String,
    val totalPackages: Int,
    val enteredCount: Int,
    val separator: String,
    val startIndex: Int,
    val status: String, // "running" | "completed" | "stopped"
    val note: String,
    val createdAt: String,
    val lastEnteredCode: String,
    val durationMs: Long
)

data class AppSettings(
    val targetPackage: String = "com.post247.m247postman",
    val separator: String = "/",
    val startIndex: Int = 2,
    val delayAfterInputMs: Long = 350L,
    val delayAfterPlusMs: Long = 500L,
    val delayBetweenItemsMs: Long = 300L,
    val useCoordinatesOnly: Boolean = false,
    val autoOpenTarget: Boolean = true,
    val pauseOnLeaveTarget: Boolean = true,
    val inputXPct: Float = 45.0f,
    val inputYPct: Float = 13.1f,
    val plusXPct: Float = 92.6f,
    val plusYPct: Float = 13.1f
)

class HistoryRepository(context: Context) {
    private val prefs = context.getSharedPreferences("post247_auto_store", Context.MODE_PRIVATE)
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("vi", "VN"))

    fun loadSettings(): AppSettings {
        return AppSettings(
            targetPackage = prefs.getString("targetPackage", "com.post247.m247postman") ?: "com.post247.m247postman",
            separator = prefs.getString("separator", "/") ?: "/",
            startIndex = prefs.getInt("startIndex", 2),
            delayAfterInputMs = prefs.getLong("delayAfterInputMs", 350L),
            delayAfterPlusMs = prefs.getLong("delayAfterPlusMs", 500L),
            delayBetweenItemsMs = prefs.getLong("delayBetweenItemsMs", 300L),
            useCoordinatesOnly = prefs.getBoolean("useCoordinatesOnly", false),
            autoOpenTarget = prefs.getBoolean("autoOpenTarget", true),
            pauseOnLeaveTarget = prefs.getBoolean("pauseOnLeaveTarget", true),
            inputXPct = prefs.getFloat("inputXPct", 45.0f),
            inputYPct = prefs.getFloat("inputYPct", 13.1f),
            plusXPct = prefs.getFloat("plusXPct", 92.6f),
            plusYPct = prefs.getFloat("plusYPct", 13.1f)
        )
    }

    fun saveSettings(s: AppSettings) {
        prefs.edit()
            .putString("targetPackage", s.targetPackage)
            .putString("separator", s.separator)
            .putInt("startIndex", s.startIndex)
            .putLong("delayAfterInputMs", s.delayAfterInputMs)
            .putLong("delayAfterPlusMs", s.delayAfterPlusMs)
            .putLong("delayBetweenItemsMs", s.delayBetweenItemsMs)
            .putBoolean("useCoordinatesOnly", s.useCoordinatesOnly)
            .putBoolean("autoOpenTarget", s.autoOpenTarget)
            .putBoolean("pauseOnLeaveTarget", s.pauseOnLeaveTarget)
            .putFloat("inputXPct", s.inputXPct)
            .putFloat("inputYPct", s.inputYPct)
            .putFloat("plusXPct", s.plusXPct)
            .putFloat("plusYPct", s.plusYPct)
            .apply()
    }

    fun createEntry(
        baseCode: String,
        totalPackages: Int,
        separator: String,
        startIndex: Int,
        note: String,
        initialEntered: Int = 0
    ): RunHistoryEntry {
        val entry = RunHistoryEntry(
            id = UUID.randomUUID().toString(),
            baseCode = baseCode,
            totalPackages = totalPackages,
            enteredCount = initialEntered,
            separator = separator,
            startIndex = startIndex,
            status = "running",
            note = note,
            createdAt = dateFmt.format(Date()),
            lastEnteredCode = "",
            durationMs = 0L
        )
        val list = getAll().toMutableList()
        list.add(0, entry)
        saveAll(list.take(300))
        return entry
    }

    fun updateEntry(
        id: String,
        enteredCount: Int,
        lastEnteredCode: String,
        status: String,
        durationMs: Long
    ) {
        val list = getAll().toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(
                enteredCount = enteredCount,
                lastEnteredCode = lastEnteredCode,
                status = status,
                durationMs = durationMs
            )
            saveAll(list)
        }
    }

    fun deleteEntry(id: String) {
        val list = getAll().filterNot { it.id == id }
        saveAll(list)
    }

    fun clearAll() {
        prefs.edit().remove("history_json").apply()
    }

    fun getAll(): List<RunHistoryEntry> {
        val raw = prefs.getString("history_json", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            val result = ArrayList<RunHistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                result.add(
                    RunHistoryEntry(
                        id = o.optString("id"),
                        baseCode = o.optString("baseCode"),
                        totalPackages = o.optInt("totalPackages", 1),
                        enteredCount = o.optInt("enteredCount", 0),
                        separator = o.optString("separator", "/"),
                        startIndex = o.optInt("startIndex", 2),
                        status = o.optString("status", "stopped"),
                        note = o.optString("note", ""),
                        createdAt = o.optString("createdAt", ""),
                        lastEnteredCode = o.optString("lastEnteredCode", ""),
                        durationMs = o.optLong("durationMs", 0L)
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAll(list: List<RunHistoryEntry>) {
        val arr = JSONArray()
        for (e in list) {
            val o = JSONObject()
                .put("id", e.id)
                .put("baseCode", e.baseCode)
                .put("totalPackages", e.totalPackages)
                .put("enteredCount", e.enteredCount)
                .put("separator", e.separator)
                .put("startIndex", e.startIndex)
                .put("status", e.status)
                .put("note", e.note)
                .put("createdAt", e.createdAt)
                .put("lastEnteredCode", e.lastEnteredCode)
                .put("durationMs", e.durationMs)
            arr.put(o)
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }
}
