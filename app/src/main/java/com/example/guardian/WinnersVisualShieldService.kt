package com.example.guardian

import android.app.Activity
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.RunsApplication
import com.example.ai.VisualVerdict
import com.example.ai.WinnersAiEngine
import com.example.mascot.FloatingMascotOverlayService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

enum class VisualShieldMode {
    ACCESSIBILITY_SNAPSHOT,
    MEDIA_PROJECTION
}

data class VisualShieldStatus(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val mode: VisualShieldMode = VisualShieldMode.ACCESSIBILITY_SNAPSHOT,
    val lastCheckedAtMs: Long = 0L,
    val lastVerdict: VisualVerdict = VisualVerdict.SAFE,
    val lastMessage: String = "",
    val lastError: String? = null,
    val blocksToday: Int = 0
)

/**
 * Escudo Visual IA em primeiro plano (MediaProjection):
 * - Captura frames redimensionados periodicamente APENAS em memória (nunca guarda no disco).
 * - Ignora ecrã desligado, ecrã de bloqueio, o próprio Winners e frames estáticos repetidos.
 * - Analisa via Firebase AI Logic (Gemini) para detetar nudez, conteúdo adulto ou sugestivo.
 * - Fornece botões rápidos de Pausar/Retomar e Parar diretamente na notificação persistente.
 */
class WinnersVisualShieldService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scanJob: Job? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureWidth: Int = 360
    private var captureHeight: Int = 640
    private var lastFrameHash: Long = 0L
    private var lastSuggestiveAlertMs: Long = 0L
    private var lastExplicitBlockMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped externally by user or OS.")
            cleanupAndStop()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                cleanupAndStop()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                val nextPaused = !_status.value.isPaused
                _status.value = _status.value.copy(isPaused = nextPaused)
                updateNotification()
                return START_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    _status.value = _status.value.copy(
                        isRunning = false,
                        lastError = "Permissão de captura de ecrã não concedida."
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                promoteToForeground()
                startProjection(resultCode, resultData)
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun promoteToForeground() {
        val notification = buildNotification(isPaused = _status.value.isPaused)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        releaseProjectionResources()
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching { mgr.getMediaProjection(resultCode, data) }.getOrNull()
        if (projection == null) {
            _status.value = _status.value.copy(
                isRunning = false,
                lastError = "Não foi possível iniciar a captura de ecrã neste aparelho."
            )
            stopSelf()
            return
        }

        val (w, h, densityDpi) = resolveScaledCaptureMetrics()
        captureWidth = w
        captureHeight = h

        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
        val display = projection.createVirtualDisplay(
            "WinnersVisualShield",
            w,
            h,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            null
        )

        mediaProjection = projection
        imageReader = reader
        virtualDisplay = display
        lastFrameHash = 0L

        _status.value = VisualShieldStatus(
            isRunning = true,
            isPaused = false,
            lastMessage = "Escudo visual IA ativo."
        )
        updateNotification()

        scope.launch {
            (applicationContext as RunsApplication).preferences.setVisualShieldDesired(true)
        }

        startScanLoop()
    }

    private fun startScanLoop() {
        scanJob?.cancel()
        scanJob = scope.launch {
            val app = applicationContext as RunsApplication
            // Pequena espera inicial para evitar analisar o diálogo de consentimento
            delay(2_200L)
            while (isActive && _status.value.isRunning) {
                val intervalSec = app.preferences.getVisualScanIntervalSecondsSnapshot().coerceIn(5, 20)
                if (!_status.value.isPaused && shouldCaptureNow()) {
                    val frame = grabBitmapFromReader()
                    if (frame != null) {
                        try {
                            val signature = computeSparseHash(frame)
                            if (signature != lastFrameHash) {
                                lastFrameHash = signature
                                analyzeFrame(app, frame)
                            }
                        } finally {
                            if (!frame.isRecycled) frame.recycle()
                        }
                    }
                }
                delay(intervalSec * 1_000L)
            }
        }
    }

    private fun shouldCaptureNow(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return false
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isKeyguardLocked) return false
        val fgPkg = RunsBrowserShieldService.currentForegroundPackage
        if (fgPkg == packageName) return false
        return true
    }

    private fun grabBitmapFromReader(): Bitmap? {
        val reader = imageReader ?: return null
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return null
        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val rawWidth = image.width + rowPadding / max(1, pixelStride)
            val full = Bitmap.createBitmap(rawWidth, image.height, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(buffer)
            val cropped = if (rawWidth != image.width) {
                val c = Bitmap.createBitmap(full, 0, 0, image.width, image.height)
                full.recycle()
                c
            } else {
                full
            }
            scaleDown(cropped, maxDim = 512)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read frame from ImageReader", e)
            null
        } finally {
            image.close()
        }
    }

    private fun scaleDown(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(src.width, src.height)
        if (maxSide <= maxDim) return src
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val dstW = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val dstH = (src.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, dstW, dstH, true)
        if (scaled != src) src.recycle()
        return scaled
    }

    private fun computeSparseHash(bmp: Bitmap): Long {
        var h = 1125899906842597L
        val stepX = max(1, bmp.width / 8)
        val stepY = max(1, bmp.height / 8)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                h = 31L * h + bmp.getPixel(x, y).toLong()
                x += stepX
            }
            y += stepY
        }
        return h
    }

    private suspend fun analyzeFrame(app: RunsApplication, frame: Bitmap) {
        try {
            val analysis = WinnersAiEngine.analyzeScreenFrame(frame)
            val now = System.currentTimeMillis()
            val fgPkg = RunsBrowserShieldService.currentForegroundPackage.ifBlank { "Ecrã atual" }

            _status.value = _status.value.copy(
                lastCheckedAtMs = now,
                lastVerdict = analysis.verdict,
                lastMessage = analysis.shortMessagePt,
                lastError = null
            )

            when (analysis.verdict) {
                VisualVerdict.ADULT_EXPLICIT -> {
                    if (analysis.confidence >= 60 && now - lastExplicitBlockMs > 4_000L) {
                        lastExplicitBlockMs = now
                        _status.value = _status.value.copy(blocksToday = _status.value.blocksToday + 1)

                        val msg = analysis.shortMessagePt
                        val blocked = RunsBrowserShieldService.enforceVisualBlock(
                            targetLabel = fgPkg,
                            reason = msg
                        )
                        if (!blocked) {
                            ContentShieldActivity.launch(
                                context = this,
                                blockedTarget = fgPkg,
                                reason = msg
                            )
                        }
                        FloatingMascotOverlayService.wake(
                            context = this,
                            emotionKey = "ALERTA",
                            message = msg,
                            expressionKey = "alert_pulse"
                        )
                        app.repository.logEvent("VISUAL_ADULT_BLOCKED", fgPkg, "IA detetou ${analysis.category} (${analysis.confidence}%)")
                        app.repository.recordMascotEvent("VISUAL_ADULT_BLOCKED", "ALERTA", msg)
                        app.repository.addCoachMessage("COACH", msg, "ALERTA")
                    }
                }

                VisualVerdict.SUGGESTIVE -> {
                    if (analysis.confidence >= 65 && now - lastSuggestiveAlertMs > 20_000L) {
                        lastSuggestiveAlertMs = now
                        val msg = analysis.shortMessagePt
                        FloatingMascotOverlayService.wake(
                            context = this,
                            emotionKey = "SUSPEITO",
                            message = msg,
                            expressionKey = "alert_pulse"
                        )
                        app.repository.logEvent("VISUAL_SUGGESTIVE_WARNING", fgPkg, "IA detetou conteúdo sugestivo (${analysis.confidence}%)")
                        app.repository.recordMascotEvent("VISUAL_SUGGESTIVE_WARNING", "SUSPEITO", msg)
                        app.repository.addCoachMessage("COACH", msg, "SUSPEITO")
                    }
                }

                VisualVerdict.SAFE -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Visual AI analysis failed", e)
            _status.value = _status.value.copy(
                lastCheckedAtMs = System.currentTimeMillis(),
                lastError = e.localizedMessage ?: "Falha temporária na análise visual IA."
            )
        }
    }

    private fun resolveScaledCaptureMetrics(): Triple<Int, Int, Int> {
        val dm = DisplayMetrics()
        val displayManager = getSystemService(DisplayManager::class.java)
        val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        @Suppress("DEPRECATION")
        defaultDisplay?.getRealMetrics(dm)
        val rawW = if (dm.widthPixels > 0) dm.widthPixels else 1080
        val rawH = if (dm.heightPixels > 0) dm.heightPixels else 1920
        val density = if (dm.densityDpi > 0) dm.densityDpi else DisplayMetrics.DENSITY_DEFAULT
        val maxSide = max(rawW, rawH)
        val scale = if (maxSide > 720) 720f / maxSide.toFloat() else 1f
        val w = (rawW * scale).roundToInt().coerceAtLeast(240)
        val h = (rawH * scale).roundToInt().coerceAtLeast(240)
        return Triple(w, h, density)
    }

    private fun cleanupAndStop() {
        scanJob?.cancel()
        scanJob = null
        releaseProjectionResources()
        _status.value = _status.value.copy(isRunning = false, isPaused = false)
        scope.launch {
            (applicationContext as RunsApplication).preferences.setVisualShieldDesired(false)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseProjectionResources() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
    }

    override fun onDestroy() {
        scanJob?.cancel()
        releaseProjectionResources()
        _status.value = _status.value.copy(isRunning = false, isPaused = false)
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_protection_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_protection_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WinnersVisualShieldService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, WinnersVisualShieldService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val statusText = if (isPaused) {
            "Pausado — toca em Retomar para continuar."
        } else {
            getString(R.string.visual_shield_notification_text)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.runs_logo_blue)
            .setContentTitle(getString(R.string.visual_shield_notification_title))
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(
                0,
                getString(if (isPaused) R.string.visual_shield_resume else R.string.visual_shield_pause),
                pauseIntent
            )
            .addAction(0, getString(R.string.visual_shield_stop), stopIntent)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(_status.value.isPaused))
    }

    companion object {
        private const val TAG = "VisualShieldSvc"
        private const val CHANNEL_ID = "winners_visual_shield"
        private const val NOTIFICATION_ID = 4108
        private const val ACTION_START = "com.example.action.VISUAL_SHIELD_START"
        private const val ACTION_STOP = "com.example.action.VISUAL_SHIELD_STOP"
        private const val ACTION_TOGGLE_PAUSE = "com.example.action.VISUAL_SHIELD_TOGGLE_PAUSE"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"

        private val _status = MutableStateFlow(VisualShieldStatus())
        val status: StateFlow<VisualShieldStatus> = _status.asStateFlow()

        fun updateExternalStatus(transform: (VisualShieldStatus) -> VisualShieldStatus) {
            _status.value = transform(_status.value)
        }

        fun start(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, WinnersVisualShieldService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, WinnersVisualShieldService::class.java).apply {
                    action = ACTION_STOP
                }
            )
        }

        fun togglePause(context: Context) {
            context.startService(
                Intent(context, WinnersVisualShieldService::class.java).apply {
                    action = ACTION_TOGGLE_PAUSE
                }
            )
        }
    }
}
