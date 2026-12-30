package com.example

import com.example.data.QueueLogic
import org.junit.Assert.assertNull
import org.junit.Test

/** Former template screenshot test, replaced with a real logic check. */
class GreetingScreenshotTest {
    @Test fun repeatOffStopsAtEnd() {
        assertNull(QueueLogic.nextIndex(3, 2, shuffle = false, repeatMode = 0, isAuto = true))
    }
}
