package com.example.data

import android.content.Context
import android.content.Intent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local crash/error log. No analytics, nothing leaves the device unless
 * the user explicitly shares it from Profile. Makes failures visible
 * instead of "nothing happening".
 */
object CrashLog {
    private const val FILE_NAME = "muzik-crash-log.txt"
    private const val MAX_BYTES = 128 * 1024

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                append(appContext, "CRASH on ${thread.name}", throwable)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun log(context: Context, label: String, throwable: Throwable? = null) {
        try {
            append(context.applicationContext, label, throwable)
        } catch (_: Throwable) {
        }
    }

    private fun append(context: Context, label: String, throwable: Throwable?) {
        val file = File(context.filesDir, FILE_NAME)
        if (file.exists() && file.length() > MAX_BYTES) {
            // Keep the newest half so the log never grows unbounded.
            val text = file.readText()
            file.writeText(text.takeLast(MAX_BYTES / 2))
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val entry = buildString {
            append("[$stamp] ").append(label).append('\n')
            if (throwable != null) append(throwable.stackTraceToString()).append('\n')
        }
        file.appendText(entry)
    }

    fun read(context: Context): String {
        val file = File(context.filesDir, FILE_NAME)
        return if (file.exists()) file.readText().ifBlank { "No crashes logged." }
        else "No crashes logged."
    }

    fun hasEntries(context: Context): Boolean {
        val file = File(context.filesDir, FILE_NAME)
        return file.exists() && file.length() > 0
    }

    fun shareIntent(context: Context): Intent {
        val text = read(context).takeLast(50_000)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "MuZik crash log")
            putExtra(Intent.EXTRA_TEXT, text)
        }
    }

    fun clear(context: Context) {
        try {
            File(context.filesDir, FILE_NAME).delete()
        } catch (_: Throwable) {
        }
    }
}
