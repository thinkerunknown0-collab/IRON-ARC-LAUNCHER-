package com.ironarc.launcher

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AuraClockWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val ACTION_WAKE = "com.ironarc.launcher.ACTION_WIDGET_WAKE"
        private val handler = Handler(Looper.getMainLooper())
        private var ticker: Runnable? = null

        fun startTicker(context: Context) {
            val appCtx = context.applicationContext
            scheduleHeartbeat(appCtx)
            if (ticker != null) return

            ticker = object : Runnable {
                override fun run() {
                    val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
                    val mgr = AppWidgetManager.getInstance(appCtx)
                    val ids = mgr.getAppWidgetIds(
                        ComponentName(appCtx, AuraClockWidgetProvider::class.java)
                    )

                    if (ids.isEmpty()) {
                        stopTicker(appCtx)
                        return
                    }

                    if (pm.isInteractive) {
                        updateAllWidgets(appCtx, mgr, ids)
                    }
                    handler.postDelayed(this, 1000L)
                }
            }
            handler.post(ticker!!)
        }

        fun stopTicker(context: Context) {
            ticker?.let { handler.removeCallbacks(it) }
            ticker = null
            cancelHeartbeat(context.applicationContext)
        }

        private fun getWakePendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, AuraClockWidgetProvider::class.java).apply {
                action = ACTION_WAKE
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            return PendingIntent.getBroadcast(context, 101, intent, flags)
        }

        private fun scheduleHeartbeat(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.set(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + 60_000L,
                getWakePendingIntent(context)
            )
        }

        private fun cancelHeartbeat(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(getWakePendingIntent(context))
        }

        fun updateAllWidgets(context: Context, mgr: AppWidgetManager, ids: IntArray) {
            val cal = Calendar.getInstance()
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(cal.time)
            val dateStr = SimpleDateFormat("EEEE MMMM d", Locale.getDefault()).format(cal.time)
            val seconds = cal.get(Calendar.SECOND)

            val bitmap = draw3DClock(timeStr, dateStr, seconds)
            val tapIntent = getWakePendingIntent(context)

            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_aura_clock)
                views.setImageViewBitmap(R.id.clock_canvas, bitmap)
                views.setOnClickPendingIntent(R.id.widget_root, tapIntent)
                mgr.updateAppWidget(id, views)
            }
        }

        private fun draw3DClock(timeStr: String, dateStr: String, seconds: Int): Bitmap {
            val w = 560
            val h = 260
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val cx = w / 2f

            // --- 1. 3D EXTRUDED TIME DIGITS ---
            val timeY = 128f
            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = 122f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                letterSpacing = 0.06f
            }

            // Soft drop shadow behind extrusion
            timePaint.style = Paint.Style.FILL
            timePaint.color = Color.parseColor("#88000000")
            canvas.drawText(timeStr, cx + 12f, timeY + 18f, timePaint)

            // 8-layer 3D block extrusion
            val depth = 8
            for (i in depth downTo 1) {
                val ratio = i.toFloat() / depth
                val shade = (25 + (1f - ratio) * 45).toInt()
                timePaint.color = Color.rgb(shade / 2, shade + 25, shade / 2)
                canvas.drawText(timeStr, cx + i * 1.4f, timeY + i * 2.0f, timePaint)
            }

            // Neon green 3D rim outline
            timePaint.style = Paint.Style.STROKE
            timePaint.strokeWidth = 5f
            timePaint.color = Color.parseColor("#39FF14")
            canvas.drawText(timeStr, cx, timeY, timePaint)

            // Metallic white-to-silver front bevel face
            timePaint.style = Paint.Style.FILL
            timePaint.shader = LinearGradient(
                0f, timeY - 95f, 0f, timeY + 10f,
                intArrayOf(
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#E6F5E6"),
                    Color.parseColor("#9AB89A")
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawText(timeStr, cx, timeY, timePaint)
            timePaint.shader = null

            // --- 2. GLOWING NEON SECONDS BAR ---
            val barY = 172f
            val pad = 42f
            val trackW = w - pad * 2f
            val progress = seconds.coerceIn(0, 59) / 59f
            val dotX = pad + trackW * progress

            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)

            // Dim track
            barPaint.style = Paint.Style.STROKE
            barPaint.strokeWidth = 3.5f
            barPaint.color = Color.parseColor("#4439FF14")
            canvas.drawLine(pad, barY, w - pad, barY, barPaint)

            // Outer green glow
            barPaint.strokeWidth = 11f
            barPaint.color = Color.parseColor("#3339FF14")
            canvas.drawLine(pad, barY, dotX, barY, barPaint)

            // Crisp active line
            barPaint.strokeWidth = 4f
            barPaint.color = Color.parseColor("#39FF14")
            canvas.drawLine(pad, barY, dotX, barY, barPaint)

            // Moving hollow "o" ring with 3D shadow
            barPaint.style = Paint.Style.FILL
            barPaint.color = Color.parseColor("#DD000000")
            canvas.drawCircle(dotX + 1.5f, barY + 2f, 9f, barPaint)

            barPaint.style = Paint.Style.STROKE
            barPaint.strokeWidth = 3.5f
            barPaint.color = Color.parseColor("#39FF14")
            canvas.drawCircle(dotX, barY, 8.5f, barPaint)

            // --- 3. 3D SHADOWED DATE ---
            val dateY = 228f
            val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = 32f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                letterSpacing = 0.05f
            }

            // 3D shadow
            datePaint.style = Paint.Style.FILL
            datePaint.color = Color.parseColor("#AA000000")
            canvas.drawText(dateStr, cx + 3f, dateY + 4f, datePaint)

            // Dark outline
            datePaint.style = Paint.Style.STROKE
            datePaint.strokeWidth = 4f
            datePaint.color = Color.parseColor("#CC000000")
            canvas.drawText(dateStr, cx, dateY, datePaint)

            // Crisp white fill
            datePaint.style = Paint.Style.FILL
            datePaint.color = Color.WHITE
            canvas.drawText(dateStr, cx, dateY, datePaint)

            return bmp
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WAKE) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(
                ComponentName(context, AuraClockWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                updateAllWidgets(context, mgr, ids)
                startTicker(context)
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAllWidgets(context, appWidgetManager, appWidgetIds)
        startTicker(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        startTicker(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        stopTicker(context)
    }
}
