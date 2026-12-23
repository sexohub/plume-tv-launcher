package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpringPhysicsTest {
    @Test fun actorConvergesCrisplyAndReactorOvershoots() {
        val actor = SpringState(0f, 0f)
        val reactor = SpringState(0f, 0f)
        var reactorPeak = 0f
        repeat(180) {
            actor.step(1f, MaterialMotion.ACTOR_SPRING, 1f / 60f)
            reactor.step(1f, MaterialMotion.REACTOR_SPRING, 1f / 60f)
            if (reactor.value > reactorPeak) reactorPeak = reactor.value
        }
        assertEquals(1f, actor.value, 0.001f)
        assertEquals(1f, reactor.value, 0.001f)
        assertTrue("expected bouncy reactor overshoot, got $reactorPeak", reactorPeak > 1.1f)
    }

    @Test fun travelMergeIsZeroAtRestAndPeaksMidFlight() {
        assertEquals(0f, travelMergeDp(0f, 60f), 0f)
        assertEquals(0f, travelMergeDp(1f, 60f), 0f)
        assertEquals(60f, travelMergeDp(0.5f, 60f), 0.001f)
        assertEquals(0f, travelMergeDp(-0.2f, 60f), 0f)
        assertEquals(0f, travelMergeDp(1.5f, 60f), 0f)
    }

    @Test fun expansionPhasesStaySynced() {
        val rest = choreographExpansion(0f)
        assertEquals(0f, rest.contentAlpha, 0f)
        assertEquals(0f, rest.widen, 0f)
        assertEquals(1f, rest.shrink, 0f)
        assertEquals(0f, rest.travel, 0f)

        val mid = choreographExpansion(0.5f)
        assertEquals(0f, mid.contentAlpha, 0f)
        assertEquals(1f, mid.travel, 0.001f)

        val open = choreographExpansion(1f)
        assertEquals(1f, open.contentAlpha, 0.001f)
        assertEquals(1f, open.widen, 0.001f)
        assertEquals(0f, open.shrink, 0.001f)
        assertEquals(0f, open.travel, 0.001f)
    }

    @Test fun pressedCornerInterpolatesAndClamps() {
        assertEquals(8f, materialPressedCornerDp(16f), 0.001f)
        assertEquals(8f, materialPressedCornerDp(32f), 0.001f)
        assertEquals(12f, materialPressedCornerDp(40f), 0.001f)
        assertEquals(14f, materialPressedCornerDp(48f), 0.001f)
        assertEquals(16f, materialPressedCornerDp(56f), 0.001f)
        assertEquals(20f, materialPressedCornerDp(96f), 0.001f)
        assertEquals(24f, materialPressedCornerDp(136f), 0.001f)
        assertEquals(24f, materialPressedCornerDp(300f), 0.001f)
    }
}
