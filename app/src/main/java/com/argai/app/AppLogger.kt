
package com.argai.app

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {

    enum class Level {
        DEBUG,
        INFO,
        WARNING,
        ERROR
    }

    data class LogEntry(
        val timestamp: Long,
        val level: Level,
        val tag: String,
        val message: String
    )

    private const val PREFS = "arg_ai_logs"
    private const val KEY_LOGS = "entries"
    private const val MAX_ENTRIES = 300

    private val entries = mutableListOf<LogEntry>()

    @Synchronized
    private fun load(context: Context) {
        if (entries.isNotEmpty()) return

        val raw = context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).getString(KEY_LOGS, "[]") ?: "[]"

        try {
            val array = JSONArray(raw)

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)

                entries.add(
                    LogEntry(
                        timestamp = item.optLong("timestamp"),
                        level = Level.valueOf(
                            item.optString("level", "INFO")
                        ),
                        tag = item.optString("tag"),
                        message = item.optString("message")
                    )
                )
            }
        } catch (_: Exception) {
            entries.clear()
        }
    }

    @Synchronized
    private fun persist(context: Context) {
        val array = JSONArray()

        entries.forEach { entry ->
            val item = JSONObject()

            item.put("timestamp", entry.timestamp)
            item.put("level", entry.level.name)
            item.put("tag", entry.tag)
            item.put("message", entry.message)

            array.put(item)
        }

        context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).edit()
            .putString(KEY_LOGS, array.toString())
            .apply()
    }

    private fun write(
        context: Context?,
        level: Level,
        tag: String,
        message: String
    ) {
        val safeTag = tag.take(50)
        val safeMessage = message.take(2000)

        when (level) {
            Level.DEBUG -> Log.d(safeTag, safeMessage)
            Level.INFO -> Log.i(safeTag, safeMessage)
            Level.WARNING -> Log.w(safeTag, safeMessage)
            Level.ERROR -> Log.e(safeTag, safeMessage)
        }

        if (context == null) return

        synchronized(this) {
            load(context)

            entries.add(
                LogEntry(
                    timestamp = System.currentTimeMillis(),
                    level = level,
                    tag = safeTag,
                    message = safeMessage
                )
            )

            while (entries.size > MAX_ENTRIES) {
                entries.removeAt(0)
            }

            persist(context)
        }
    }

    fun debug(context: Context?, tag: String, message: String) {
        write(context, Level.DEBUG, tag, message)
    }

    fun info(context: Context?, tag: String, message: String) {
        write(context, Level.INFO, tag, message)
    }

    fun warning(context: Context?, tag: String, message: String) {
        write(context, Level.WARNING, tag, message)
    }

    fun error(context: Context?, tag: String, message: String) {
        write(context, Level.ERROR, tag, message)
    }

    fun getLogs(context: Context): List<LogEntry> {
        synchronized(this) {
            load(context)
            return entries.toList()
        }
    }

    fun getLogs(
        context: Context,
        level: Level
    ): List<LogEntry> {
        return getLogs(context).filter { it.level == level }
    }

    fun clear(context: Context) {
        synchronized(this) {
            entries.clear()

            context.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
            ).edit()
                .remove(KEY_LOGS)
                .apply()
        }
    }

    fun exportLogs(context: Context): String {
        val formatter = SimpleDateFormat(
            "yyyy-MM-dd HH:mm:ss",
            Locale.getDefault()
        )

        return buildString {
            appendLine("ARG AI - REGISTRO DEL SISTEMA")
            appendLine()

            getLogs(context).forEach { entry ->
                val date = formatter.format(
                    Date(entry.timestamp)
                )

                appendLine(
                    "[$date] [${entry.level}] [${entry.tag}]"
                )
                appendLine(entry.message)
                appendLine()
            }
        }
    }
}
