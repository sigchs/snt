package ru.snt.meter

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import org.json.JSONArray
import org.json.JSONObject

data class Reading(
    val plot: String,
    val tariff: Int,          // 1 — однотарифный, 2 — двухтарифный
    val t1: Long?,            // Т1 или показание однотарифного
    val t2: Long?,            // Т2 (null у однотарифного)
    val total: Long?,         // сумма
    val timestamp: Long,
    val manualEdit: Boolean
)

object Repo {
    // Список участков: 0..220, при этом 174 идёт двумя записями.
    val plots: List<String> by lazy {
        buildList {
            for (i in 0..220) {
                if (i == 174) { add("174-1"); add("174.2") } else add(i.toString())
            }
        }
    }

    val readings = mutableStateListOf<Reading>()
    val tariffs = mutableStateMapOf<String, Int>()

    private const val PREFS = "snt_meter"
    private const val KEY_READINGS = "readings"
    private const val KEY_TARIFFS = "tariffs"

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        readings.clear()
        runCatching {
            val arr = JSONArray(p.getString(KEY_READINGS, "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                readings.add(
                    Reading(
                        plot = o.getString("plot"),
                        tariff = o.getInt("tariff"),
                        t1 = o.optLong("t1", -1).takeIf { it >= 0 },
                        t2 = o.optLong("t2", -1).takeIf { it >= 0 },
                        total = o.optLong("total", -1).takeIf { it >= 0 },
                        timestamp = o.getLong("ts"),
                        manualEdit = o.optBoolean("edited", false)
                    )
                )
            }
        }
        tariffs.clear()
        runCatching {
            val o = JSONObject(p.getString(KEY_TARIFFS, "{}"))
            o.keys().forEach { k -> tariffs[k] = o.getInt(k) }
        }
    }

    fun save(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val arr = JSONArray()
        readings.forEach { r ->
            arr.put(
                JSONObject()
                    .put("plot", r.plot).put("tariff", r.tariff)
                    .put("t1", r.t1 ?: -1).put("t2", r.t2 ?: -1)
                    .put("total", r.total ?: -1).put("ts", r.timestamp)
                    .put("edited", r.manualEdit)
            )
        }
        val o = JSONObject()
        tariffs.forEach { (k, v) -> o.put(k, v) }
        p.edit().putString(KEY_READINGS, arr.toString()).putString(KEY_TARIFFS, o.toString()).apply()
    }

    fun latestFor(plot: String): Reading? =
        readings.filter { it.plot == plot }.maxByOrNull { it.timestamp }

    fun addReading(
        context: Context,
        plot: String,
        tariff: Int,
        t1: Long?,
        t2: Long?,
        total: Long?,
        edited: Boolean
    ) {
        readings.add(Reading(plot, tariff, t1, t2, total, System.currentTimeMillis(), edited))
        tariffs[plot] = tariff
        save(context)
    }

    fun update(context: Context, index: Int, t1: Long?, t2: Long?, total: Long?) {
        if (index < 0 || index >= readings.size) return
        val r = readings[index]
        readings[index] = r.copy(t1 = t1, t2 = t2, total = total, manualEdit = true)
        save(context)
    }

    fun delete(context: Context, index: Int) {
        if (index < 0 || index >= readings.size) return
        readings.removeAt(index)
        save(context)
    }
}
