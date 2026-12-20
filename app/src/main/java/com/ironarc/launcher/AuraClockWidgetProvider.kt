package com.ironarc.launcher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.RemoteViews
import java.util.Calendar

class AuraClockWidgetProvider : AppWidgetProvider() {

    companion object {
        private val handler = Handler(Looper.getMainLooper())
        private var ticker: Runnable? = null

        fun startTicker(context: Context) {
            if (ticker != null) return
            val appCtx = context.applicationContext
            ticker = object : Runnable {
                override fun run() {
                    val pm = appCtx.getSystemService(Context.POWER_SERVICE) as PowerManager
                    val mgr = AppWidgetManager.getInstance(appCtx)
                    val ids = mgr.getAppWidgetIds(ComponentName(appCtx, AuraClockWidgetProvider::class.java))

                    if (ids.isEmpty()) {
                        stopTicker()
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

        fun stopTicker() {
            ticker?.let { handler.removeCallbacks(it) }
            ticker = null
        }

        fun updateAllWidgets(context: Context, mgr: AppWidgetManager, ids: IntArray) {
            val seconds = Calendar.getInstance().get(Calendar.SECOND)
            val barBitmap = drawSecondsBar(seconds)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_aura_clock)
                views.setImageViewBitmap(R.id.seconds_bar, barBitmap)
                mgr.updateAppWidget(id, views)
            }
        }

        private fun drawSecondsBar(seconds: Int): Bitmap {
            val w = 480
            val h = 44
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val pad = 16f
            val cy = h / 2f
            val trackW = w - pad * 2f
            val progress = (seconds.coerceIn(0, 59)) / 59f
            val dotX = pad + trackW * progress

            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            // 1. Dim background track line
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = Color.parseColor("#4439FF14")
            canvas.drawLine(pad, cy, w - pad, cy, paint)

            // 2. Soft green glow under active line
            paint.strokeWidth = 9f
            paint.color = Color.parseColor("#3339FF14")
            canvas.drawLine(pad, cy, dotX, cy, paint)

            // 3. Crisp bright green active line
            paint.strokeWidth = 3.5f
            paint.color = Color.parseColor("#39FF14")
            canvas.drawLine(pad, cy, dotX, cy, paint)

            // 4. Moving hollow circle ("o") indicator
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#CC000000")
            canvas.drawCircle(dotX, cy, 8f, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3.5f
            paint.color = Color.parseColor("#39FF14")
            canvas.drawCircle(dotX, cy, 8f, paint)

            return bmp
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
        stopTicker()
    }
}
