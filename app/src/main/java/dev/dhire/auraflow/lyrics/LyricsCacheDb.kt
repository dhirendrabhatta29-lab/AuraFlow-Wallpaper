package dev.dhire.auraflow.lyrics

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import dev.dhire.auraflow.domain.model.LyricLine
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.LyricWord
import org.json.JSONArray
import org.json.JSONObject

class LyricsCacheDb(context: Context) : SQLiteOpenHelper(context, "auraflow_lyrics.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE lyrics_cache (
                track_key TEXT PRIMARY KEY,
                provider_id TEXT NOT NULL,
                is_synced INTEGER NOT NULL,
                payload_json TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS lyrics_cache")
        onCreate(db)
    }

    fun get(trackKey: String): LyricPayload? {
        readableDatabase.query(
            "lyrics_cache",
            arrayOf("provider_id", "is_synced", "payload_json"),
            "track_key = ?",
            arrayOf(trackKey),
            null, null, null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            val provider = cursor.getString(0)
            val synced = cursor.getInt(1) == 1
            val json = cursor.getString(2)
            val lines = deserializeLines(json)
            return LyricPayload(
                trackKey = trackKey,
                providerId = provider,
                lines = lines,
                isSynced = synced
            )
        }
    }

    fun put(payload: LyricPayload) {
        val values = ContentValues().apply {
            put("track_key", payload.trackKey)
            put("provider_id", payload.providerId)
            put("is_synced", if (payload.isSynced) 1 else 0)
            put("payload_json", serializeLines(payload.lines))
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "lyrics_cache",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun clearAll() {
        writableDatabase.delete("lyrics_cache", null, null)
    }

    fun count(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM lyrics_cache", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    private fun serializeLines(lines: List<LyricLine>): String {
        val arr = JSONArray()
        for (l in lines) {
            val obj = JSONObject().apply {
                put("s", l.startMs)
                put("e", l.endMs)
                put("t", l.text)
                if (!l.secondaryText.isNullOrBlank()) put("sub", l.secondaryText)
                if (l.words.isNotEmpty()) {
                    val wArr = JSONArray()
                    for (w in l.words) {
                        wArr.put(JSONObject().apply {
                            put("s", w.startMs)
                            put("e", w.endMs)
                            put("t", w.text)
                        })
                    }
                    put("w", wArr)
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun deserializeLines(raw: String): List<LyricLine> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<LyricLine>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val words = mutableListOf<LyricWord>()
            val wArr = o.optJSONArray("w")
            if (wArr != null) {
                for (j in 0 until wArr.length()) {
                    val wo = wArr.optJSONObject(j) ?: continue
                    words.add(LyricWord(wo.optLong("s"), wo.optLong("e"), wo.optString("t")))
                }
            }
            val sub = o.optString("sub", "").takeIf { it.isNotBlank() }
            out.add(LyricLine(o.optLong("s"), o.optLong("e"), o.optString("t"), words, sub))
        }
        return out
    }
}
