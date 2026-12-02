package app.veyl.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.veyl.core.AppSnapshot
import app.veyl.core.BatterySample
import app.veyl.core.Event
import app.veyl.core.Severity
import app.veyl.work.EventStore
import org.json.JSONArray
import org.json.JSONObject

enum class Filter { ALL, ALERTS, BACKGROUND, PERMISSIONS, APPS }

class VeylDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "veyl.db", null, 1), EventStore {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE events(key TEXT PRIMARY KEY, time INTEGER, severity TEXT, kind TEXT, pkg TEXT, title TEXT, details TEXT)")
        db.execSQL("CREATE INDEX events_time ON events(time)")
        db.execSQL("CREATE TABLE kv(k TEXT PRIMARY KEY, v INTEGER)")
        db.execSQL("CREATE TABLE snapshot(id INTEGER PRIMARY KEY, json TEXT)")
        db.execSQL("CREATE TABLE battery(time INTEGER, level INTEGER, plugged INTEGER, temp REAL)")
        db.execSQL("CREATE INDEX battery_time ON battery(time)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun insertIfNew(events: List<Event>): List<Event> {
        val db = writableDatabase
        val stored = ArrayList<Event>()
        db.beginTransaction()
        try {
            for (e in events) {
                val cv = ContentValues().apply {
                    put("key", e.key); put("time", e.time); put("severity", e.severity.name); put("kind", e.kind)
                    put("pkg", e.pkg); put("title", e.title); put("details", e.details)
                }
                if (db.insertWithOnConflict("events", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L) stored += e
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return stored
    }

    override fun lastSnapshot(): Map<String, AppSnapshot>? =
        readableDatabase.rawQuery("SELECT json FROM snapshot WHERE id=1", null).use { c ->
            // A corrupt snapshot must not stop monitoring: treat it as a first run (new baseline).
            if (!c.moveToFirst()) null else runCatching { decode(c.getString(0)) }.getOrNull()
        }

    override fun saveSnapshot(s: Map<String, AppSnapshot>) {
        writableDatabase.insertWithOnConflict("snapshot", null,
            ContentValues().apply { put("id", 1); put("json", encode(s)) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun getLong(key: String): Long? =
        readableDatabase.rawQuery("SELECT v FROM kv WHERE k=?", arrayOf(key)).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    override fun putLong(key: String, value: Long) {
        writableDatabase.insertWithOnConflict("kv", null, ContentValues().apply { put("k", key); put("v", value) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getFlag(key: String, default: Boolean) = getLong(key)?.let { it != 0L } ?: default
    fun setFlag(key: String, on: Boolean) = putLong(key, if (on) 1 else 0)

    override fun addBatterySample(s: BatterySample) {
        writableDatabase.insert("battery", null, ContentValues().apply {
            put("time", s.time); put("level", s.level); put("plugged", if (s.plugged) 1 else 0); put("temp", s.tempC)
        })
    }

    override fun prune(olderThan: Long) {
        writableDatabase.delete("events", "time < ?", arrayOf(olderThan.toString()))
        writableDatabase.delete("battery", "time < ?", arrayOf(olderThan.toString()))
    }

    fun events(filter: Filter = Filter.ALL, pkg: String? = null, limit: Int = 300): List<Event> {
        val where = buildList {
            when (filter) {
                Filter.ALL -> {}
                Filter.ALERTS -> add("severity='ALERT'")
                Filter.BACKGROUND -> add("kind='access' AND title LIKE '%in the background'")
                Filter.PERMISSIONS -> add("kind IN ('grant','revoke','special_on','special_off')")
                Filter.APPS -> add("kind IN ('install','update','uninstall')")
            }
            if (pkg != null) add("pkg=?")
        }.joinToString(" AND ").ifEmpty { "1=1" }
        return readableDatabase.rawQuery(
            "SELECT time,severity,kind,pkg,title,details,key FROM events WHERE $where ORDER BY time DESC LIMIT $limit",
            if (pkg != null) arrayOf(pkg) else null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(Event(c.getLong(0), Severity.valueOf(c.getString(1)), c.getString(2),
                    c.getString(3), c.getString(4), c.getString(5) ?: "", c.getString(6)))
            }
        }
    }

    fun batterySamples(since: Long): List<BatterySample> =
        readableDatabase.rawQuery("SELECT time,level,plugged,temp FROM battery WHERE time>=? ORDER BY time", arrayOf(since.toString())).use { c ->
            buildList { while (c.moveToNext()) add(BatterySample(c.getLong(0), c.getInt(1), c.getInt(2) == 1, c.getDouble(3))) }
        }

    fun clearHistory() {
        writableDatabase.delete("events", null, null)
        writableDatabase.delete("battery", null, null)
        app.veyl.work.CheckRunner.onHistoryCleared(this, System.currentTimeMillis())
    }

    private fun encode(s: Map<String, AppSnapshot>): String = JSONArray().apply {
        s.values.forEach { a ->
            put(JSONObject().apply {
                put("p", a.pkg); put("l", a.label); put("vn", a.versionName ?: JSONObject.NULL); put("vc", a.versionCode)
                put("i", a.installer ?: JSONObject.NULL); put("g", JSONArray(a.granted.toList())); put("s", JSONArray(a.special.toList()))
            })
        }
    }.toString()

    private fun decode(json: String): Map<String, AppSnapshot> {
        val arr = JSONArray(json)
        return (0 until arr.length()).associate { i ->
            val o = arr.getJSONObject(i)
            fun set(k: String) = o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
            o.getString("p") to AppSnapshot(o.getString("p"), o.getString("l"), o.optString("vn").takeIf { !o.isNull("vn") },
                o.getLong("vc"), o.optString("i").takeIf { !o.isNull("i") }, set("g"), set("s"))
        }
    }

    companion object {
        @Volatile private var instance: VeylDb? = null
        fun get(ctx: Context): VeylDb = instance ?: synchronized(this) { instance ?: VeylDb(ctx.applicationContext).also { instance = it } }
        const val RESPECT_SILENT = "respect_silent"
        const val FAST_MODE = "fast_mode"
    }
}
