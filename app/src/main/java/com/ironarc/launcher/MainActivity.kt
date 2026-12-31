package com.ironarc.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*
import java.util.Locale

class MainActivity : Activity(), DialView.HudListener, SolutionBrain.Listener {

    private lateinit var config: AuraConfig
    private lateinit var dialView: DialView
    private lateinit var solution: SolutionBrain

    private data class AppEntry(val label: String, val packageName: String)
    private var installedApps: List<AppEntry> = emptyList()
    private var flashlightOn = false
    private var lastSolutionReply = "At your service, Aura."

    companion object {
        private const val REQ_AUDIO = 2001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        config = AuraConfig(this)
        dialView = DialView(this, config).apply {
            hudListener = this@MainActivity
        }
        setContentView(dialView)

        solution = SolutionBrain(this, config, this)
        loadInstalledApps()
        requestMicPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        loadInstalledApps()
        if (config.handsFreeEnabled && hasMicPermission()) {
            solution.startPassiveWakeListening()
        }
    }

    override fun onPause() {
        super.onPause()
        solution.stopListening()
    }

    override fun onDestroy() {
        super.onDestroy()
        solution.destroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Stay on launcher home screen
    }

    // --- PERMISSIONS ---
    private fun hasMicPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMicPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !hasMicPermission()) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO)
        }
    }

    // --- APPS ---
    private fun loadInstalledApps() {
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val pm = packageManager
        installedApps = pm.queryIntentActivities(intent, 0)
            .map {
                AppEntry(
                    label = it.loadLabel(pm).toString(),
                    packageName = it.activityInfo.packageName
                )
            }
            .filter { it.packageName != packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    private fun launchPackage(pkg: String): Boolean {
        if (pkg.isEmpty()) return false
        val launchIntent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        startActivity(launchIntent)
        return true
    }

    // --- HUD GESTURE CALLBACKS ---
    override fun onCoreSingleTap() {
        executeGesture(config.singleTapAction, config.singleTapAppPkg)
    }

    override fun onCoreDoubleTap() {
        executeGesture(config.doubleTapAction, config.doubleTapAppPkg)
    }

    override fun onCoreLongPress() {
        executeGesture(config.longPressAction, config.longPressAppPkg)
    }

    override fun onDrawerTap() {
        showAppDrawer()
    }

    override fun onFlashlightTap() {
        toggleFlashlight(null)
    }

    override fun onSolutionTap() {
        showSolutionDialog()
    }

    private fun executeGesture(action: GestureAction, customPkg: String) {
        when (action) {
            GestureAction.APP_DRAWER -> showAppDrawer()
            GestureAction.SOLUTION_VOICE -> {
                if (hasMicPermission()) {
                    solution.startManualListening()
                } else {
                    requestMicPermissionIfNeeded()
                }
            }
            GestureAction.CONTROL_DECK -> showControlDeck()
            GestureAction.FLASHLIGHT -> toggleFlashlight(null)
            GestureAction.NEXT_THEME -> {
                val next = config.cycleNextTheme()
                Toast.makeText(this, "Theme: ${next.displayName}", Toast.LENGTH_SHORT).show()
                dialView.invalidate()
            }
            GestureAction.LAUNCH_APP -> {
                if (!launchPackage(customPkg)) {
                    Toast.makeText(this, "No app assigned yet. Set it in Control Deck.", Toast.LENGTH_SHORT).show()
                    showControlDeck()
                }
            }
            GestureAction.NONE -> {}
        }
    }

    // --- FLASHLIGHT ---
    private fun toggleFlashlight(turnOn: Boolean?) {
        try {
            val camMgr = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = camMgr.cameraIdList.firstOrNull() ?: return
            val target = turnOn ?: !flashlightOn
            camMgr.setTorchMode(camId, target)
            flashlightOn = target
            dialView.flashlightOn = target
            dialView.invalidate()
        } catch (_: Exception) {
            Toast.makeText(this, "Flashlight unavailable on this device", Toast.LENGTH_SHORT).show()
        }
    }

    // --- SOLUTION BRAIN CALLBACKS ---
    override fun onStateChanged(state: SolutionBrain.State, statusText: String) {
        dialView.solutionState = state
        dialView.solutionStatusText = statusText
        dialView.invalidate()
    }

    override fun onResponse(userText: String, replyText: String) {
        lastSolutionReply = replyText
        Toast.makeText(this, "SOLUTION: $replyText", Toast.LENGTH_LONG).show()
    }

    override fun onSwitchTheme(theme: HeroTheme) {
        config.useCustomColors = false
        config.currentTheme = theme
        dialView.invalidate()
    }

    override fun onToggleFlashlight(turnOn: Boolean?) {
        toggleFlashlight(turnOn)
    }

    override fun onLaunchAppByName(appName: String): Boolean {
        val query = appName.lowercase(Locale.ROOT)
        val match = installedApps.firstOrNull { it.label.lowercase(Locale.ROOT).contains(query) }
        return if (match != null) launchPackage(match.packageName) else false
    }

    override fun onOpenControlDeck() {
        showControlDeck()
    }

    // --- A-Z APP DRAWER ---
    private fun showAppDrawer() {
        if (installedApps.isEmpty()) loadInstalledApps()
        val names = installedApps.map { it.label }.toTypedArray()

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("IRON ARC — APPS (${names.size})")
            .setItems(names) { _, which ->
                launchPackage(installedApps[which].packageName)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // --- SOLUTION VOICE & CHAT DIALOG ---
    private fun showSolutionDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 30, 44, 20)
        }

        val replyView = TextView(this).apply {
            text = "SOLUTION: $lastSolutionReply"
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 24)
        }
        container.addView(replyView)

        val input = EditText(this).apply {
            hint = "Ask SOLUTION or type a command..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        container.addView(input)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("SOLUTION AI")
            .setView(container)
            .setPositiveButton("Send") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) solution.processInput(text)
            }
            .setNeutralButton("Speak") { _, _ ->
                if (hasMicPermission()) solution.startManualListening() else requestMicPermissionIfNeeded()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // --- CONTROL DECK (THEMES, COLORS, GESTURES, SOLUTION SETTINGS) ---
    private fun showControlDeck() {
        val options = arrayOf(
            "1. Hero Theme: ${config.currentTheme.displayName}",
            "2. Custom Light Color",
            "3. Single Tap: ${config.singleTapAction.label}",
            "4. Double Tap: ${config.doubleTapAction.label}",
            "5. Long Press: ${config.longPressAction.label}",
            "6. Hands-Free \"Solution\": ${if (config.handsFreeEnabled) "ON" else "OFF"}",
            "7. SOLUTION Gemini API Key",
            "8. SOLUTION Memory Vault (${config.getMemories().size})"
        )

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("IRON ARC — CONTROL DECK")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showThemePicker()
                    1 -> showColorPicker()
                    2 -> showGesturePicker("Single Tap") { act, pkg ->
                        config.singleTapAction = act
                        if (pkg != null) config.singleTapAppPkg = pkg
                    }
                    3 -> showGesturePicker("Double Tap") { act, pkg ->
                        config.doubleTapAction = act
                        if (pkg != null) config.doubleTapAppPkg = pkg
                    }
                    4 -> showGesturePicker("Long Press") { act, pkg ->
                        config.longPressAction = act
                        if (pkg != null) config.longPressAppPkg = pkg
                    }
                    5 -> {
                        val next = !config.handsFreeEnabled
                        config.handsFreeEnabled = next
                        if (next) {
                            if (hasMicPermission()) solution.startPassiveWakeListening()
                            else requestMicPermissionIfNeeded()
                        } else {
                            solution.stopListening()
                        }
                        Toast.makeText(this, "Hands-Free: ${if (next) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
                    }
                    6 -> showApiKeyDialog()
                    7 -> showMemoryVaultDialog()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showThemePicker() {
        val themes = HeroTheme.values()
        val names = themes.map { it.displayName }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Select Hero Theme")
            .setItems(names) { _, which ->
                config.useCustomColors = false
                config.currentTheme = themes[which]
                dialView.invalidate()
            }
            .show()
    }

    private fun showColorPicker() {
        val presets = listOf(
            "Reset to Theme Default" to null,
            "Doom Neon Green" to "#39FF14",
            "Aura Violet" to "#B347FF",
            "Stark Arc Cyan" to "#00F0FF",
            "Spider Crimson" to "#FF1744",
            "Dragon Gold" to "#FFD600",
            "Pure White" to "#FFFFFF"
        )
        val labels = presets.map { it.first }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Choose HUD Light Color")
            .setItems(labels) { _, which ->
                val hex = presets[which].second
                if (hex == null) {
                    config.useCustomColors = false
                } else {
                    config.customPrimaryColor = Color.parseColor(hex)
                    config.useCustomColors = true
                }
                dialView.invalidate()
            }
            .show()
    }

    private fun showGesturePicker(title: String, onPicked: (GestureAction, String?) -> Unit) {
        val actions = GestureAction.values()
        val labels = actions.map { it.label }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Remap $title")
            .setItems(labels) { _, which ->
                val chosen = actions[which]
                if (chosen == GestureAction.LAUNCH_APP) {
                    pickAppForGesture(title) { pkg -> onPicked(chosen, pkg) }
                } else {
                    onPicked(chosen, null)
                }
            }
            .show()
    }

    private fun pickAppForGesture(title: String, onAppPicked: (String) -> Unit) {
        if (installedApps.isEmpty()) loadInstalledApps()
        val names = installedApps.map { it.label }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Pick App for $title")
            .setItems(names) { _, which ->
                onAppPicked(installedApps[which].packageName)
            }
            .show()
    }

    private fun showApiKeyDialog() {
        val input = EditText(this).apply {
            hint = "Paste your Gemini API key here"
            setText(config.solutionApiKey)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("SOLUTION Gemini API Key")
            .setMessage("Saved privately on your tablet only.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                config.solutionApiKey = input.text.toString()
                Toast.makeText(this, "API Key saved", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMemoryVaultDialog() {
        val memories = config.getMemories()
        val display = if (memories.isEmpty()) arrayOf("(No saved memories yet)") else memories.toTypedArray()

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("SOLUTION Memory Vault")
            .setItems(display) { _, which ->
                if (memories.isNotEmpty()) {
                    config.removeMemory(which)
                    Toast.makeText(this, "Memory removed", Toast.LENGTH_SHORT).show()
                }
            }
            .setPositiveButton("Add Memory") { _, _ ->
                val input = EditText(this).apply { hint = "e.g., My exam is on Monday" }
                AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Add Permanent Memory")
                    .setView(input)
                    .setPositiveButton("Save") { _, _ ->
                        config.addMemory(input.text.toString())
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
