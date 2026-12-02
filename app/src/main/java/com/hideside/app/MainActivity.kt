package com.hideside.app

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var prefs: BlockPrefs
    private lateinit var status: TextView
    private val featureSwitches = mutableListOf<Switch>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = BlockPrefs(this)
        status = findViewById(R.id.status)

        findViewById<Button>(R.id.open_accessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.open_app_info).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", packageName, null))
            )
        }

        val master = bind(R.id.switch_enabled, BlockPrefs.KEY_ENABLED)
        featureSwitches += bind(R.id.switch_home_feed, BlockPrefs.KEY_HOME_FEED)
        featureSwitches += bind(R.id.switch_reels_tab, BlockPrefs.KEY_REELS_TAB)
        featureSwitches += bind(R.id.switch_explore, BlockPrefs.KEY_EXPLORE)
        featureSwitches += bind(R.id.switch_reels_elsewhere, BlockPrefs.KEY_REELS_ELSEWHERE)
        featureSwitches += bind(R.id.switch_mute, BlockPrefs.KEY_MUTE)
        master.setOnCheckedChangeListener { _, checked ->
            prefs.set(BlockPrefs.KEY_ENABLED, checked)
            featureSwitches.forEach { it.isEnabled = checked }
        }
        featureSwitches.forEach { it.isEnabled = master.isChecked }
    }

    override fun onResume() {
        super.onResume()
        val on = isServiceEnabled()
        status.text = if (on) "✅ HideSide is running" else "⚠️ HideSide is off — turn it on in Accessibility settings"
    }

    private fun bind(id: Int, key: String): Switch = findViewById<Switch>(id).apply {
        isChecked = prefs.get(key)
        setOnCheckedChangeListener { _, checked -> prefs.set(key, checked) }
    }

    private fun isServiceEnabled(): Boolean {
        val me = ComponentName(this, HideSideService::class.java)
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }
}
