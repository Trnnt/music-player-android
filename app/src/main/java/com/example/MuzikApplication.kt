package com.example

import android.app.Application
import com.example.data.CrashLog

/** Earliest startup: install global crash handler before any activity. */
class MuzikApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    try { CrashLog.install(this) } catch (_: Throwable) {}
  }
}
