package io.github.pintofi.beanbook.app

import androidx.activity.BackEventCompat
import org.junit.Assert.assertEquals
import org.junit.Test

class BackDistanceTest {
    private fun drawn(x: Float, edge: Int = BackEventCompat.EDGE_LEFT) =
        BackEventCompat(x, 0f, 0.7f, edge).drawnAcross(WIDTH, SLOP)

    @Test fun theFirstStretchFromTheEdgeMovesNothing() {
        assertEquals(0f, drawn(SLOP), 0f)
        assertEquals(0f, drawn(WIDTH - SLOP, BackEventCompat.EDGE_RIGHT), 0f)
    }

    @Test fun pastItThePageCatchesUpWithTheFinger() {
        assertEquals(0.5f, drawn(550f), 0.001f)
        assertEquals(1f, drawn(WIDTH.toFloat()), 0.001f)
    }

    @Test fun theSystemsProgressStandsInWithoutAPosition() {
        assertEquals(0.7f, drawn(0f), 0.001f)
    }

    @Test fun belowTheTriggerThePageOnlyStirs() {
        assertEquals(0f, backStir(0f), 0f)
        assertEquals(BACK_STIR, backStir(BACK_TRIGGER), 0.0001f)
        // Three quarters of the stir by half way to the trigger, and no more after it.
        assertEquals(BACK_STIR * 0.75f, backStir(BACK_TRIGGER / 2), 0.0001f)
        assertEquals(BACK_STIR, backStir(1f), 0.0001f)
    }

    private companion object {
        const val WIDTH = 1000
        const val SLOP = 100f
    }
}
