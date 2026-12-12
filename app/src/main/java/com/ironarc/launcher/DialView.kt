package com.ironarc.launcher

import android.content.Context
import android.graphics.*
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

data class AppEntry(val label: String, val packageName: String)

class DialView(
    context: Context,
    private val soundManager: IronArcSoundManager
) : View(context) {

    var theme: IronArcTheme = MarkRegistry.getMark(12)
        set(value) {
            field = value
            invalidate()
        }

    var apps: List<AppEntry> = emptyList()
        set(value) {
            field = value
            selectedIndex = 0
            invalidate()
        }

    var batteryPct: Int = 100
    var ramUsedPct: Int = 50
    var onAppLaunch: ((AppEntry) -> Unit)? = null
    var onCenterLongPress: (() -> Unit)? = null

    private var rotationAngle = 0f
    private var lastTouchAngle = 0f
    private var selectedIndex = 0
    private var isDragging = false
    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
    }

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.bgColor)

        val cx = width / 2f
        val cy = height / 2f
        val baseR = min(width, height) * 0.38f

        // 1. Outer Battery (Left) & RAM (Right) Arcs
        val arcRect = RectF(cx - baseR * 1.18f, cy - baseR * 1.18f, cx + baseR * 1.18f, cy + baseR * 1.18f)
        ringPaint.strokeWidth = 10f
        ringPaint.color = theme.subTextColor
        ringPaint.alpha = 55
        canvas.drawArc(arcRect, 130f, 100f, false, ringPaint) // Battery track
        canvas.drawArc(arcRect, -50f, 100f, false, ringPaint) // RAM track

        ringPaint.alpha = 255
        ringPaint.color = theme.primaryColor
        canvas.drawArc(arcRect, 130f, (batteryPct / 100f) * 100f, false, ringPaint)

        ringPaint.color = theme.accentColor
        canvas.drawArc(arcRect, -50f, (ramUsedPct / 100f) * 100f, false, ringPaint)

        // 2. Main Rotary Dial Ring + 36 Detent Ticks
        ringPaint.strokeWidth = 4f
        ringPaint.color = theme.primaryColor
        canvas.drawCircle(cx, cy, baseR, ringPaint)

        val tickCount = 36
        for (i in 0 until tickCount) {
            val angleDeg = i * (360f / tickCount) + rotationAngle
            val rad = Math.toRadians(angleDeg.toDouble())
            val inner = if (i % 3 == 0) baseR - 22f else baseR - 12f
            ringPaint.strokeWidth = if (i % 3 == 0) 4f else 2f
            ringPaint.color = if (i % 3 == 0) theme.accentColor else theme.primaryColor
            canvas.drawLine(
                cx + (cos(rad) * inner).toFloat(),
                cy + (sin(rad) * inner).toFloat(),
                cx + (cos(rad) * baseR).toFloat(),
                cy + (sin(rad) * baseR).toFloat(),
                ringPaint
            )
        }

        // 3. Top Pointer Triangle
        fillPaint.color = theme.accentColor
        val pointerY = cy - baseR - 18f
        val path = Path().apply {
            moveTo(cx, pointerY + 14f)
            lineTo(cx - 10f, pointerY - 6f)
            lineTo(cx + 10f, pointerY - 6f)
            close()
        }
        canvas.drawPath(path, fillPaint)

        // 4. Center Core Circle (Tap to Launch)
        ringPaint.strokeWidth = 3f
        ringPaint.color = theme.primaryColor
        canvas.drawCircle(cx, cy, baseR * 0.56f, ringPaint)

        // Time & Date
        val now = Date()
        textPaint.color = theme.textColor
        textPaint.textSize = baseR * 0.24f
        canvas.drawText(timeFormat.format(now), cx, cy - 16f, textPaint)

        textPaint.color = theme.subTextColor
        textPaint.textSize = baseR * 0.085f
        canvas.drawText(dateFormat.format(now).uppercase(), cx, cy + 20f, textPaint)

        // Selected App Name
        val currentApp = apps.getOrNull(selectedIndex)?.label ?: "NO APPS"
        textPaint.color = theme.accentColor
        textPaint.textSize = baseR * 0.11f
        val displayTitle = if (currentApp.length > 14) currentApp.take(13) + "…" else currentApp
        canvas.drawText(displayTitle.uppercase(), cx, cy + baseR * 0.34f, textPaint)

        // Top HUD Status (Mark + Battery/RAM)
        textPaint.color = theme.primaryColor
        textPaint.textSize = 30f
        canvas.drawText("MARK ${theme.mark} • ${theme.name}", cx, cy - baseR * 1.38f, textPaint)

        textPaint.color = theme.subTextColor
        textPaint.textSize = 26f
        canvas.drawText("BAT $batteryPct%   |   RAM $ramUsedPct%", cx, cy + baseR * 1.42f, textPaint)
        canvas.drawText("SPIN DIAL • TAP CENTER TO LAUNCH", cx, cy + baseR * 1.56f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cx = width / 2f
        val cy = height / 2f
        val dist = hypot(event.x - cx, event.y - cy)
        val coreR = min(width, height) * 0.38f * 0.56f

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downTime = System.currentTimeMillis()
                downX = event.x
                downY = event.y
                lastTouchAngle = Math.toDegrees(atan2((event.y - cy).toDouble(), (event.x - cx).toDouble())).toFloat()
                isDragging = dist > coreR
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDragging && apps.isNotEmpty()) {
                    val currentAngle = Math.toDegrees(atan2((event.y - cy).toDouble(), (event.x - cx).toDouble())).toFloat()
                    var delta = currentAngle - lastTouchAngle
                    if (delta > 180f) delta -= 360f
                    if (delta < -180f) delta += 360f
                    rotationAngle += delta
                    lastTouchAngle = currentAngle

                    val stepDeg = 360f / max(apps.size, 1)
                    val newIndex = (((-rotationAngle / stepDeg).roundToInt() % apps.size) + apps.size) % apps.size
                    if (newIndex != selectedIndex) {
                        selectedIndex = newIndex
                        soundManager.playDialTick(theme.isInkMode)
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val moved = hypot(event.x - downX, event.y - downY)
                val heldMs = System.currentTimeMillis() - downTime
                if (dist <= coreR && moved < 25f) {
                    if (heldMs > 450L) {
                        soundManager.playMarkDeploy()
                        onCenterLongPress?.invoke()
                    } else {
                        apps.getOrNull(selectedIndex)?.let {
                            soundManager.playConfirm()
                            onAppLaunch?.invoke(it)
                        }
                    }
                }
                isDragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
