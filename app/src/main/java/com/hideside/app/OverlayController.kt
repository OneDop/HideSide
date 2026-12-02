package com.hideside.app

import android.accessibilityservice.AccessibilityService
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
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
    /** Called when the overlay's button is tapped, with the screen it was covering. */
    private val onBack: (BlockTarget) -> Unit,
) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val context = ContextThemeWrapper(service, android.R.style.Theme_Material)

    private var root: FrameLayout? = null
    private var title: TextView? = null
    private var subtitle: TextView? = null
    private var backButton: TextView? = null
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
            textSize = 22f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val subtitleView = TextView(context).apply {
            textSize = 15f
            setTextColor(context.getColor(R.color.text_secondary))
            gravity = Gravity.CENTER
            setPadding(0, (8 * dp).toInt(), 0, 0)
        }
        // Pill button in the app's accent color (matches the settings screen).
        val accent = context.getColor(R.color.accent)
        val pill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 100 * dp
            setColor(accent)
        }
        val back = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            minHeight = (48 * dp).toInt()
            minWidth = (180 * dp).toInt()
            setPadding((28 * dp).toInt(), (12 * dp).toInt(), (28 * dp).toInt(), (12 * dp).toInt())
            background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), pill, null)
            isClickable = true
            isFocusable = true
            setOnClickListener { target?.let(onBack) }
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
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = (28 * dp).toInt()
            })
        }
        val frame = FrameLayout(context).apply {
            setBackgroundColor(context.getColor(R.color.bg))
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
        // title, subtitle, button label (null = no button)
        val (t, s, button) = when (target) {
            BlockTarget.HOME_FEED -> Triple("Feed hidden", "Stories, messages and profiles still work.", null)
            BlockTarget.REELS_TAB -> Triple("Reels hidden", "Nothing to watch here.", "←  Back to Home")
            BlockTarget.EXPLORE -> Triple("Explore hidden", "Tap the search bar to look someone up.", null)
            BlockTarget.REELS_FULLSCREEN -> Triple("Reel hidden", "Go back to where you were.", "←  Go back")
            BlockTarget.NONE -> Triple("", "", null)
        }
        title?.text = t
        subtitle?.text = s
        subtitle?.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
        backButton?.text = button
        backButton?.visibility = if (button != null) View.VISIBLE else View.GONE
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
