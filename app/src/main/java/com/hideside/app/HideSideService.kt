package com.hideside.app

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent

/**
 * Watches Instagram's screen and covers the Home feed, Reels and Explore with an overlay.
 * Events from other apps are ignored except window changes, which tell us Instagram was left.
 */
class HideSideService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {

    private val handler = Handler(Looper.getMainLooper())
    private val evaluateRunnable = Runnable { evaluate() }
    private val recheckRunnable = Runnable { schedule() }
    private val hideGrace = HideGrace(HIDE_GRACE_MS)

    private var prefs: BlockPrefs? = null
    private var overlay: OverlayController? = null
    private var muter: AudioMuter? = null

    private var scheduled = false
    private var lastRunAt = 0L
    private var lastTarget: BlockTarget? = null
    private var lastDumpSignature = 0
    private var lastDumpAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = BlockPrefs(this).also { it.register(this) }
        overlay = OverlayController(this) { target -> onOverlayButton(target) }
        muter = AudioMuter(this).also { it.setMuted(false) } // undo a mute left by a crash
        Log.i(TAG, "service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val fromInstagram = event.packageName?.toString() == ScreenDetector.INSTAGRAM
        if (fromInstagram || event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            schedule()
        }
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) = schedule()

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(evaluateRunnable)
        handler.removeCallbacks(recheckRunnable)
        handler.removeCallbacks(backCheckRunnable)
        overlay?.hide()
        muter?.setMuted(false)
        prefs?.unregister(this)
        super.onDestroy()
    }

    /** Coalesce the flood of content-changed events into at most one check per THROTTLE_MS. */
    private fun schedule() {
        if (scheduled) return
        scheduled = true
        val wait = (THROTTLE_MS - (SystemClock.uptimeMillis() - lastRunAt)).coerceAtLeast(0)
        handler.postDelayed(evaluateRunnable, wait)
    }

    private fun evaluate() {
        scheduled = false
        lastRunAt = SystemClock.uptimeMillis()
        val overlay = overlay ?: return
        val settings = prefs?.read() ?: return
        try {
            updateCover(overlay, settings)
        } finally {
            // Sound follows the cover: muted exactly while something is hidden.
            muter?.setMuted(settings.muteWhileHidden && overlay.isShowing)
        }
    }

    private fun updateCover(overlay: OverlayController, settings: BlockSettings) {
        val root = try {
            // Android caches the node tree and only refreshes parts that report changes. Instagram's
            // swipe into the DM inbox doesn't report, so the cache can show the feed for seconds
            // after it left the screen. Start from a fresh tree every time.
            if (Build.VERSION.SDK_INT >= 33) clearCache()
            rootInActiveWindow
        } catch (e: Exception) {
            null
        } ?: return // transient; the next event will retry

        if (!settings.enabled || root.packageName?.toString() != ScreenDetector.INSTAGRAM) {
            handler.removeCallbacks(recheckRunnable)
            hideGrace.reset()
            overlay.hide()
            lastTarget = null
            return
        }

        val snapshot = AndroidNodes.snapshot(root)
        if (BuildConfig.DEBUG) maybeDump(snapshot)

        val decision = ScreenDetector.detect(snapshot, settings)
        if (decision.target != lastTarget) {
            Log.i(TAG, "screen -> ${decision.target} ${decision.area ?: ""}")
            lastTarget = decision.target
        }
        val area = decision.area
        if (area != null) {
            hideGrace.reset()
            overlay.show(area, decision.target)
            // Instagram moves some things without telling accessibility (e.g. the Explore search
            // bar sliding away), so keep re-checking while a cover is up.
            handler.removeCallbacks(recheckRunnable)
            handler.postDelayed(recheckRunnable, KEEPALIVE_MS)
            return
        }
        // Nothing to hide: wait out tab-switch animations before uncovering, then check again.
        val wait = hideGrace.onNothingToHide(SystemClock.uptimeMillis(), overlay.isShowing)
        if (wait > 0) {
            handler.removeCallbacks(recheckRunnable)
            handler.postDelayed(recheckRunnable, wait)
        } else {
            overlay.hide()
        }
    }

    // ---- overlay button ------------------------------------------------------------------------

    private var backRetriesLeft = 0
    private val backCheckRunnable = Runnable { checkBackWorked() }

    private fun onOverlayButton(target: BlockTarget) {
        if (backRetriesLeft > 0) return // a back sequence is already running; ignore double taps
        when (target) {
            // Reels tab: jump straight to the Home tab (Back alone could close Instagram).
            BlockTarget.REELS_TAB -> if (!clickInstagramTab("feed_tab")) performGlobalAction(GLOBAL_ACTION_BACK)
            // Full-screen reel: press Back, then make sure we actually left the reel. Instagram
            // sometimes needs a second Back (first one closes the caption/comments or a sheet).
            else -> {
                backRetriesLeft = MAX_BACK_RETRIES
                performGlobalAction(GLOBAL_ACTION_BACK)
                handler.postDelayed(backCheckRunnable, BACK_CHECK_MS)
            }
        }
    }

    private fun checkBackWorked() {
        if (lastTarget == BlockTarget.REELS_FULLSCREEN && backRetriesLeft > 0) {
            backRetriesLeft--
            Log.i(TAG, "still on a reel after Back; pressing Back again")
            performGlobalAction(GLOBAL_ACTION_BACK)
            if (backRetriesLeft > 0) handler.postDelayed(backCheckRunnable, BACK_CHECK_MS)
        } else {
            backRetriesLeft = 0
        }
    }

    private fun clickInstagramTab(shortId: String): Boolean = try {
        rootInActiveWindow
            ?.findAccessibilityNodeInfosByViewId("${ScreenDetector.INSTAGRAM}:id/$shortId")
            ?.firstOrNull()
            ?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true
    } catch (e: Exception) {
        false
    }

    private fun maybeDump(snapshot: NodeSnapshot) {
        val now = SystemClock.uptimeMillis()
        val sig = NodeDumper.signature(snapshot)
        if (sig != lastDumpSignature && now - lastDumpAt > DUMP_INTERVAL_MS) {
            lastDumpSignature = sig
            lastDumpAt = now
            NodeDumper.dump(snapshot)
        }
    }

    private companion object {
        const val TAG = "HideSide"
        const val THROTTLE_MS = 200L
        const val HIDE_GRACE_MS = 600L
        const val KEEPALIVE_MS = 500L
        const val BACK_CHECK_MS = 900L
        const val MAX_BACK_RETRIES = 2
        const val DUMP_INTERVAL_MS = 1500L
    }
}
