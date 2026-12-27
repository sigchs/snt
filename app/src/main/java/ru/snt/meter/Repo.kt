package ru.snt.meter

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Reading(
    val id: Long,
    val plot: Int,
    val time: Long,
    val tariff: Int,
    val t1: String,
    val t2: String,
    val sum: String,
    val photos: List<String>
)

/** Номер месяца: год*12 + месяц — удобно сравнивать месяцы между собой. */
fun monthKey(time: Long): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = time
    return c.get(Calendar.YEAR) * 12L + c.get(Calendar.MONTH)
}

object Repo {
    const val PLOT_COUNT = 221 // участки 0..220

    /** Храним данные за текущий месяц и два предыдущих. */
    const val MONTHS_TO_KEEP = 3

    private val _readings = mutableStateListOf<Reading>()
    val readings: List<Reading>
        get() = _readings.toList()

    private val tariffPrefs = mutableMapOf<Int, Int>()

    fun load(context: Context) {
        val prefs = context.getSharedPreferences("snt_meter", Context.MODE_PRIVATE)
        if (_readings.isEmpty()) {
            val arr = JSONArray(prefs.getString("readings", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val pa = o.optJSONArray("photos")
                val photos = if (pa != null) (0 until pa.length()).map { pa.getString(it) } else emptyList()
                _readings.add(
                    Reading(
                        id = o.getLong("id"),
                        plot = o.getInt("plot"),
                        time = o.getLong("time"),
                        tariff = o.getInt("tariff"),
                        t1 = o.optString("t1", ""),
                        t2 = o.optString("t2", ""),
                        sum = o.optString("sum", ""),
                        photos = photos
                    )
                )
            }
            _readings.sortByDescending { it.time }
        }
        if (tariffPrefs.isEmpty()) {
            try {
                val tObj = JSONObject(prefs.getString("tariffs", "{}") ?: "{}")
                for (key in tObj.keys()) tariffPrefs[key.toInt()] = tObj.getInt(key)
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    /** Удаляет записи старше трёх месяцев (текущий + два предыдущих остаются). */
    fun cleanup(context: Context) {
        val now = Calendar.getInstance()
        val currentKey = now.get(Calendar.YEAR) * 12L + now.get(Calendar.MONTH)
        val removed = _readings.removeAll { monthKey(it.time) < currentKey - 2 }
        if (removed) save(context)
    }

    fun tariffFor(plot: Int): Int = tariffPrefs[plot] ?: 1

    fun setTariff(plot: Int, tariff: Int) {
        tariffPrefs[plot] = tariff
    }

    fun saveTariffs(context: Context) {
        val obj = JSONObject()
        tariffPrefs.forEach { (k, v) -> obj.put(k.toString(), v) }
        context.getSharedPreferences("snt_meter", Context.MODE_PRIVATE)
            .edit().putString("tariffs", obj.toString()).apply()
    }

    fun add(context: Context, reading: Reading) {
        _readings.add(0, reading)
        save(context)
    }

    /** Правка существующей записи. */
    fun update(context: Context, reading: Reading) {
        val idx = _readings.indexOfFirst { it.id == reading.id }
        if (idx >= 0) {
            _readings[idx] = reading
            save(context)
        }
    }

    fun delete(context: Context, id: Long) {
        _readings.removeAll { it.id == id }
        save(context)
    }

    private fun save(context: Context) {
        val arr = JSONArray()
        for (r in _readings) {
            val o = JSONObject()
            o.put("id", r.id)
            o.put("plot", r.plot)
            o.put("time", r.time)
            o.put("tariff", r.tariff)
            o.put("t1", r.t1)
            o.put("t2", r.t2)
            o.put("sum", r.sum)
            val pa = JSONArray()
            r.photos.forEach { pa.put(it) }
            o.put("photos", pa)
            arr.put(o)
        }
        context.getSharedPreferences("snt_meter", Context.MODE_PRIVATE)
            .edit().putString("readings", arr.toString()).apply()
    }

    fun nextId(): Long = (_readings.maxOfOrNull { it.id } ?: 0L) + 1
}
