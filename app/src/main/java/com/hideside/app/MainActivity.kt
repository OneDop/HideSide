package com.hideside.app

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * Settings screen: a dark list with section headers and rows (title + subtitle + switch or ›).
 * Built in code so each row is one call; colors come from res/values/colors.xml.
 */
class MainActivity : Activity() {

    private lateinit var prefs: BlockPrefs
    private lateinit var list: LinearLayout
    private lateinit var statusSubtitle: TextView
    private lateinit var restrictedRow: View
    private val dependentRows = mutableListOf<Pair<View, Switch>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = BlockPrefs(this)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(color(R.color.bg))
            addView(list)
            // Android 15+ draws apps edge to edge: keep content out from under the system bars.
            setOnApplyWindowInsetsListener { _, insets ->
                val (top, bottom) = if (Build.VERSION.SDK_INT >= 30) {
                    insets.getInsets(WindowInsets.Type.systemBars()).let { it.top to it.bottom }
                } else {
                    @Suppress("DEPRECATION")
                    insets.systemWindowInsetTop to insets.systemWindowInsetBottom
                }
                list.setPadding(0, top, 0, bottom + dp(24))
                insets
            }
        }
        // Keep focus on the scroll view itself so it doesn't jump down to a focused row on open.
        scroll.isFocusableInTouchMode = true
        scroll.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        setContentView(scroll)
        scroll.requestFocus()

        addTitle("HideSide")

        addSection("Status")
        statusSubtitle = addRow(
            "Accessibility service", "",
            onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        ).subtitle
        restrictedRow = addRow(
            "Can't turn it on?",
            "Android 13+: open App info, tap ⋮, then Allow restricted settings",
            onClick = {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.fromParts("package", packageName, null))
                )
            },
        ).root

        addSection("Hide in Instagram")
        val master = addSwitchRow("HideSide on", "Turn all hiding on or off", BlockPrefs.KEY_ENABLED)
        dependentRows += addSwitchRow("Home feed posts", "The Stories row stays visible", BlockPrefs.KEY_HOME_FEED)
        dependentRows += addSwitchRow("Reels tab", "Covers the whole Reels tab", BlockPrefs.KEY_REELS_TAB)
        dependentRows += addSwitchRow("Explore grid", "Search still works", BlockPrefs.KEY_EXPLORE)
        dependentRows += addSwitchRow("Reels elsewhere", "Opened from DMs, links and profiles", BlockPrefs.KEY_REELS_ELSEWHERE)

        addSection("Sound")
        dependentRows += addSwitchRow(
            "Mute while hidden",
            "Silences videos under the cover. Mutes all media sound while it's up.",
            BlockPrefs.KEY_MUTE,
        )

        addSection("About")
        addRow("Version", BuildConfig.VERSION_NAME, chevron = false)
        addRow("Source code", "github.com/OneDop/HideSide", onClick = {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/OneDop/HideSide")))
            } catch (_: Exception) {
            }
        })
        addFooter("Messages, Stories and profiles are never hidden. Changes apply instantly.")

        master.second.setOnCheckedChangeListener { _, checked ->
            prefs.set(BlockPrefs.KEY_ENABLED, checked)
            setDependentsEnabled(checked)
        }
        setDependentsEnabled(master.second.isChecked)
    }

    override fun onResume() {
        super.onResume()
        val on = isServiceEnabled()
        statusSubtitle.text = if (on) "Running" else "Off — tap to turn on"
        statusSubtitle.setTextColor(color(if (on) R.color.ok else R.color.accent))
        restrictedRow.visibility = if (on) View.GONE else View.VISIBLE
        // Hide the divider that belonged to the hidden row.
        (restrictedRow.tag as? View)?.visibility = restrictedRow.visibility
    }

    // ---- building blocks -------------------------------------------------------------------

    private class Row(val root: View, val subtitle: TextView)

    private val bold = Typeface.create("sans-serif", Typeface.BOLD)

    /** Top bar: big bold screen title. */
    private fun addTitle(text: String) {
        list.addView(TextView(this).apply {
            this.text = text
            setTextColor(color(R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = bold
            setPadding(dp(20), dp(20), dp(20), dp(12))
        })
    }

    private fun addSection(text: String) {
        list.addView(TextView(this).apply {
            this.text = text
            setTextColor(color(R.color.text_section))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = bold
            setPadding(dp(20), dp(28), dp(20), dp(4))
        })
    }

    private fun addFooter(text: String) {
        list.addView(TextView(this).apply {
            this.text = text
            setTextColor(color(R.color.text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(20), dp(24), dp(20), 0)
        })
    }

    /**
     * One settings item: a bold title on the same line as its control (switch or ›), a full-width
     * description underneath, and a full-width divider after it.
     */
    private fun addRow(
        title: String,
        subtitle: String,
        chevron: Boolean = true,
        trailing: View? = null,
        onClick: (() -> Unit)? = null,
    ): Row {
        val titleView = TextView(this).apply {
            text = title
            setTextColor(color(R.color.text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = bold
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(36)
            addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            when {
                trailing != null -> addView(trailing)
                chevron && onClick != null -> addView(TextView(context).apply {
                    text = "›"
                    setTextColor(color(R.color.text_primary))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
                    setPadding(dp(12), 0, dp(4), dp(4))
                })
            }
        }
        val subtitleView = TextView(this).apply {
            text = subtitle
            setTextColor(color(R.color.text_secondary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, dp(10), dp(8), 0)
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(16), dp(22))
            addView(header)
            addView(subtitleView)
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                background = rippleBackground()
                setOnClickListener { onClick() }
            }
        }
        list.addView(row)
        row.tag = addDivider()
        return Row(row, subtitleView)
    }

    /** A row whose control is an outlined pill switch bound to [key]. Tapping the row toggles it. */
    private fun addSwitchRow(title: String, subtitle: String, key: String): Pair<View, Switch> {
        val switch = Switch(this).apply {
            isChecked = prefs.get(key)
            setOnCheckedChangeListener { _, checked -> prefs.set(key, checked) }
            thumbDrawable = getDrawable(R.drawable.switch_thumb)
            trackDrawable = getDrawable(R.drawable.switch_track)
            showText = false
            switchMinWidth = dp(60)
            // The row handles taps, so the switch itself doesn't need to be a separate touch target.
            isClickable = false
            isFocusable = false
        }
        val row = addRow(title, subtitle, trailing = switch, onClick = { switch.toggle() })
        return row.root to switch
    }

    private fun addDivider(): View {
        val divider = View(this).apply { setBackgroundColor(color(R.color.divider)) }
        list.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
        return divider
    }

    private fun setDependentsEnabled(enabled: Boolean) {
        dependentRows.forEach { (row, switch) ->
            row.isEnabled = enabled
            switch.isEnabled = enabled
            row.alpha = if (enabled) 1f else 0.4f
        }
    }

    private fun rippleBackground() = TypedValue().let { tv ->
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        getDrawable(tv.resourceId)
    }

    private fun color(id: Int) = getColor(id)

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun isServiceEnabled(): Boolean {
        val me = ComponentName(this, HideSideService::class.java)
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}
