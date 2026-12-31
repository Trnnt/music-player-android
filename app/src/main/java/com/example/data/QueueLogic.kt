package com.example.data

import kotlin.random.Random

/**
 * Pure playback-order decisions, extracted so they are unit-testable.
 * Repeat modes: 0 = off, 1 = repeat all, 2 = repeat one.
 * Sequential order is the default; shuffle only when explicitly enabled.
 */
object QueueLogic {

    /** Index to play on "next", or null to stop (repeat off, end of list, auto). */
    fun nextIndex(
        size: Int,
        current: Int,
        shuffle: Boolean,
        repeatMode: Int,
        isAuto: Boolean,
        random: Random = Random.Default
    ): Int? {
        if (size <= 0) return null
        if (current !in 0 until size) return 0
        if (isAuto && repeatMode == 2) return current
        if (shuffle && size > 1) {
            var next = random.nextInt(size)
            while (next == current) next = random.nextInt(size)
            return next
        }
        if (current >= size - 1) {
            // End of list: auto-advance stops when repeat is off;
            // a manual next tap wraps (user intent).
            return if (isAuto && repeatMode == 0) null else 0
        }
        return current + 1
    }

    /** Index to play on "previous" without shuffle history. */
    fun prevIndex(
        size: Int,
        current: Int,
        shuffle: Boolean,
        random: Random = Random.Default
    ): Int? {
        if (size <= 0) return null
        if (current !in 0 until size) return 0
        if (shuffle && size > 1) {
            var prev = random.nextInt(size)
            while (prev == current) prev = random.nextInt(size)
            return prev
        }
        return (current - 1 + size) % size
    }

    /**
     * Will auto-advance actually start another (or repeat) song?
     * False only at end-of-list with repeat off and an empty Up Next
     * queue — there the current song must play to its natural end
     * instead of being cut by the crossfade trigger.
     */
    fun hasAutoNext(
        size: Int, current: Int, shuffle: Boolean,
        repeatMode: Int, queueNotEmpty: Boolean
    ): Boolean {
        if (queueNotEmpty) return true
        if (size <= 0) return false
        if (repeatMode != 0) return true
        if (shuffle && size > 1) return true
        return current in 0 until size - 1
    }

    /** Repeat button cycle: off -> all -> one -> off. */
    fun nextRepeatMode(current: Int): Int = when (current) {
        0 -> 1
        1 -> 2
        else -> 0
    }

    /**
     * A-B loop tap decision. Returns (start, end) after the tap.
     * Tap 1 marks A, tap 2 (>1s later) marks B, tap 3 clears.
     * A second tap too close to A re-marks A instead of a useless loop.
     */
    fun cycleAbLoop(start: Int?, end: Int?, nowSec: Int): Pair<Int?, Int?> = when {
        start == null -> nowSec to null
        end == null -> if (nowSec > start + 1) start to nowSec else nowSec to null
        else -> null to null
    }
}

/**
 * Single-owner gate for the one audio engine (v1.5.1 ghost-playback fix).
 *
 * Every play request bumps a generation counter. Async work (stream-URL
 * resolution, MediaPlayer prepare) captures its generation and may only
 * create/start a player while it is still the latest request. Without
 * this, a slow local prepare could finish after the user switched to an
 * online song, start playing, and lose its reference when the online
 * player overwrote it — two songs at once, one of them unstoppable.
 */
object PlaybackGate {

    /** True while [captured] is still the newest play request. */
    fun isCurrent(captured: Int, current: Int): Boolean = captured == current

    /**
     * May a prepared player actually start making sound? Only if it is
     * still the latest request, the user still wants playback, and no
     * Bridge device owns the audio.
     */
    fun shouldStart(
        captured: Int,
        current: Int,
        wantsPlaying: Boolean,
        remoteOwner: Boolean
    ): Boolean = isCurrent(captured, current) && wantsPlaying && !remoteOwner
}


/** v1.7.1: stream-URL cache freshness + seek-position gating (pure, tested). */
object InstantSwitchPolicy {
    const val URL_CACHE_TTL_MS = 5 * 60 * 1000L
    fun isUrlFresh(cachedAtMs: Long, nowMs: Long): Boolean =
        nowMs - cachedAtMs in 0 until URL_CACHE_TTL_MS

    /**
     * While a seek is in flight the 500ms ticker must not overwrite the
     * target with the player's old position (that read as sound/UI delay).
     * Accept ticker position once it lands near the target or after timeout.
     */
    fun acceptTickerPosition(
        seekTargetSec: Int?, seekStartedAtMs: Long, tickerPosSec: Int, nowMs: Long
    ): Boolean {
        if (seekTargetSec == null) return true
        if (kotlin.math.abs(tickerPosSec - seekTargetSec) <= 1) return true
        return nowMs - seekStartedAtMs > 2_000L
    }
}
