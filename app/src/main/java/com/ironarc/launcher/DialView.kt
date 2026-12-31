package com.ironarc.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.*
import android.os.BatteryManager
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class DialView(
    context: Context,
    private val config: AuraConfig
) : View(context) {

    interface HudListener {
        fun onCoreSingleTap()
        fun onCoreDoubleTap()
        fun onCoreLongPress()
        fun onDrawerTap()
        fun onFlashlightTap()
        fun onSolutionTap()
    }

    var hudListener: HudListener? = null
    var flashlightOn: Boolean = false
    var solutionState: SolutionBrain.State = SolutionBrain.State.IDLE
    var solutionStatusText: String = "SOLUTION Standby"

    private var outerAngle = 0f
    private var innerAngle = 0f
    private var pulsePhase = 0f
    private var lastFrameMs = System.currentTimeMillis()

    private var cx = 0f
    private var cy = 0f
    private var coreRadius = 180f
    private var drawerBtnRect = RectF()
    private var flashBtnRect = RectF()
    private var solutionBtnRect = RectF()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringRect = RectF()
    private val path = Path()

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            when {
                drawerBtnRect.contains(e.x, e.y) -> hudListener?.onDrawerTap()
                flashBtnRect.contains(e.x, e.y) -> hudListener?.onFlashlightTap()
                solutionBtnRect.contains(e.x, e.y) -> hudListener?.onSolutionTap()
                isInsideCore(e.x, e.y) -> hudListener?.onCoreSingleTap()
            }
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (isInsideCore(e.x, e.y)) {
                hudListener?.onCoreDoubleTap()
                return true
            }
            return false
        }

        override fun onLongPress(e: MotionEvent) {
            if (isInsideCore(e.x, e.y)) {
                hudListener?.onCoreLongPress()
            }
        }
    })

    private fun isInsideCore(x: Float, y: Float): Boolean {
        return hypot(x - cx, y - cy) <= coreRadius * 1.15f
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        return gestureDetector.onTouchEvent(event) || super.onTouchEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cx = w / 2f
        cy = h * 0.54f
        coreRadius = min(w, h) * 0.28f

        val btnSize = min(w, h) * 0.15f
        val margin = min(w, h) * 0.06f
        val bottomY = h - margin - btnSize

        drawerBtnRect.set(margin, bottomY, margin + btnSize, bottomY + btnSize)
        flashBtnRect.set(w - margin - btnSize, bottomY, w - margin, bottomY + btnSize)
        solutionBtnRect.set(
            cx - btnSize * 1.45f,
            bottomY + btnSize * 0.15f,
            cx + btnSize * 1.45f,
            bottomY + btnSize * 0.85f
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val now = System.currentTimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(1L, 50L)) / 1000f
        lastFrameMs = now

        val speedBoost = when (solutionState) {
            SolutionBrain.State.LISTENING, SolutionBrain.State.SPEAKING -> 2.8f
            SolutionBrain.State.THINKING -> 4.2f
            else -> 1f
        }
        outerAngle = (outerAngle + 14f * speedBoost * dt) % 360f
        innerAngle = (innerAngle - 24f * speedBoost * dt) % 360f
        pulsePhase = (pulsePhase + 2.4f * speedBoost * dt) % (Math.PI.toFloat() * 2f)

        val primary = config.primaryColor
        val secondary = config.secondaryColor
        val coreColor = config.coreColor
        val metal = config.metalColor

        drawTopHud(canvas, primary, coreColor)
        draw3DRings(canvas, primary, secondary, metal)
        drawHeroCore(canvas, primary, secondary, coreColor, metal)
        drawSolutionPulseWaves(canvas, primary)
        drawBottomControls(canvas, primary, metal)

        postInvalidateOnAnimation()
    }

    private fun drawTopHud(canvas: Canvas, primary: Int, coreColor: Int) {
        val cal = Calendar.getInstance()
        val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(cal.time)
        val dateStr = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(cal.time)
        val seconds = cal.get(Calendar.SECOND)

        val topY = height * 0.12f

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textPaint.textSize = min(width, height) * 0.14f

        textPaint.style = Paint.Style.FILL
        textPaint.color = Color.argb(170, 0, 0, 0)
        canvas.drawText(timeStr, cx + 6f, topY + 8f, textPaint)

        textPaint.style = Paint.Style.STROKE
        textPaint.strokeWidth = 3.5f
        textPaint.color = primary
        canvas.drawText(timeStr, cx, topY, textPaint)

        textPaint.style = Paint.Style.FILL
        textPaint.color = Color.WHITE
        canvas.drawText(timeStr, cx, topY, textPaint)

        val barY = topY + height * 0.028f
        val barHalfW = width * 0.30f
        val startX = cx - barHalfW
        val endX = cx + barHalfW
        val dotX = startX + (endX - startX) * (seconds / 59f)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = withAlpha(primary, 75)
        canvas.drawLine(startX, barY, endX, barY, paint)

        paint.strokeWidth = 8f
        paint.color = withAlpha(primary, 60)
        canvas.drawLine(startX, barY, dotX, barY, paint)

        paint.strokeWidth = 3.5f
        paint.color = primary
        canvas.drawLine(startX, barY, dotX, barY, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        canvas.drawCircle(dotX, barY, 7f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = coreColor
        canvas.drawCircle(dotX, barY, 7f, paint)

        textPaint.textSize = min(width, height) * 0.036f
        textPaint.style = Paint.Style.FILL
        textPaint.color = Color.argb(190, 0, 0, 0)
        canvas.drawText(dateStr, cx + 2f, barY + height * 0.042f + 2f, textPaint)
        textPaint.color = Color.WHITE
        canvas.drawText(dateStr, cx, barY + height * 0.042f, textPaint)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = min(width, height) * 0.028f
        textPaint.color = primary
        canvas.drawText(config.currentTheme.displayName.uppercase(Locale.ROOT), width * 0.05f, height * 0.045f, textPaint)

        val batPct = getBatteryPercent()
        val ramPct = getRamUsagePercent()
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.WHITE
        canvas.drawText("BAT $batPct%  |  RAM $ramPct%", width * 0.95f, height * 0.045f, textPaint)
    }

    private fun draw3DRings(canvas: Canvas, primary: Int, secondary: Int, metal: Int) {
        val outerR = coreRadius * 1.18f
        val midR = coreRadius * 0.96f
        val innerR = coreRadius * 0.76f

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, cy + 10f, outerR * 1.15f,
            intArrayOf(Color.argb(175, 0, 0, 0), Color.TRANSPARENT),
            floatArrayOf(0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy + 10f, outerR * 1.15f, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = coreRadius * 0.085f
        paint.shader = LinearGradient(
            cx - outerR, cy - outerR, cx + outerR, cy + outerR,
            intArrayOf(Color.argb(230, 180, 195, 205), metal, Color.argb(240, 15, 18, 22)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, outerR, paint)
        paint.shader = null

        canvas.save()
        canvas.rotate(outerAngle, cx, cy)
        ringRect.set(cx - midR, cy - midR, cx + midR, cy + midR)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT

        for (i in 0 until 12) {
            val start = i * 30f
            paint.strokeWidth = coreRadius * 0.07f
            paint.color = withAlpha(primary, 65)
            canvas.drawArc(ringRect, start, 18f, false, paint)

            paint.strokeWidth = coreRadius * 0.032f
            paint.color = if (i % 3 == 0) primary else withAlpha(secondary, 220)
            canvas.drawArc(ringRect, start, 18f, false, paint)
        }
        canvas.restore()

        canvas.save()
        canvas.rotate(innerAngle, cx, cy)
        ringRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = withAlpha(primary, 200)
        for (i in 0 until 24) {
            canvas.drawArc(ringRect, i * 15f, 7f, false, paint)
        }
        canvas.restore()
    }

    private fun drawHeroCore(canvas: Canvas, primary: Int, secondary: Int, coreColor: Int, metal: Int) {
        val r = coreRadius * 0.62f
        val pulse = 1f + 0.04f * sin(pulsePhase)

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, cy, r * 1.3f * pulse,
            intArrayOf(withAlpha(primary, 130), withAlpha(secondary, 60), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.3f * pulse, paint)
        paint.shader = null

        paint.shader = RadialGradient(
            cx - r * 0.25f, cy - r * 0.25f, r,
            intArrayOf(metal, Color.argb(235, 12, 15, 18)),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null

        when (config.currentTheme) {
            HeroTheme.DOOMSDAY -> drawDoomCrest(canvas, r * 0.72f, primary, coreColor)
            HeroTheme.THOR -> drawThorStorm(canvas, r * 0.72f, primary, coreColor)
            HeroTheme.SPIDERMAN -> drawSpiderEmblem(canvas, r * 0.72f, primary, coreColor)
            HeroTheme.CAPTAIN -> drawCaptainShield(canvas, r * 0.85f)
            HeroTheme.IRONMAN -> drawIronManTriangle(canvas, r * 0.76f * pulse, primary, coreColor)
            HeroTheme.KUNG_FU_PANDA -> drawDragonYinYang(canvas, r * 0.74f, primary, secondary)
        }
    }

    private fun drawDoomCrest(canvas: Canvas, r: Float, primary: Int, coreColor: Int) {
        path.reset()
        for (i in 0 until 6) {
            val rad = Math.toRadians((i * 60 - 90).toDouble())
            val px = cx + (r * cos(rad)).toFloat()
            val py = cy + (r * sin(rad)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 7f
        paint.color = primary
        canvas.drawPath(path, paint)

        paint.style = Paint.Style.FILL
        paint.color = coreColor
        val eyeY = cy - r * 0.12f
        path.reset()
        path.moveTo(cx - r * 0.45f, eyeY - 10f)
        path.lineTo(cx - r * 0.12f, eyeY + 4f)
        path.lineTo(cx - r * 0.42f, eyeY + 12f)
        path.close()
        canvas.drawPath(path, paint)

        path.reset()
        path.moveTo(cx + r * 0.45f, eyeY - 10f)
        path.lineTo(cx + r * 0.12f, eyeY + 4f)
        path.lineTo(cx + r * 0.42f, eyeY + 12f)
        path.close()
        canvas.drawPath(path, paint)

        paint.strokeWidth = 4f
        paint.color = withAlpha(primary, 180)
        for (i in -2..2) {
            val gx = cx + i * r * 0.14f
            canvas.drawLine(gx, cy + r * 0.18f, gx, cy + r * 0.46f, paint)
        }
    }

    private fun drawThorStorm(canvas: Canvas, r: Float, primary: Int, coreColor: Int) {
        path.reset()
        path.moveTo(cx + r * 0.15f, cy - r * 0.85f)
        path.lineTo(cx - r * 0.38f, cy + r * 0.08f)
        path.lineTo(cx + r * 0.02f, cy + r * 0.08f)
        path.lineTo(cx - r * 0.18f, cy + r * 0.85f)
        path.lineTo(cx + r * 0.42f, cy - r * 0.12f)
        path.lineTo(cx + r * 0.02f, cy - r * 0.12f)
        path.close()

        paint.style = Paint.Style.FILL
        paint.color = primary
        canvas.drawPath(path, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = coreColor
        canvas.drawPath(path, paint)
    }

    private fun drawSpiderEmblem(canvas: Canvas, r: Float, primary: Int, coreColor: Int) {
        paint.style = Paint.Style.FILL
        paint.color = primary
        canvas.drawOval(cx - r * 0.14f, cy - r * 0.38f, cx + r * 0.14f, cy - r * 0.05f, paint)
        canvas.drawOval(cx - r * 0.20f, cy - r * 0.05f, cx + r * 0.20f, cy + r * 0.48f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f
        paint.color = coreColor
        val legAngles = floatArrayOf(-55f, -20f, 18f, 52f)
        for (ang in legAngles) {
            val rad = Math.toRadians(ang.toDouble())
            val mx = (r * 0.55f * cos(rad)).toFloat()
            val my = (r * 0.55f * sin(rad)).toFloat()
            val ex = (r * 0.92f * cos(rad)).toFloat()
            val ey = (r * 0.98f * sin(rad)).toFloat()
            canvas.drawLine(cx + r * 0.12f, cy, cx + mx, cy + my, paint)
            canvas.drawLine(cx + mx, cy + my, cx + ex, cy + ey, paint)
            canvas.drawLine(cx - r * 0.12f, cy, cx - mx, cy + my, paint)
            canvas.drawLine(cx - mx, cy + my, cx - ex, cy + ey, paint)
        }
    }

    private fun drawCaptainShield(canvas: Canvas, r: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#D50000")
        canvas.drawCircle(cx, cy, r, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, r * 0.78f, paint)
        paint.color = Color.parseColor("#D50000")
        canvas.drawCircle(cx, cy, r * 0.58f, paint)
        paint.color = Color.parseColor("#1565C0")
        canvas.drawCircle(cx, cy, r * 0.38f, paint)

        path.reset()
        val starR = r * 0.34f
        val innerR = starR * 0.42f
        for (i in 0 until 10) {
            val rad = Math.toRadians((i * 36 - 90).toDouble())
            val radLen = if (i % 2 == 0) starR else innerR
            val px = cx + (radLen * cos(rad)).toFloat()
            val py = cy + (radLen * sin(rad)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)
    }

    private fun drawIronManTriangle(canvas: Canvas, r: Float, primary: Int, coreColor: Int) {
        path.reset()
        path.moveTo(cx - r * 0.88f, cy - r * 0.52f)
        path.lineTo(cx + r * 0.88f, cy - r * 0.52f)
        path.lineTo(cx, cy + r * 0.92f)
        path.close()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 14f
        paint.color = withAlpha(primary, 110)
        canvas.drawPath(path, paint)

        paint.strokeWidth = 6f
        paint.color = primary
        canvas.drawPath(path, paint)

        paint.style = Paint.Style.FILL
        paint.color = withAlpha(coreColor, 220)
        canvas.drawPath(path, paint)
    }

    private fun drawDragonYinYang(canvas: Canvas, r: Float, primary: Int, secondary: Int) {
        canvas.save()
        canvas.rotate(outerAngle * 0.8f, cx, cy)
        ringRect.set(cx - r, cy - r, cx + r, cy + r)

        paint.style = Paint.Style.FILL
        paint.color = primary
        canvas.drawArc(ringRect, -90f, 180f, true, paint)

        paint.color = Color.parseColor("#111111")
        canvas.drawArc(ringRect, 90f, 180f, true, paint)

        paint.color = primary
        canvas.drawCircle(cx, cy - r / 2f, r / 2f, paint)

        paint.color = Color.parseColor("#111111")
        canvas.drawCircle(cx, cy + r / 2f, r / 2f, paint)

        paint.color = secondary
        canvas.drawCircle(cx, cy - r / 2f, r * 0.16f, paint)

        paint.color = primary
        canvas.drawCircle(cx, cy + r / 2f, r * 0.16f, paint)
        canvas.restore()
    }

    private fun drawSolutionPulseWaves(canvas: Canvas, primary: Int) {
        if (solutionState == SolutionBrain.State.IDLE || solutionState == SolutionBrain.State.PASSIVE_WAKE) return
        val waveProgress = (pulsePhase / (Math.PI.toFloat() * 2f))
        val waveR = coreRadius * (1.2f + waveProgress * 0.45f)
        val alpha = ((1f - waveProgress) * 200).toInt().coerceIn(0, 255)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f
        paint.color = withAlpha(primary, alpha)
        canvas.drawCircle(cx, cy, waveR, paint)
    }

    private fun drawBottomControls(canvas: Canvas, primary: Int, metal: Int) {
        drawRoundHudButton(canvas, drawerBtnRect, primary, metal, false)
        val dCx = drawerBtnRect.centerX()
        val dCy = drawerBtnRect.centerY()
        val step = drawerBtnRect.width() * 0.18f
        paint.style = Paint.Style.FILL
        paint.color = primary
        for (row in -1..1) {
            for (col in -1..1) {
                canvas.drawCircle(dCx + col * step, dCy + row * step, 4.5f, paint)
            }
        }

        drawRoundHudButton(canvas, flashBtnRect, primary, metal, flashlightOn)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = flashBtnRect.width() * 0.30f
        textPaint.style = Paint.Style.FILL
        textPaint.color = if (flashlightOn) Color.BLACK else primary
        canvas.drawText(if (flashlightOn) "ON" else "TORCH", flashBtnRect.centerX(), flashBtnRect.centerY() + 10f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.argb(180, 12, 16, 20)
        canvas.drawRoundRect(solutionBtnRect, 40f, 40f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3.5f
        paint.color = primary
        canvas.drawRoundRect(solutionBtnRect, 40f, 40f, paint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = min(width, height) * 0.028f
        textPaint.style = Paint.Style.FILL
        textPaint.color = Color.WHITE
        val label = if (solutionState == SolutionBrain.State.IDLE) "TAP FOR SOLUTION" else solutionStatusText
        canvas.drawText(label, solutionBtnRect.centerX(), solutionBtnRect.centerY() + 9f, textPaint)
    }

    private fun drawRoundHudButton(canvas: Canvas, rect: RectF, primary: Int, metal: Int, active: Boolean) {
        val r = rect.width() / 2f
        paint.style = Paint.Style.FILL
        paint.color = if (active) primary else withAlpha(metal, 210)
        canvas.drawCircle(rect.centerX(), rect.centerY(), r, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = primary
        canvas.drawCircle(rect.centerX(), rect.centerY(), r, paint)
    }

    private fun getBatteryPercent(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0 && scale > 0) (level * 100) / scale else 100
    }

        private fun getRamUsagePercent(): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        if (info.totalMem <= 0L) return 0
        val used = info.totalMem - info.availMem
        return ((used * 100L) / info.totalMem).toInt().coerceIn(0, 100)
    }
}
