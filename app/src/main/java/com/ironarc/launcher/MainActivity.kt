package com.ironarc.launcher

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout

class MainActivity : Activity() {

    private lateinit var soundManager: IronArcSoundManager
    private lateinit var dialView: DialView
    private lateinit var sfxBtn: Button
    private lateinit var markBtn: Button
    private lateinit var aiBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private var currentMark = 12
    private val VOICE_REQ_CODE = 101

    private val statsUpdater = object : Runnable {
        override fun run() {
            updateSystemStats()
            handler.postDelayed(this, 5000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("iron_arc_prefs", Context.MODE_PRIVATE)
        currentMark = prefs.getInt("mark", 12)

        soundManager = IronArcSoundManager(this)
        dialView = DialView(this, soundManager).apply {
            theme = MarkRegistry.getMark(currentMark)
            onAppLaunch = { app -> launchApp(app.packageName) }
            onCenterLongPress = { showMarkSelector() }
        }

        val root = FrameLayout(this)
        root.addView(
            dialView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Bottom HUD Dock
        val dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(24, 16, 24, 48)
        }

        markBtn = createHudButton("MARK $currentMark") {
            soundManager.playKeyClick()
            showMarkSelector()
        }

        aiBtn = createHudButton("F.R.I.D.A.Y.") {
            soundManager.playAiActivate()
            startVoiceCommand()
        }

        sfxBtn = createHudButton("SFX: ON") {
            soundManager.sfxEnabled = !soundManager.sfxEnabled
            sfxBtn.text = if (soundManager.sfxEnabled) "SFX: ON" else "SFX: OFF"
            if (soundManager.sfxEnabled) soundManager.playConfirm()
        }

        dock.addView(markBtn)
        dock.addView(aiBtn)
        dock.addView(sfxBtn)

        val dockParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )
        root.addView(dock, dockParams)

        setContentView(root)
        applyDockTheme(MarkRegistry.getMark(currentMark))
        loadInstalledApps()
        updateSystemStats()
    }

    private fun createHudButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(28, 18, 28, 18)
            setOnClickListener { onClick() }
        }
    }

    private fun applyDockTheme(theme: IronArcTheme) {
        markBtn.text = "MARK ${theme.mark}"
        markBtn.setTextColor(theme.primaryColor)
        aiBtn.setTextColor(theme.accentColor)
        sfxBtn.setTextColor(theme.subTextColor)
    }

    private fun showMarkSelector() {
        val names = MarkRegistry.marks.map { "MARK ${it.mark} — ${it.name}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("DEPLOY ARMOR MARK")
            .setItems(names) { _, which ->
                val selected = MarkRegistry.marks[which]
                currentMark = selected.mark
                dialView.theme = selected
                applyDockTheme(selected)
                getSharedPreferences("iron_arc_prefs", Context.MODE_PRIVATE)
                    .edit().putInt("mark", currentMark).apply()
                soundManager.playMarkDeploy()
            }
            .show()
    }

    private fun loadInstalledApps() {
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val list = packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map {
                AppEntry(
                    label = it.loadLabel(packageManager).toString(),
                    packageName = it.activityInfo.packageName
                )
            }
            .sortedBy { it.label.lowercase() }

        dialView.apps = list
    }

    private fun launchApp(pkg: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            soundManager.playWhoosh()
            startActivity(launchIntent)
        } else {
            soundManager.playAlert()
        }
    }

    private fun startVoiceCommand() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "F.R.I.D.A.Y. listening... Say an app name or Mark number")
            }
            startActivityForResult(intent, VOICE_REQ_CODE)
        } catch (_: Exception) {
            soundManager.playAlert()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VOICE_REQ_CODE && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.lowercase() ?: return

            // Check for Mark voice command (e.g. "mark 12")
            val markMatch = Regex("mark\\s*(\\d+)").find(spoken)
            if (markMatch != null) {
                val num = markMatch.groupValues[1].toIntOrNull()
                if (num != null) {
                    val theme = MarkRegistry.getMark(num)
                    currentMark = theme.mark
                    dialView.theme = theme
                    applyDockTheme(theme)
                    soundManager.playMarkDeploy()
                    return
                }
            }

            // Otherwise try to launch a matching app
            val matchedApp = dialView.apps.firstOrNull { spoken.contains(it.label.lowercase()) }
            if (matchedApp != null) {
                launchApp(matchedApp.packageName)
            } else {
                soundManager.playAlert()
            }
        }
    }

    private fun updateSystemStats() {
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        dialView.batteryPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)

        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val used = ((memInfo.totalMem - memInfo.availMem).toFloat() / memInfo.totalMem.toFloat() * 100f).toInt()
        dialView.ramUsedPct = used.coerceIn(0, 100)
        dialView.invalidate()
    }

    override fun onResume() {
        super.onResume()
        handler.post(statsUpdater)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(statsUpdater)
    }

    override fun onDestroy() {
        super.onDestroy()
        soundManager.release()
    }
}
