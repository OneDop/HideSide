package com.hideside.app

import org.junit.Assert.assertEquals
import org.junit.Test

class HideGraceTest {

    @Test fun `waits out the grace period before hiding`() {
        val g = HideGrace(600)
        assertEquals(600L, g.onNothingToHide(now = 1000, overlayShowing = true))
        assertEquals(300L, g.onNothingToHide(now = 1300, overlayShowing = true))
        assertEquals(0L, g.onNothingToHide(now = 1600, overlayShowing = true))
    }

    @Test fun `a block during the grace period cancels the hide`() {
        val g = HideGrace(600)
        g.onNothingToHide(now = 1000, overlayShowing = true)
        g.reset() // new screen needs covering
        // Next NONE starts a fresh grace period instead of hiding immediately.
        assertEquals(600L, g.onNothingToHide(now = 1500, overlayShowing = true))
    }

    @Test fun `nothing to wait for when no overlay is showing`() {
        val g = HideGrace(600)
        assertEquals(0L, g.onNothingToHide(now = 1000, overlayShowing = false))
    }

    @Test fun `after hiding, the next grace period starts fresh`() {
        val g = HideGrace(600)
        g.onNothingToHide(now = 0, overlayShowing = true)
        assertEquals(0L, g.onNothingToHide(now = 700, overlayShowing = true))
        assertEquals(600L, g.onNothingToHide(now = 5000, overlayShowing = true))
    }
}
