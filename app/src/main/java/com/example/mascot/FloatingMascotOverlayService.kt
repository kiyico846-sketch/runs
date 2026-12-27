package com.example.mascot

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Serviço de avatar flutuante animado do Runs sobre outros aplicativos (SYSTEM_ALERT_WINDOW).
 * - Renderiza os estilos AIMO Pro (Aura Vítreo) e AIMO Flat com piscar natural, sorrir, piscadela e alerta;
 * - Exibe balões curtos contextuais que invertem automaticamente de lado conforme a borda do ecrã;
 * - Desaparece suavemente após inatividade (pausando a animação e libertando toques) e
 *   reaparece de imediato em infrações, bloqueios, Modo Sono ou comandos da API externa.
 */
class FloatingMascotOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var mascotRow: LinearLayout? = null
    private var mascotView: FloatingRunsView? = null
    private var bubbleView: TextView? = null
    private var quickPanel: QuickCoachOverlayPanel? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private val overlayScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoHideRunnable = Runnable { fadeOutAndHide() }
    private val hideBubbleRunnable = Runnable { hideBubbleOnly() }

    private var currentSizeDp: Int = 68
    private var currentEmotionKey: String = "FELIZ"
    private var currentStyleKey: String = MascotVisualStyle.AURA_GLASS.key
    private var autoHideEnabled: Boolean = true
    private var autoHideSeconds: Int = 8
    private var isHidden: Boolean = false
    private var isQuickPanelOpen: Boolean = false
    private var bubbleOnLeft: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val sizeDp = intent?.getIntExtra(EXTRA_SIZE_DP, currentSizeDp)?.coerceIn(52, 96) ?: currentSizeDp
        val emotionKey = intent?.getStringExtra(EXTRA_EMOTION) ?: currentEmotionKey
        val styleKey = intent?.getStringExtra(EXTRA_STYLE) ?: currentStyleKey
        val expressionKey = intent?.getStringExtra(EXTRA_EXPRESSION)
        val message = intent?.getStringExtra(EXTRA_MESSAGE)
        if (intent?.hasExtra(EXTRA_AUTO_HIDE_ENABLED) == true) {
            autoHideEnabled = intent.getBooleanExtra(EXTRA_AUTO_HIDE_ENABLED, true)
        }
        if (intent?.hasExtra(EXTRA_AUTO_HIDE_SECONDS) == true) {
            autoHideSeconds = intent.getIntExtra(EXTRA_AUTO_HIDE_SECONDS, 8).coerceIn(4, 30)
        }

        if (action == ACTION_UPDATE && isRunning && rootContainer != null) {
            currentSizeDp = sizeDp
            currentEmotionKey = emotionKey
            currentStyleKey = styleKey
            updateOverlayVisuals(
                sizeDp = sizeDp,
                emotionKey = emotionKey,
                styleKey = styleKey,
                expressionKey = expressionKey,
                message = message,
                wakeIfHidden = false
            )
            return START_STICKY
        }

        if (action == ACTION_WAKE && isRunning && rootContainer != null) {
            currentEmotionKey = emotionKey
            currentStyleKey = styleKey
            updateOverlayVisuals(
                sizeDp = sizeDp,
                emotionKey = emotionKey,
                styleKey = styleKey,
                expressionKey = expressionKey ?: MascotExpression.BLINK.key,
                message = message,
                wakeIfHidden = true
            )
            return START_STICKY
        }

        if (action == ACTION_OPEN_QUICK_COACH) {
            val fgPkg = intent.getStringExtra(EXTRA_FOREGROUND_PKG)
            if (isRunning && rootContainer != null) {
                openQuickCoachPanel(fgPkg)
                return START_STICKY
            }
            startForegroundCompat()
            if (!Settings.canDrawOverlays(this)) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            currentSizeDp = sizeDp
            currentEmotionKey = emotionKey
            currentStyleKey = styleKey
            attachOverlay(
                sizeDp = sizeDp,
                emotionKey = emotionKey,
                styleKey = styleKey,
                expressionKey = expressionKey ?: MascotExpression.WAVE.key,
                message = message ?: "Como posso ajudar agora?"
            )
            isRunning = rootContainer != null
            if (isRunning) {
                openQuickCoachPanel(fgPkg)
                return START_STICKY
            }
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        // Satisfy Android O+ startForegroundService() contract before any early return.
        startForegroundCompat()

        if (action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        currentSizeDp = sizeDp
        currentEmotionKey = emotionKey
        currentStyleKey = styleKey
        attachOverlay(
            sizeDp = sizeDp,
            emotionKey = emotionKey,
            styleKey = styleKey,
            expressionKey = expressionKey ?: MascotExpression.SMILE.key,
            message = message ?: "Estou contigo! Foco ativo."
        )
        isRunning = rootContainer != null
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

    private fun updateOverlayVisuals(
        sizeDp: Int,
        emotionKey: String,
        styleKey: String,
        expressionKey: String?,
        message: String?,
        wakeIfHidden: Boolean
    ) {
        val mView = mascotView ?: return
        val expr = expressionKey?.let { MascotExpression.fromKey(it) }
        mView.updateState(emotionKey, styleKey, expr)

        val density = resources.displayMetrics.density
        val pxSize = (sizeDp * density).toInt()
        val mParams = mView.layoutParams as? LinearLayout.LayoutParams
        if (mParams != null && (mParams.width != pxSize || mParams.height != pxSize)) {
            mParams.width = pxSize
            mParams.height = pxSize
            mView.layoutParams = mParams
        }

        updateBubbleStyle(emotionKey)
        if (!message.isNullOrBlank()) {
            showBubble(message.trim().take(120))
        }

        if (wakeIfHidden) {
            if (expr == MascotExpression.ALERT_PULSE) {
                pulseHaptic()
            }
            popInAndShow(hasMessage = !message.isNullOrBlank())
        } else if (!isHidden) {
            syncBubbleSide()
            rootContainer?.let { rc ->
                layoutParams?.let { lp -> runCatching { windowManager?.updateViewLayout(rc, lp) } }
            }
            if (!autoHideEnabled) {
                mainHandler.removeCallbacks(autoHideRunnable)
            } else {
                scheduleAutoHide(hasMessage = !message.isNullOrBlank())
            }
        }
    }

    private fun attachOverlay(
        sizeDp: Int,
        emotionKey: String,
        styleKey: String,
        expressionKey: String,
        message: String
    ) {
        if (rootContainer != null) {
            updateOverlayVisuals(sizeDp, emotionKey, styleKey, expressionKey, message, wakeIfHidden = true)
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
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (14 * density).toInt()
            y = (220 * density).toInt()
        }
        layoutParams = params

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            clipChildren = false
            clipToPadding = false
        }

        val mRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val mView = FloatingRunsView(this, emotionKey, styleKey).apply {
            layoutParams = LinearLayout.LayoutParams(pxSize, pxSize)
            setOnTouchListener(createDragTouchListener(wm, params, container))
            updateState(emotionKey, styleKey, MascotExpression.fromKey(expressionKey))
        }

        val bView = TextView(this).apply {
            maxWidth = (210 * density).toInt()
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(2f * density, 1f)
            val padH = (12 * density).toInt()
            val padV = (8 * density).toInt()
            setPadding(padH, padV, padH, padV)
            elevation = 8f * density
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = (8 * density).toInt()
                marginEnd = (8 * density).toInt()
            }
            setOnClickListener {
                hideBubbleOnly()
                openQuickCoachPanel(null)
            }
        }

        bubbleOnLeft = false
        mRow.addView(mView)
        mRow.addView(bView)
        container.addView(mRow)

        val panel = QuickCoachOverlayPanel(
            context = this,
            scope = overlayScope,
            onReaction = { emo, expr ->
                currentEmotionKey = emo
                mascotView?.updateState(emo, currentStyleKey, MascotExpression.fromKey(expr))
                updateBubbleStyle(emo)
            },
            onOpenFullApp = {
                closeQuickCoachPanel()
                openMainApp()
            },
            onClose = {
                closeQuickCoachPanel()
            }
        )
        (panel.rootView.layoutParams as? LinearLayout.LayoutParams)?.topMargin = (8 * density).toInt()
        panel.rootView.visibility = View.GONE
        container.addView(panel.rootView)

        rootContainer = container
        mascotRow = mRow
        mascotView = mView
        bubbleView = bView
        quickPanel = panel
        updateBubbleStyle(emotionKey)

        val added = runCatching { wm.addView(container, params) }.isSuccess
        if (!added) {
            rootContainer = null
            mascotRow = null
            mascotView = null
            bubbleView = null
            quickPanel = null
            return
        }

        showBubble(message.trim().take(120))
        popInAndShow(hasMessage = true)
    }

    private fun createDragTouchListener(
        wm: WindowManager,
        params: WindowManager.LayoutParams,
        container: LinearLayout
    ): View.OnTouchListener {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        return View.OnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    mainHandler.removeCallbacks(autoHideRunnable)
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
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        v.performClick()
                        mascotView?.triggerExpression(MascotExpression.SMILE)
                        if (isQuickPanelOpen) {
                            closeQuickCoachPanel()
                        } else {
                            openQuickCoachPanel(null)
                        }
                    } else {
                        syncBubbleSide()
                    }
                    if (!isQuickPanelOpen) {
                        scheduleAutoHide(hasMessage = bubbleView?.visibility == View.VISIBLE)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (!isQuickPanelOpen) {
                        scheduleAutoHide(hasMessage = bubbleView?.visibility == View.VISIBLE)
                    }
                    false
                }
                else -> false
            }
        }
    }

    private fun openQuickCoachPanel(foregroundPkg: String?) {
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        val panel = quickPanel ?: return
        mainHandler.removeCallbacks(autoHideRunnable)
        hideBubbleOnly()

        isQuickPanelOpen = true
        isHidden = false
        container.visibility = View.VISIBLE
        container.alpha = 1f
        container.scaleX = 1f
        container.scaleY = 1f
        mascotView?.resumeAnimation()

        // Habilita foco/teclado apenas enquanto o mini-painel está aberto sobre a app atual.
        val density = resources.displayMetrics.density
        params.flags = (params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()) and
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        params.x = (14 * density).toInt()
        params.y = (84 * density).toInt()
        runCatching { windowManager?.updateViewLayout(container, params) }

        panel.prepareForOpen(foregroundPkg, currentEmotionKey)
        panel.rootView.visibility = View.VISIBLE
        panel.rootView.alpha = 0f
        panel.rootView.scaleY = 0.92f
        panel.rootView.animate()
            .alpha(1f)
            .scaleY(1f)
            .setDuration(200L)
            .setInterpolator(OvershootInterpolator(1.1f))
            .start()
    }

    private fun closeQuickCoachPanel() {
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        val panel = quickPanel ?: return
        if (!isQuickPanelOpen) return
        panel.hideKeyboard()
        isQuickPanelOpen = false
        panel.rootView.visibility = View.GONE

        // Restaura imediatamente FLAG_NOT_FOCUSABLE para não interferir com o ecrã subjacente.
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        runCatching { windowManager?.updateViewLayout(container, params) }
        scheduleAutoHide(hasMessage = false)
    }

    private fun syncBubbleSide() {
        val container = rootContainer ?: return
        val mRow = mascotRow ?: return
        val mView = mascotView ?: return
        val bView = bubbleView ?: return
        val params = layoutParams ?: return
        val screenW = resources.displayMetrics.widthPixels
        val shouldBeLeft = params.x > (screenW / 2 - (mView.width.coerceAtLeast(1) / 2))
        if (shouldBeLeft != bubbleOnLeft) {
            bubbleOnLeft = shouldBeLeft
            mRow.removeAllViews()
            if (bubbleOnLeft) {
                mRow.addView(bView)
                mRow.addView(mView)
            } else {
                mRow.addView(mView)
                mRow.addView(bView)
            }
            runCatching { windowManager?.updateViewLayout(container, params) }
        }
    }

    private fun updateBubbleStyle(emotionKey: String) {
        val bView = bubbleView ?: return
        val density = resources.displayMetrics.density
        val accent = FloatingRunsView.ringColorFor(emotionKey)
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * density
            setColor(Color.parseColor("#E6101522"))
            setStroke((1.3f * density).toInt().coerceAtLeast(1), withAlpha(accent, 210))
        }
        bView.background = bg
    }

    private fun showBubble(text: String) {
        val bView = bubbleView ?: return
        mainHandler.removeCallbacks(hideBubbleRunnable)
        bView.text = text
        syncBubbleSide()
        bView.alpha = 0f
        bView.scaleX = 0.86f
        bView.scaleY = 0.86f
        bView.visibility = View.VISIBLE
        bView.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(240L)
            .setInterpolator(OvershootInterpolator(1.25f))
            .start()
        val bubbleReadMs = (autoHideSeconds.coerceAtLeast(6) * 1000L).coerceAtMost(12_000L)
        mainHandler.postDelayed(hideBubbleRunnable, bubbleReadMs)
    }

    private fun hideBubbleOnly() {
        val bView = bubbleView ?: return
        if (bView.visibility != View.VISIBLE) return
        bView.animate()
            .alpha(0f)
            .scaleX(0.88f)
            .scaleY(0.88f)
            .setDuration(200L)
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    bView.visibility = View.GONE
                    bView.animate().setListener(null)
                }
            })
            .start()
    }

    private fun popInAndShow(hasMessage: Boolean) {
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        mainHandler.removeCallbacks(autoHideRunnable)

        // Restore touch interception immediately when waking.
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        runCatching { windowManager?.updateViewLayout(container, params) }

        val wasHidden = isHidden
        isHidden = false
        container.visibility = View.VISIBLE
        mascotView?.resumeAnimation()

        if (wasHidden || container.alpha < 0.99f) {
            container.animate().cancel()
            container.alpha = 0f
            container.scaleX = 0.62f
            container.scaleY = 0.62f
            container.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(320L)
                .setInterpolator(OvershootInterpolator(1.45f))
                .setListener(null)
                .start()
        }

        scheduleAutoHide(hasMessage)
    }

    private fun scheduleAutoHide(hasMessage: Boolean) {
        mainHandler.removeCallbacks(autoHideRunnable)
        if (!autoHideEnabled || isQuickPanelOpen) return
        val delaySec = if (hasMessage) maxOf(autoHideSeconds, 6) else autoHideSeconds
        mainHandler.postDelayed(autoHideRunnable, delaySec * 1000L)
    }

    private fun fadeOutAndHide() {
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        if (isHidden || isQuickPanelOpen) return

        mainHandler.removeCallbacks(hideBubbleRunnable)
        container.animate().cancel()
        container.animate()
            .alpha(0f)
            .scaleX(0.72f)
            .scaleY(0.72f)
            .setDuration(340L)
            .setInterpolator(AccelerateInterpolator())
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    isHidden = true
                    bubbleView?.visibility = View.GONE
                    container.visibility = View.INVISIBLE
                    // Disable touch interception so other apps are never blocked.
                    params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    runCatching { windowManager?.updateViewLayout(container, params) }
                    // Pause animator while hidden for zero animation battery draw.
                    mascotView?.pauseAnimation()
                    container.animate().setListener(null)
                }
            })
            .start()
    }

    private fun openMainApp() {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(openIntent) }
    }

    private fun pulseHaptic() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(70L)
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        isQuickPanelOpen = false
        overlayScope.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        mascotView?.stopAnimation()
        rootContainer?.let { runCatching { windowManager?.removeView(it) } }
        rootContainer = null
        mascotRow = null
        mascotView = null
        bubbleView = null
        quickPanel = null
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
     * Renderização 2D animada acelerada por hardware para o mascote Runs flutuante.
     * Suporta AIMO Pro (Aura Vítreo) e AIMO Flat, 7 formas geométricas, piscar natural,
     * olhos inclinados (~13°), sorrir (^ ^), piscadela, aceno e pulso de alerta.
     */
    private class FloatingRunsView(
        context: Context,
        private var emotionKey: String,
        private var styleKey: String
    ) : View(context) {

        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val nebulaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        private val specularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val eyeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val eyeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val shapePath = Path()
        private val eyePath = Path()
        private val tempRect = RectF()

        private var activeExpression: MascotExpression = MascotExpression.NONE
        private var expressionStartMs: Long = 0L
        private var expressionDurationMs: Long = 1600L

        private var lastFrameMs: Long = SystemClock.uptimeMillis()
        private var clockSeconds: Float = 0f
        private var blinkCycleStartMs: Long = SystemClock.uptimeMillis() + 1800L

        private var cachedW = 0
        private var cachedH = 0
        private var cachedEmotionKey = ""

        private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 16_000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val now = SystemClock.uptimeMillis()
                val dt = ((now - lastFrameMs).coerceIn(0L, 64L)) / 1000f
                lastFrameMs = now
                clockSeconds += dt
                if (activeExpression != MascotExpression.NONE && now - expressionStartMs > expressionDurationMs) {
                    activeExpression = MascotExpression.NONE
                }
                invalidate()
            }
        }

        init {
            setLayerType(LAYER_TYPE_HARDWARE, null)
            applyPalette()
            animator.start()
        }

        fun updateState(newEmotionKey: String, newStyleKey: String, expression: MascotExpression? = null) {
            emotionKey = newEmotionKey
            styleKey = newStyleKey
            applyPalette()
            cachedEmotionKey = ""
            if (expression != null && expression != MascotExpression.NONE) {
                triggerExpression(expression)
            }
            invalidate()
        }

        fun triggerExpression(expr: MascotExpression) {
            activeExpression = expr
            val now = SystemClock.uptimeMillis()
            expressionStartMs = now
            expressionDurationMs = when (expr) {
                MascotExpression.BLINK -> 320L
                MascotExpression.SMILE -> 1700L
                MascotExpression.WINK -> 1400L
                MascotExpression.WAVE -> 1600L
                MascotExpression.ALERT_PULSE -> 2600L
                MascotExpression.NONE -> 0L
            }
            if (expr == MascotExpression.BLINK) {
                blinkCycleStartMs = now
            }
            invalidate()
        }

        fun pauseAnimation() {
            if (animator.isRunning && !animator.isPaused) {
                animator.pause()
            }
        }

        fun resumeAnimation() {
            lastFrameMs = SystemClock.uptimeMillis()
            when {
                animator.isPaused -> animator.resume()
                !animator.isStarted -> animator.start()
            }
            invalidate()
        }

        fun stopAnimation() {
            animator.cancel()
        }

        override fun performClick(): Boolean {
            return super.performClick()
        }

        private fun applyPalette() {
            val bodyColor = bodyColorFor(emotionKey)
            val ringColor = ringColorFor(emotionKey)
            val isAura = styleKey.equals(MascotVisualStyle.AURA_GLASS.key, ignoreCase = true)
            bodyPaint.color = bodyColor
            eyeStrokePaint.color = if (isAura) eyeColorFor(emotionKey) else contrastEyeColorFor(bodyColor)
            eyeFillPaint.color = eyeStrokePaint.color
            rimPaint.color = if (isAura) {
                if (isDarkBody(emotionKey)) withAlpha(ringColor, 225) else withAlpha(Color.WHITE, 118)
            } else {
                Color.TRANSPARENT
            }
        }

        private fun rebuildShadersIfNeeded(cx: Float, cy: Float, r: Float) {
            if (cachedW == width && cachedH == height && cachedEmotionKey == emotionKey) return
            cachedW = width
            cachedH = height
            cachedEmotionKey = emotionKey

            val ring = ringColorFor(emotionKey)
            val dark = isDarkBody(emotionKey)
            haloPaint.shader = RadialGradient(
                cx, cy, r * 1.38f,
                intArrayOf(withAlpha(ring, if (dark) 120 else 96), Color.TRANSPARENT),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            gradientPaint.shader = LinearGradient(
                cx, cy - r * 1.15f, cx, cy + r * 1.15f,
                intArrayOf(withAlpha(Color.BLACK, if (dark) 56 else 44), Color.TRANSPARENT, withAlpha(ring, if (dark) 115 else 88)),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            specularPaint.shader = LinearGradient(
                cx, cy - r * 0.96f, cx, cy - r * 0.22f,
                intArrayOf(withAlpha(Color.WHITE, if (dark) 78 else 94), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return

            val now = SystemClock.uptimeMillis()
            val isAura = styleKey.equals(MascotVisualStyle.AURA_GLASS.key, ignoreCase = true)
            val minDim = min(width, height).toFloat()
            val breathWave = sin(clockSeconds * 2.1f)
            val breathScale = 1f + 0.022f * breathWave
            val bobY = -minDim * 0.022f * breathWave

            val cx = width / 2f
            val cy = height / 2f + bobY
            val baseR = minDim * 0.36f
            val r = baseR * breathScale
            rebuildShadersIfNeeded(cx, cy, baseR)

            // Smooth cosine blink (natural AIMO rhythm every ~3.4s)
            val blinkScale = computeBlinkScale(now)
            val ringColor = ringColorFor(emotionKey)

            // Expanding alert pulse ring when triggered by infraction/API
            if (activeExpression == MascotExpression.ALERT_PULSE) {
                val p = ((now - expressionStartMs) % 720L) / 720f
                rimPaint.color = withAlpha(ringColor, ((1f - p) * 210f).toInt())
                rimPaint.strokeWidth = minDim * 0.045f * (1f - p * 0.5f)
                canvas.drawCircle(cx, cy, r * (1.06f + p * 0.28f), rimPaint)
            }

            // Soft outer aura halo in AIMO Pro mode
            if (isAura) {
                canvas.drawCircle(cx, cy, r * 1.32f, haloPaint)
            }

            // Gentle tilt wiggle for WAVE or subtle shake for ALERT_PULSE
            val tiltDeg = when (activeExpression) {
                MascotExpression.WAVE -> sin((now - expressionStartMs) / 90f) * 11f
                MascotExpression.ALERT_PULSE -> sin((now - expressionStartMs) / 48f) * 5.5f
                else -> sin(clockSeconds * 1.15f) * 2.5f
            }

            canvas.save()
            canvas.rotate(tiltDeg, cx, cy)

            buildShapePath(shapePath, emotionKey, cx, cy, r)
            canvas.drawPath(shapePath, bodyPaint)

            if (isAura) {
                canvas.save()
                canvas.clipPath(shapePath)

                // Deep vertical gradient ramp
                canvas.drawRect(cx - r * 1.3f, cy - r * 1.3f, cx + r * 1.3f, cy + r * 1.3f, gradientPaint)

                // Drifting nebula radial glow
                val nx = cx + cos(clockSeconds * 0.9f) * r * 0.14f
                val ny = cy + r * 0.34f + sin(clockSeconds * 0.9f) * r * 0.08f
                nebulaPaint.shader = RadialGradient(
                    nx, ny, r * 0.96f,
                    intArrayOf(withAlpha(ringColor, 145), Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(nx, ny, r * 0.96f, nebulaPaint)

                // Rotating subtle inner starlight
                val spinAngle = (clockSeconds * 28f) % 360f
                canvas.save()
                canvas.rotate(spinAngle, cx, cy)
                val sx = cx + r * 0.22f
                val sy = cy - r * 0.18f
                nebulaPaint.shader = RadialGradient(
                    sx, sy, r * 0.64f,
                    intArrayOf(withAlpha(Color.parseColor("#A8F0FF"), 82), Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(sx, sy, r * 0.64f, nebulaPaint)
                canvas.restore()

                // Soft inner rim highlight + top glass caustic dome
                rimPaint.color = withAlpha(ringColor, 125)
                rimPaint.strokeWidth = minDim * 0.075f
                canvas.drawPath(shapePath, rimPaint)
                tempRect.set(cx - r * 0.62f, cy - r * 0.94f, cx + r * 0.62f, cy - r * 0.36f)
                canvas.drawOval(tempRect, specularPaint)
                canvas.restore()

                // Crisp outer specular rim
                rimPaint.color = if (isDarkBody(emotionKey)) withAlpha(ringColor, 230) else withAlpha(Color.WHITE, 120)
                rimPaint.strokeWidth = minDim * 0.022f
                canvas.drawPath(shapePath, rimPaint)
            }

            // Expressive AIMO eyes
            drawAimoEyes(canvas, cx, cy, r, blinkScale)
            canvas.restore()
        }

        private fun computeBlinkScale(nowMs: Long): Float {
            if (emotionKey.equals("DORMINDO", ignoreCase = true)) return 0.14f
            val elapsed = nowMs - blinkCycleStartMs
            val blinkDur = 240L
            return when {
                elapsed in 0..blinkDur -> {
                    val t = elapsed.toFloat() / blinkDur.toFloat()
                    abs(cos(t * PI)).toFloat().coerceIn(0.06f, 1f)
                }
                elapsed > blinkDur -> {
                    // Schedule next natural blink every 3.0–4.4s
                    blinkCycleStartMs = nowMs + 3000L + ((nowMs * 17L) % 1400L)
                    1f
                }
                else -> 1f
            }
        }

        private fun drawAimoEyes(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            r: Float,
            blinkScale: Float
        ) {
            val gazeX = sin(clockSeconds * 0.72f) * r * 0.065f
            val gazeY = cos(clockSeconds * 0.56f) * r * 0.032f
            val spacing = r * 0.30f
            val eyeY = cy - r * 0.02f + gazeY
            val leftX = cx - spacing + gazeX
            val rightX = cx + spacing + gazeX

            val strokeW = r * 0.185f
            eyeStrokePaint.strokeWidth = strokeW

            when (activeExpression) {
                MascotExpression.SMILE -> {
                    drawHappyArcEye(canvas, leftX, eyeY, r * 0.18f)
                    drawHappyArcEye(canvas, rightX, eyeY, r * 0.18f)
                    // Small cheerful smile mouth
                    eyeStrokePaint.strokeWidth = r * 0.085f
                    eyePath.reset()
                    val mw = r * 0.22f
                    val my = cy + r * 0.26f
                    eyePath.moveTo(cx - mw + gazeX * 0.5f, my)
                    eyePath.quadTo(cx + gazeX * 0.5f, my + r * 0.16f, cx + mw + gazeX * 0.5f, my)
                    canvas.drawPath(eyePath, eyeStrokePaint)
                }
                MascotExpression.WINK -> {
                    drawHappyArcEye(canvas, leftX, eyeY, r * 0.17f)
                    drawCurvedTiltedEye(canvas, rightX, eyeY, r, 1f, tiltDeg = 13f)
                }
                else -> when (emotionKey.uppercase()) {
                    "DORMINDO" -> {
                        drawClosedSmileEye(canvas, leftX, eyeY + r * 0.06f, r * 0.16f)
                        drawClosedSmileEye(canvas, rightX, eyeY + r * 0.06f, r * 0.16f)
                    }
                    "CELEBRANDO", "EMPOLGADO" -> {
                        drawHappyArcEye(canvas, leftX, eyeY, r * 0.18f)
                        drawHappyArcEye(canvas, rightX, eyeY, r * 0.18f)
                    }
                    "SUSPEITO" -> {
                        drawCurvedTiltedEye(canvas, leftX, eyeY, r, 0.34f * blinkScale, tiltDeg = 18f)
                        drawCurvedTiltedEye(canvas, rightX, eyeY, r, 0.62f * blinkScale, tiltDeg = -10f)
                    }
                    "ALERTA" -> {
                        drawCurvedTiltedEye(canvas, leftX, eyeY, r, 0.92f * blinkScale, tiltDeg = 20f)
                        drawCurvedTiltedEye(canvas, rightX, eyeY, r, 0.92f * blinkScale, tiltDeg = -20f)
                    }
                    "TRISTE" -> {
                        drawCurvedTiltedEye(canvas, leftX, eyeY + r * 0.04f, r, 0.72f * blinkScale, tiltDeg = -14f)
                        drawCurvedTiltedEye(canvas, rightX, eyeY + r * 0.04f, r, 0.72f * blinkScale, tiltDeg = 14f)
                    }
                    else -> {
                        drawCurvedTiltedEye(canvas, leftX, eyeY, r, blinkScale, tiltDeg = 13f)
                        drawCurvedTiltedEye(canvas, rightX, eyeY, r, blinkScale, tiltDeg = 13f)
                    }
                }
            }
        }

        private fun drawCurvedTiltedEye(
            canvas: Canvas,
            x: Float,
            y: Float,
            r: Float,
            openScale: Float,
            tiltDeg: Float
        ) {
            val halfLen = (r * 0.25f * openScale).coerceAtLeast(r * 0.025f)
            val curve = -r * 0.085f * openScale
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(tiltDeg)
            eyePath.reset()
            eyePath.moveTo(0f, -halfLen)
            eyePath.quadTo(curve, 0f, 0f, halfLen)
            canvas.drawPath(eyePath, eyeStrokePaint)
            canvas.restore()
        }

        private fun drawHappyArcEye(canvas: Canvas, x: Float, y: Float, halfW: Float) {
            eyePath.reset()
            eyePath.moveTo(x - halfW, y + halfW * 0.26f)
            eyePath.quadTo(x, y - halfW * 0.95f, x + halfW, y + halfW * 0.26f)
            canvas.drawPath(eyePath, eyeStrokePaint)
        }

        private fun drawClosedSmileEye(canvas: Canvas, x: Float, y: Float, halfW: Float) {
            eyePath.reset()
            eyePath.moveTo(x - halfW, y - halfW * 0.1f)
            eyePath.quadTo(x, y + halfW * 0.55f, x + halfW, y - halfW * 0.1f)
            canvas.drawPath(eyePath, eyeStrokePaint)
        }

        private fun buildShapePath(path: Path, key: String, cx: Float, cy: Float, r: Float) {
            path.reset()
            when (MascotEmotion.fromKey(key).shape) {
                MascotShape.CIRCLE -> path.addCircle(cx, cy, r, Path.Direction.CW)
                MascotShape.SQUIRCLE -> {
                    val corner = r * 0.62f
                    tempRect.set(cx - r * 0.96f, cy - r * 0.94f, cx + r * 0.96f, cy + r * 0.94f)
                    path.addRoundRect(tempRect, corner, corner, Path.Direction.CW)
                }
                MascotShape.CLOUD -> {
                    val lobes = 8
                    val steps = 80
                    for (i in 0..steps) {
                        val theta = (i.toDouble() / steps.toDouble()) * 2.0 * PI
                        val mod = r * (0.92f + 0.13f * cos(lobes * theta).toFloat())
                        val px = cx + mod * cos(theta).toFloat()
                        val py = cy + mod * sin(theta).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                }
                MascotShape.HEXAGON -> buildRoundedPolygon(path, cx, cy, r * 1.03f, 6, -90f)
                MascotShape.TRIANGLE -> buildRoundedPolygon(path, cx, cy + r * 0.08f, r * 1.12f, 3, -90f)
                MascotShape.BURST -> {
                    val lobes = 10
                    val steps = 96
                    for (i in 0..steps) {
                        val theta = (i.toDouble() / steps.toDouble()) * 2.0 * PI
                        val mod = r * (0.90f + 0.16f * sin(lobes * theta).toFloat())
                        val px = cx + mod * cos(theta).toFloat()
                        val py = cy + mod * sin(theta).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                }
                MascotShape.DROPLET -> {
                    val steps = 72
                    for (i in 0..steps) {
                        val t = (i.toDouble() / steps.toDouble()) * 2.0 * PI
                        val px = cx + (r * 0.92 * sin(t) * (0.82 - 0.18 * cos(t))).toFloat()
                        val py = cy + (-r * 1.04 * cos(t)).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                }
            }
        }

        private fun buildRoundedPolygon(path: Path, cx: Float, cy: Float, radius: Float, sides: Int, startDeg: Float) {
            val pts = Array(sides) { i ->
                val ang = Math.toRadians((startDeg + i * (360f / sides)).toDouble())
                cx + (radius * cos(ang)).toFloat() to cy + (radius * sin(ang)).toFloat()
            }
            val smooth = 0.24f
            for (i in 0 until sides) {
                val prev = pts[(i - 1 + sides) % sides]
                val curr = pts[i]
                val next = pts[(i + 1) % sides]
                val sx = curr.first + (prev.first - curr.first) * smooth
                val sy = curr.second + (prev.second - curr.second) * smooth
                val ex = curr.first + (next.first - curr.first) * smooth
                val ey = curr.second + (next.second - curr.second) * smooth
                if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                path.quadTo(curr.first, curr.second, ex, ey)
            }
            path.close()
        }

        companion object {
            fun bodyColorFor(key: String): Int = when (key.uppercase()) {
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

            fun eyeColorFor(key: String): Int = when (key.uppercase()) {
                "EMPOLGADO" -> Color.parseColor("#0B0D12")
                "OUVINDO" -> Color.parseColor("#5AC8FA")
                "DORMINDO" -> Color.parseColor("#E0E7FF")
                else -> Color.parseColor("#FFFFFF")
            }

            fun contrastEyeColorFor(bodyColor: Int): Int {
                val r = Color.red(bodyColor) / 255f
                val g = Color.green(bodyColor) / 255f
                val b = Color.blue(bodyColor) / 255f
                val lightness = (maxOf(r, g, b) + minOf(r, g, b)) / 2f
                return if (lightness > 0.62f) Color.parseColor("#10131A") else Color.parseColor("#F6F7FB")
            }

            fun isDarkBody(key: String): Boolean = key.uppercase() in setOf("FELIZ", "OUVINDO", "DORMINDO")

            fun ringColorFor(key: String): Int = when (key.uppercase()) {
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
        }
    }

    companion object {
        const val CHANNEL_ID = "runs_overlay_channel"
        const val NOTIFICATION_ID = 4202
        const val ACTION_START = "com.example.mascot.START_OVERLAY"
        const val ACTION_UPDATE = "com.example.mascot.UPDATE_OVERLAY"
        const val ACTION_WAKE = "com.example.mascot.WAKE_OVERLAY"
        const val ACTION_OPEN_QUICK_COACH = "com.example.mascot.OPEN_QUICK_COACH"
        const val ACTION_STOP = "com.example.mascot.STOP_OVERLAY"
        const val EXTRA_SIZE_DP = "extra_size_dp"
        const val EXTRA_EMOTION = "extra_emotion"
        const val EXTRA_STYLE = "extra_style"
        const val EXTRA_EXPRESSION = "extra_expression"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_AUTO_HIDE_ENABLED = "extra_auto_hide_enabled"
        const val EXTRA_AUTO_HIDE_SECONDS = "extra_auto_hide_seconds"
        const val EXTRA_FOREGROUND_PKG = "extra_foreground_pkg"

        @Volatile
        var isRunning: Boolean = false
            private set

        private fun withAlpha(color: Int, alpha: Int): Int {
            return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
        }

        fun start(
            context: Context,
            sizeDp: Int,
            emotionKey: String,
            styleKey: String = MascotVisualStyle.AURA_GLASS.key,
            autoHideEnabled: Boolean = true,
            autoHideSeconds: Int = 8,
            message: String? = null
        ) {
            val intent = Intent(context, FloatingMascotOverlayService::class.java).apply {
                action = if (isRunning) ACTION_UPDATE else ACTION_START
                putExtra(EXTRA_SIZE_DP, sizeDp)
                putExtra(EXTRA_EMOTION, emotionKey)
                putExtra(EXTRA_STYLE, styleKey)
                putExtra(EXTRA_AUTO_HIDE_ENABLED, autoHideEnabled)
                putExtra(EXTRA_AUTO_HIDE_SECONDS, autoHideSeconds)
                if (!message.isNullOrBlank()) putExtra(EXTRA_MESSAGE, message)
            }
            if (isRunning) {
                runCatching { context.startService(intent) }
                return
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun update(
            context: Context,
            sizeDp: Int? = null,
            emotionKey: String,
            styleKey: String? = null,
            expressionKey: String? = null,
            message: String? = null,
            autoHideEnabled: Boolean? = null,
            autoHideSeconds: Int? = null
        ) {
            if (!isRunning) return
            val intent = Intent(context, FloatingMascotOverlayService::class.java).apply {
                action = ACTION_UPDATE
                if (sizeDp != null) putExtra(EXTRA_SIZE_DP, sizeDp)
                putExtra(EXTRA_EMOTION, emotionKey)
                if (styleKey != null) putExtra(EXTRA_STYLE, styleKey)
                if (expressionKey != null) putExtra(EXTRA_EXPRESSION, expressionKey)
                if (!message.isNullOrBlank()) putExtra(EXTRA_MESSAGE, message)
                if (autoHideEnabled != null) putExtra(EXTRA_AUTO_HIDE_ENABLED, autoHideEnabled)
                if (autoHideSeconds != null) putExtra(EXTRA_AUTO_HIDE_SECONDS, autoHideSeconds)
            }
            runCatching { context.startService(intent) }
        }

        fun wake(
            context: Context,
            emotionKey: String,
            message: String? = null,
            expressionKey: String? = null,
            styleKey: String? = null,
            autoHideSeconds: Int? = null
        ) {
            if (!isRunning) return
            val intent = Intent(context, FloatingMascotOverlayService::class.java).apply {
                action = ACTION_WAKE
                putExtra(EXTRA_EMOTION, emotionKey)
                if (styleKey != null) putExtra(EXTRA_STYLE, styleKey)
                if (expressionKey != null) putExtra(EXTRA_EXPRESSION, expressionKey)
                if (!message.isNullOrBlank()) putExtra(EXTRA_MESSAGE, message)
                if (autoHideSeconds != null) putExtra(EXTRA_AUTO_HIDE_SECONDS, autoHideSeconds)
            }
            runCatching { context.startService(intent) }
        }

        fun openQuickCoach(context: Context, foregroundPkg: String? = null) {
            val intent = Intent(context, FloatingMascotOverlayService::class.java).apply {
                action = ACTION_OPEN_QUICK_COACH
                if (!foregroundPkg.isNullOrBlank()) putExtra(EXTRA_FOREGROUND_PKG, foregroundPkg)
            }
            if (isRunning) {
                runCatching { context.startService(intent) }
                return
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            if (!isRunning) return
            runCatching {
                context.stopService(Intent(context, FloatingMascotOverlayService::class.java))
            }
        }
    }
}
