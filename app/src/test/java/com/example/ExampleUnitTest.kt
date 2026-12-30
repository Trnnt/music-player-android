package com.example

import com.example.data.QueueLogic
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test fun repeatCycleIsStable() {
        var mode = 0
        repeat(3) { mode = QueueLogic.nextRepeatMode(mode) }
        assertEquals(0, mode)
    }
}
