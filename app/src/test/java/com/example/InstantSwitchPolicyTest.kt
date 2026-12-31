package com.example

import com.example.data.InstantSwitchPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstantSwitchPolicyTest {
    @Test fun urlFreshWithinTtl() {
        assertTrue(InstantSwitchPolicy.isUrlFresh(1_000L, 1_000L + 60_000L))
        assertFalse(InstantSwitchPolicy.isUrlFresh(1_000L, 1_000L + InstantSwitchPolicy.URL_CACHE_TTL_MS))
        assertFalse(InstantSwitchPolicy.isUrlFresh(2_000L, 1_000L))
    }

    @Test fun tickerBlockedDuringSeekFlight() {
        // Seeking to 120s, ticker still reports old 30s -> must not overwrite.
        assertFalse(InstantSwitchPolicy.acceptTickerPosition(120, 10_000L, 30, 10_500L))
        // Landed near target -> accept.
        assertTrue(InstantSwitchPolicy.acceptTickerPosition(120, 10_000L, 119, 10_500L))
        // Timeout -> accept whatever the player reports.
        assertTrue(InstantSwitchPolicy.acceptTickerPosition(120, 10_000L, 30, 12_500L))
        // No seek in flight -> always accept.
        assertTrue(InstantSwitchPolicy.acceptTickerPosition(null, 0L, 30, 10_500L))
    }
}
