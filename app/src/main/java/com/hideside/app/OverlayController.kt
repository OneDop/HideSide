package com.hideside.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Shows one opaque panel over part of Instagram. It uses TYPE_ACCESSIBILITY_OVERLAY, which an
 * accessibility service may draw without the "display over other apps" permission. The panel
 * swallows touches, so the content underneath can't be scrolled or tapped.
 */
class OverlayController(
    private val service: AccessibilityService,
    private val onBack: () -> Unit,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val context = ContextThemeWrapper(service, android.R.style.Theme_Material)

    private var root: FrameLayout? = null
    private var title: TextView? = null
    private var subtitle: TextView? = null
    private var backButton: Button? = null
    private var params: WindowManager.LayoutParams? = null

    private var area: Box? = null
    private var target: BlockTarget? = null

    val isShowing: Boolean get() = root != null

    fun show(area: Box, target: BlockTarget) {
        if (root == null) create()
        if (target != this.target) {
            this.target = target
            bindText(target)
        }
        if (area != this.area) {
            this.area = area
            applyLayout()
        }
    }

    fun hide() {
        root?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {
                Log.w(TAG, "removeView failed", e)
            }
        }
        root = null
        params = null
        area = null
        target = null
    }

    private fun create() {
        val dp = context.resources.displayMetrics.density
        val titleView = TextView(context).apply {
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val subtitleView = TextView(context).apply {
            textSize = 14f
            setTextColor(0xB3FFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, (8 * dp).toInt(), 0, (16 * dp).toInt())
        }
        val back = Button(context).apply {
            text = "Go back"
            setOnClickListener { onBack() }
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = (32 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            addView(titleView)
            addView(subtitleView)
            addView(back, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
        val frame = FrameLayout(context).apply {
            setBackgroundColor(0xFF0E0E0E.toInt())
            isClickable = true // swallow touches meant for the hidden content
            addView(column, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ))
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "HideSide"
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
        }

        root = frame
        title = titleView
        subtitle = subtitleView
        backButton = back
    }

    private fun bindText(target: BlockTarget) {
        val (t, s, showBack) = when (target) {
            BlockTarget.HOME_FEED -> Triple("Feed hidden", "Stories, messages and profiles still work.", false)
            BlockTarget.REELS_TAB -> Triple("Reels hidden", "Pick another tab below.", false)
            BlockTarget.EXPLORE -> Triple("Explore hidden", "Tap the search bar to look someone up.", false)
            BlockTarget.REELS_FULLSCREEN -> Triple("Reel hidden", "", true)
            BlockTarget.NONE -> Triple("", "", false)
        }
        title?.text = t
        subtitle?.text = s
        subtitle?.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
        backButton?.visibility = if (showBack) View.VISIBLE else View.GONE
    }

    private fun applyLayout() {
        val view = root ?: return
        val lp = params ?: return
        val a = area ?: return
        // FLAG_LAYOUT_IN_SCREEN + no inset fitting: window coordinates == screen coordinates,
        // the same space as AccessibilityNodeInfo.getBoundsInScreen.
        lp.x = a.left
        lp.y = a.top
        lp.width = a.width
        lp.height = a.height
        try {
            if (view.isAttachedToWindow || view.parent != null) {
                windowManager.updateViewLayout(view, lp)
            } else {
                windowManager.addView(view, lp)
            }
        } catch (e: Exception) {
            Log.w(TAG, "overlay layout failed", e)
        }
    }

    private companion object {
        const val TAG = "HideSide"
    }
}
