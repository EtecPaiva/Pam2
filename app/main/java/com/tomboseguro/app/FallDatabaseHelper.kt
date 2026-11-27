package com.tomboseguro.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class FallDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE $TABLE_EVENTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp_ms INTEGER NOT NULL,
                event_type TEXT NOT NULL,
                peak_g REAL NOT NULL,
                free_fall_ms INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Nenhuma migração necessária na versão inicial.
    }

    fun insertEvent(timestampMs: Long, type: String, peakG: Double, freeFallMs: Long): Long {
        val values = ContentValues().apply {
            put("timestamp_ms", timestampMs)
            put("event_type", type)
            put("peak_g", peakG)
            put("free_fall_ms", freeFallMs)
        }
        return writableDatabase.insert(TABLE_EVENTS, null, values)
    }

    fun getRecentEvents(limit: Int = 50): List<FallEvent> {
        val events = mutableListOf<FallEvent>()
        readableDatabase.query(
            TABLE_EVENTS,
            arrayOf("id", "timestamp_ms", "event_type", "peak_g", "free_fall_ms"),
            null,
            null,
            null,
            null,
            "timestamp_ms DESC",
            limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                events.add(
                    FallEvent(
                        id = cursor.getLong(0),
                        timestampMs = cursor.getLong(1),
                        type = cursor.getString(2),
                        peakG = cursor.getDouble(3),
                        freeFallMs = cursor.getLong(4)
                    )
                )
            }
        }
        return events
    }

    fun countDetectedFalls(): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_EVENTS WHERE event_type = ?",
            arrayOf(TYPE_FALL)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    companion object {
        private const val DATABASE_NAME = "tomboseguro.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE_EVENTS = "fall_events"
        const val TYPE_FALL = "QUEDA DETECTADA"
        const val TYPE_TEST = "TESTE MANUAL"
    }
}
