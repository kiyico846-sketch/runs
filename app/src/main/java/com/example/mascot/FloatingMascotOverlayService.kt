package com.example.mascot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlin.math.abs

/**
 * Serviço de avatar flutuante do Runs sobre outros aplicativos (SYSTEM_ALERT_WINDOW).
 * Totalmente opcional, arrastável pelo usuário e com toque rápido para retornar ao Runs.
 */
class FloatingMascotOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val sizeDp = intent?.getIntExtra(EXTRA_SIZE_DP, 68)?.coerceIn(52, 96) ?: 68
        val emotionKey = intent?.getStringExtra(EXTRA_EMOTION) ?: "FELIZ"

        if (action == ACTION_UPDATE && isRunning && overlayView != null) {
            updateOverlay(sizeDp, emotionKey)
            return START_STICKY
        }

        // Satisfy Android O+ startForegroundService() contract before any early return.
        startForegroundCompat()

        if (action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        attachOverlay(sizeDp, emotionKey)
        isRunning = overlayView != null
        if (!isRunning) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startForegroundCompat() {
        ensureChannel()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgsType)
    }

    private fun updateOverlay(sizeDp: Int, emotionKey: String) {
        val view = overlayView as? FloatingRunsView ?: return
        view.updateState(emotionKey)
        val params = layoutParams ?: return
        val pxSize = (sizeDp * resources.displayMetrics.density).toInt()
        if (params.width != pxSize || params.height != pxSize) {
            params.width = pxSize
            params.height = pxSize
            runCatching { windowManager?.updateViewLayout(view, params) }
        }
    }

    private fun attachOverlay(sizeDp: Int, emotionKey: String) {
        if (overlayView != null) {
            updateOverlay(sizeDp, emotionKey)
            return
        }
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        val pxSize = (sizeDp * density).toInt()
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            pxSize,
            pxSize,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (260 * density).toInt()
        }
        layoutParams = params

        val view = FloatingRunsView(this, emotionKey).apply {
            var initialX = 0
            var initialY = 0
            var touchX = 0f
            var touchY = 0f
            var moved = false

            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) moved = true
                        params.x = initialX + dx
                        params.y = initialY + dy
                        runCatching { wm.updateViewLayout(v, params) }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            v.performClick()
                            val openIntent = Intent(this@FloatingMascotOverlayService, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(openIntent)
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        val added = runCatching { wm.addView(view, params) }.isSuccess
        overlayView = if (added) view else null
    }

    override fun onDestroy() {
        isRunning = false
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_coach_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_coach_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, FloatingMascotOverlayService::class.java).apply { action = ACTION_STOP }
        val stopPi = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_runs_notification)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(pi)
            .addAction(0, "Ocultar", stopPi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    /**
     * Renderização 2D nativa leve do mascote Runs para o overlay (sincronizada com as cores e olhos da emoção).
     */
    private class FloatingRunsView(
        context: Context,
        private var emotionKey: String
    ) : View(context) {
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bodyColorFor(emotionKey)
            style = Paint.Style.FILL
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ringColorFor(emotionKey)
            style = Paint.Style.STROKE
        }
        private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = eyeColorFor(emotionKey)
            style = Paint.Style.FILL
        }
        private val eyeRect = RectF()

        fun updateState(newEmotionKey: String) {
            emotionKey = newEmotionKey
            bodyPaint.color = bodyColorFor(newEmotionKey)
            ringPaint.color = ringColorFor(newEmotionKey)
            eyePaint.color = eyeColorFor(newEmotionKey)
            invalidate()
        }

        private fun bodyColorFor(key: String): Int = when (key.uppercase()) {
            "CURIOSO" -> Color.parseColor("#0FB5B0")
            "EMPOLGADO" -> Color.parseColor("#FF9F0A")
            "CELEBRANDO" -> Color.parseColor("#30D158")
            "PENSANDO" -> Color.parseColor("#0A84FF")
            "FALANDO" -> Color.parseColor("#7C7AFF")
            "SUSPEITO" -> Color.parseColor("#FF4D7D")
            "ALERTA" -> Color.parseColor("#FF453A")
            "TRISTE" -> Color.parseColor("#475569")
            "DORMINDO" -> Color.parseColor("#171A2E")
            else -> Color.parseColor("#050608")
        }

        private fun eyeColorFor(key: String): Int = when (key.uppercase()) {
            "EMPOLGADO" -> Color.parseColor("#0B0D12")
            "OUVINDO" -> Color.parseColor("#5AC8FA")
            "DORMINDO" -> Color.parseColor("#E0E7FF")
            else -> Color.parseColor("#FFFFFF")
        }

        private fun ringColorFor(key: String): Int = when (key.uppercase()) {
            "CURIOSO" -> Color.parseColor("#5EEAD4")
            "EMPOLGADO" -> Color.parseColor("#FFD60A")
            "SUSPEITO" -> Color.parseColor("#FF9EBB")
            "ALERTA" -> Color.parseColor("#FF8A80")
            "PENSANDO" -> Color.parseColor("#60A5FA")
            "OUVINDO", "FELIZ" -> Color.parseColor("#38BDF8")
            "FALANDO" -> Color.parseColor("#A78BFA")
            "TRISTE" -> Color.parseColor("#64748B")
            "DORMINDO" -> Color.parseColor("#818CF8")
            "CELEBRANDO" -> Color.parseColor("#4ADE80")
            else -> Color.parseColor("#38BDF8")
        }

        override fun performClick(): Boolean {
            return super.performClick()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) * 0.42f
            ringPaint.strokeWidth = r * 0.10f

            canvas.drawCircle(cx, cy, r, bodyPaint)
            canvas.drawCircle(cx, cy, r, ringPaint)

            val eyeW = r * 0.21f
            val eyeH = when (emotionKey.uppercase()) {
                "DORMINDO" -> r * 0.10f
                "SUSPEITO" -> r * 0.15f
                else -> r * 0.48f
            }
            val spacing = r * 0.28f
            val corner = eyeW / 2f

            eyeRect.set(cx - spacing - eyeW / 2f, cy - eyeH / 2f, cx - spacing + eyeW / 2f, cy + eyeH / 2f)
            canvas.drawRoundRect(eyeRect, corner, corner, eyePaint)
            eyeRect.set(cx + spacing - eyeW / 2f, cy - eyeH / 2f, cx + spacing + eyeW / 2f, cy + eyeH / 2f)
            canvas.drawRoundRect(eyeRect, corner, corner, eyePaint)
        }
    }

    companion object {
        const val CHANNEL_ID = "runs_overlay_channel"
        const val NOTIFICATION_ID = 4202
        const val ACTION_START = "com.example.mascot.START_OVERLAY"
        const val ACTION_UPDATE = "com.example.mascot.UPDATE_OVERLAY"
        const val ACTION_STOP = "com.example.mascot.STOP_OVERLAY"
        const val EXTRA_SIZE_DP = "extra_size_dp"
        const val EXTRA_EMOTION = "extra_emotion"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context, sizeDp: Int, emotionKey: String) {
            val intent = Intent(context, FloatingMascotOverlayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SIZE_DP, sizeDp)
                putExtra(EXTRA_EMOTION, emotionKey)
            }
            if (isRunning) {
                intent.action = ACTION_UPDATE
                context.startService(intent)
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun update(context: Context, sizeDp: Int, emotionKey: String) {
            if (!isRunning) return
            val intent = Intent(context, FloatingMascotOverlayService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_SIZE_DP, sizeDp)
                putExtra(EXTRA_EMOTION, emotionKey)
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            if (!isRunning) return
            context.stopService(Intent(context, FloatingMascotOverlayService::class.java))
        }
    }
}
