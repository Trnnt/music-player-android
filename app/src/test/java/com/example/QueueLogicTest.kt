package com.example

import com.example.data.QueueLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueLogicTest {

    @Test fun sequentialNext() {
        assertEquals(1, QueueLogic.nextIndex(5, 0, shuffle = false, repeatMode = 0, isAuto = true))
        assertEquals(4, QueueLogic.nextIndex(5, 3, shuffle = false, repeatMode = 0, isAuto = false))
    }

    @Test fun repeatOffStopsAtEndOnAuto() {
        assertNull(QueueLogic.nextIndex(5, 4, shuffle = false, repeatMode = 0, isAuto = true))
    }

    @Test fun manualNextWrapsAtEnd() {
        assertEquals(0, QueueLogic.nextIndex(5, 4, shuffle = false, repeatMode = 0, isAuto = false))
    }

    @Test fun repeatAllWrapsOnAuto() {
        assertEquals(0, QueueLogic.nextIndex(5, 4, shuffle = false, repeatMode = 1, isAuto = true))
    }

    @Test fun repeatOneReplaysOnAutoOnly() {
        assertEquals(2, QueueLogic.nextIndex(5, 2, shuffle = false, repeatMode = 2, isAuto = true))
        assertEquals(3, QueueLogic.nextIndex(5, 2, shuffle = false, repeatMode = 2, isAuto = false))
    }

    @Test fun shuffleNeverRepeatsCurrent() {
        val random = Random(42)
        repeat(200) {
            val next = QueueLogic.nextIndex(6, 3, shuffle = true, repeatMode = 0, isAuto = true, random = random)
            assertTrue(next != null && next != 3 && next in 0 until 6)
        }
    }

    @Test fun emptyAndInvalidAreSafe() {
        assertNull(QueueLogic.nextIndex(0, 0, shuffle = false, repeatMode = 0, isAuto = true))
        assertEquals(0, QueueLogic.nextIndex(5, -1, shuffle = false, repeatMode = 0, isAuto = true))
        assertNull(QueueLogic.prevIndex(0, 0, shuffle = false))
    }

    @Test fun sequentialPrevWraps() {
        assertEquals(4, QueueLogic.prevIndex(5, 0, shuffle = false))
        assertEquals(1, QueueLogic.prevIndex(5, 2, shuffle = false))
    }

    @Test fun repeatCycle() {
        assertEquals(1, QueueLogic.nextRepeatMode(0))
        assertEquals(2, QueueLogic.nextRepeatMode(1))
        assertEquals(0, QueueLogic.nextRepeatMode(2))
    }

    @Test fun abLoopCycle() {
        assertEquals(10 to null, QueueLogic.cycleAbLoop(null, null, 10))
        assertEquals(10 to 25, QueueLogic.cycleAbLoop(10, null, 25))
        assertEquals(null to null, QueueLogic.cycleAbLoop(10, 25, 30))
        // Second tap too close re-marks A instead of a useless 1s loop.
        assertEquals(11 to null, QueueLogic.cycleAbLoop(10, null, 11))
    }
}

class PlaybackGateTest {

    @Test fun latestRequestIsCurrent() {
        assertTrue(com.example.data.PlaybackGate.isCurrent(3, 3))
    }

    @Test fun staleLocalPrepareCannotStartUnderNewerOnlineSong() {
        // Local song requested at generation 1, online at generation 2.
        // The local prepare finishing late must never start.
        assertEquals(false, com.example.data.PlaybackGate.shouldStart(
            captured = 1, current = 2, wantsPlaying = true, remoteOwner = false))
        assertEquals(true, com.example.data.PlaybackGate.shouldStart(
            captured = 2, current = 2, wantsPlaying = true, remoteOwner = false))
    }

    @Test fun pausedOrRemoteOwnedNeverStarts() {
        assertEquals(false, com.example.data.PlaybackGate.shouldStart(
            captured = 2, current = 2, wantsPlaying = false, remoteOwner = false))
        assertEquals(false, com.example.data.PlaybackGate.shouldStart(
            captured = 2, current = 2, wantsPlaying = true, remoteOwner = true))
    }

    @Test fun hasAutoNextEndOfList() {
        // Last song, repeat off, empty queue: play to natural end.
        assertFalse(QueueLogic.hasAutoNext(5, 4, shuffle = false, repeatMode = 0, queueNotEmpty = false))
        assertTrue(QueueLogic.hasAutoNext(5, 3, shuffle = false, repeatMode = 0, queueNotEmpty = false))
        assertTrue(QueueLogic.hasAutoNext(5, 4, shuffle = false, repeatMode = 1, queueNotEmpty = false))
        assertTrue(QueueLogic.hasAutoNext(5, 4, shuffle = false, repeatMode = 2, queueNotEmpty = false))
        assertTrue(QueueLogic.hasAutoNext(5, 4, shuffle = true, repeatMode = 0, queueNotEmpty = false))
        assertTrue(QueueLogic.hasAutoNext(1, 0, shuffle = false, repeatMode = 0, queueNotEmpty = true))
        assertFalse(QueueLogic.hasAutoNext(0, -1, shuffle = false, repeatMode = 0, queueNotEmpty = false))
    }
}
