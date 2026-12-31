package com.example.data

import android.content.Context

/**
 * First-run onboarding state (Phase 3). Shown once per onboarding
 * version; bumping [CURRENT_VERSION] re-shows it once after an update
 * that adds something worth explaining. Pure decision logic is kept
 * separate from storage so it is unit-testable without Android.
 */
object OnboardingStore {
    const val CURRENT_VERSION = 1
    private const val PREFS = "muzik_onboarding"
    private const val KEY_SEEN_VERSION = "seen_version"

    /** Pure: show when the user has not seen this onboarding version. */
    fun shouldShow(seenVersion: Int, currentVersion: Int = CURRENT_VERSION): Boolean =
        seenVersion < currentVersion

    /** Pure: page index after Next, clamped to the last page. */
    fun nextPage(page: Int, pageCount: Int): Int =
        if (pageCount <= 0) 0 else (page + 1).coerceAtMost(pageCount - 1)

    /** Pure: true when Next should finish instead of advancing. */
    fun isLastPage(page: Int, pageCount: Int): Boolean =
        pageCount <= 0 || page >= pageCount - 1

    fun shouldShow(context: Context): Boolean =
        shouldShow(
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_SEEN_VERSION, 0)
        )

    fun markSeen(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SEEN_VERSION, CURRENT_VERSION).apply()
    }
}
