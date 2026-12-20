package com.axeron.ultimate.tracking

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.axeron.ultimate.data.GameSession

class SessionStore(context: Context) : SQLiteOpenHelper(context, "axeron_sessions.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE sessions (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "package_name TEXT NOT NULL," +
                "game_name TEXT NOT NULL," +
                "start_ms INTEGER NOT NULL," +
                "end_ms INTEGER," +
                "interrupted INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL("CREATE INDEX sessions_start_idx ON sessions(start_ms DESC)")
        db.execSQL("CREATE UNIQUE INDEX sessions_package_start_unique ON sessions(package_name, start_ms)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the initial schema. Future upgrades must use explicit migrations.
    }

    @Synchronized
    fun start(packageName: String, gameName: String, startMs: Long): Long {
        val db = writableDatabase
        db.query("sessions", arrayOf("id"), "package_name=? AND start_ms=?", arrayOf(packageName, startMs.toString()), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) {
                val existingId = cursor.getLong(0)
                val reopen = ContentValues().apply {
                    put("game_name", gameName)
                    putNull("end_ms")
                    put("interrupted", 0)
                }
                db.update("sessions", reopen, "id=?", arrayOf(existingId.toString()))
                return existingId
            }
        }
        val values = ContentValues().apply {
            put("package_name", packageName)
            put("game_name", gameName)
            put("start_ms", startMs)
            putNull("end_ms")
            put("interrupted", 0)
        }
        return db.insertOrThrow("sessions", null, values)
    }

    @Synchronized
    fun finish(id: Long, endMs: Long, interrupted: Boolean = false) {
        val values = ContentValues().apply {
            put("end_ms", endMs.coerceAtLeast(0L))
            put("interrupted", if (interrupted) 1 else 0)
        }
        writableDatabase.update("sessions", values, "id=? AND end_ms IS NULL", arrayOf(id.toString()))
    }

    @Synchronized
    fun closeDangling(lastHeartbeatMs: Long) {
        val values = ContentValues().apply {
            put("end_ms", lastHeartbeatMs.coerceAtLeast(0L))
            put("interrupted", 1)
        }
        writableDatabase.update("sessions", values, "end_ms IS NULL", null)
    }

    @Synchronized
    fun recent(limit: Int = 50): List<GameSession> {
        val result = mutableListOf<GameSession>()
        readableDatabase.query(
            "sessions", arrayOf("id", "package_name", "game_name", "start_ms", "end_ms", "interrupted"),
            null, null, null, null, "start_ms DESC", limit.coerceIn(1, 500).toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += GameSession(
                    id = cursor.getLong(0),
                    packageName = cursor.getString(1),
                    gameName = cursor.getString(2),
                    startMs = cursor.getLong(3),
                    endMs = if (cursor.isNull(4)) null else cursor.getLong(4),
                    interrupted = cursor.getInt(5) != 0
                )
            }
        }
        return result
    }

    @Synchronized
    fun totalsSince(startMs: Long): Map<String, Long> {
        val totals = mutableMapOf<String, Long>()
        readableDatabase.rawQuery(
            "SELECT game_name, SUM(COALESCE(end_ms, ?) - start_ms) FROM sessions WHERE start_ms >= ? GROUP BY game_name",
            arrayOf(System.currentTimeMillis().toString(), startMs.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) totals[cursor.getString(0)] = cursor.getLong(1).coerceAtLeast(0L)
        }
        return totals
    }

    /** Clears completed history but preserves a live session so tracking can continue safely. */
    @Synchronized
    fun clearClosed() { writableDatabase.delete("sessions", "end_ms IS NOT NULL", null) }
}
