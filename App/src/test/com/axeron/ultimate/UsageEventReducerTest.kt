package com.axeron.ultimate

import com.axeron.ultimate.tracking.TrackerState
import com.axeron.ultimate.tracking.UsageEventReducer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class UsageEventReducerTest {
    private val resumed = 1
    private val paused = 2

    @Test fun robloxForegroundStartsSession() {
        val (state, action) = UsageEventReducer.reduce(TrackerState(), "com.roblox.client", resumed, resumed, paused, 10_000L)
        assertEquals("com.roblox.client", state.activePackage)
        assertEquals("com.roblox.client", action.startPackage)
        assertEquals("Roblox", action.startLabel)
        assertEquals(10_000L, action.startAt)
    }

    @Test fun anotherPackageForegroundClosesGameSession() {
        val initial = TrackerState("com.roblox.client", 41L)
        val (state, action) = UsageEventReducer.reduce(initial, "com.android.launcher", resumed, resumed, paused, 20_000L)
        assertNull(state.activePackage)
        assertEquals(41L, action.finishSessionId)
        assertEquals(20_000L, action.finishAt)
    }

    @Test fun gamePauseClosesOnlyMatchingActiveSession() {
        val initial = TrackerState("com.mobile.legends", 52L)
        val (state, action) = UsageEventReducer.reduce(initial, "com.mobile.legends", paused, resumed, paused, 30_000L)
        assertNull(state.activeSessionId)
        assertEquals(52L, action.finishSessionId)
    }

    @Test fun duplicateResumeDoesNotStartSecondSession() {
        val initial = TrackerState("com.roblox.client", 61L)
        val (_, action) = UsageEventReducer.reduce(initial, "com.roblox.client", resumed, resumed, paused, 40_000L)
        assertNull(action.startPackage)
        assertNull(action.finishSessionId)
    }

    @Test fun unrelatedPauseDoesNotChangeGameState() {
        val initial = TrackerState("com.roblox.client", 77L)
        val (state, action) = UsageEventReducer.reduce(initial, "com.android.systemui", paused, resumed, paused, 50_000L)
        assertEquals(initial, state)
        assertNull(action.finishSessionId)
    }
}
