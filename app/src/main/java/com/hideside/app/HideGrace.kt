package com.hideside.app

/**
 * Keeps the cover up briefly when detection says "nothing to hide" while Instagram is still in
 * front. During tab-switch animations Instagram's screen is half old / half new for ~0.3 s, and
 * hiding right away would flash the feed. Leaving Instagram still hides immediately (the service
 * doesn't go through this class for that).
 */
class HideGrace(private val graceMs: Long) {
    private var noneSince = -1L

    /**
     * Detection returned NONE at [now]. Returns how many ms to wait before hiding, or 0 to hide now.
     */
    fun onNothingToHide(now: Long, overlayShowing: Boolean): Long {
        if (!overlayShowing) {
            noneSince = -1L
            return 0
        }
        if (noneSince < 0) noneSince = now
        val left = graceMs - (now - noneSince)
        if (left > 0) return left
        noneSince = -1L
        return 0
    }

    /** Detection found something to hide (or we left Instagram): start fresh next time. */
    fun reset() {
        noneSince = -1L
    }
}
