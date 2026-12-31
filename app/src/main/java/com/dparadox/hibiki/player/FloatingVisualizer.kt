package com.dparadox.hibiki.player

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.dparadox.hibiki.data.CompanionStore
import com.dparadox.hibiki.data.ThemeMode
import com.dparadox.hibiki.data.ThemeSettingsStore
import com.dparadox.hibiki.data.VisualizerColorMode
import com.dparadox.hibiki.data.WaifuThemeStore
import com.dparadox.hibiki.ui.resolveCompanion
import com.dparadox.hibiki.ui.waifuVisualizerColorArgb
import com.dparadox.hibiki.data.VisualizerSettingsStore
import com.dparadox.hibiki.data.VisualizerStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Floating bottom-wave visualizer drawn over other apps
 * ("Show visualizer anywhere"). Owned by the playback service lifecycle.
 *
 * Shown only while ALL of these hold: music is playing, the setting is
 * on, SYSTEM_ALERT_WINDOW is granted, the Hibiki app itself is NOT in
 * the foreground (the in-app visualizer covers that case — showing both
 * was the double-visualizer bug), and the screen is on and unlocked.
 *
 * The overlay is locked to the very bottom of the screen (gravity
 * BOTTOM, y = 0, over the navigation-bar area) and is not draggable;
 * its height follows the size setting. The window is fully
 * non-touchable (FLAG_NOT_TOUCHABLE): touches pass straight through
 * to the app / navigation bar below, so an accidental tap on the
 * wave can never open Hibiki or block the buttons underneath.
 */
object FloatingVisualizer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var appContext: Context? = null
    private var windowManager: WindowManager? = null
    private var view: FloatingWaveView? = null
    private var params: WindowManager.LayoutParams? = null
    @Volatile private var playing = false
    private var observing = false

    /**
     * Number of Hibiki activities currently started (visible). A counter
     * rather than a flag so activity recreation is safe: the new instance
     * starts (count 2) before the old one stops (count 1), so the overlay
     * never flashes over the app. MainActivity reports onStart/onStop —
     * not onResume/onPause — so transient pauses (permission dialogs,
     * multi-window focus loss) don't pop the overlay over the visible app.
     */
    @Volatile private var foregroundCount = 0

    /**
     * Screen on/off and unlock change visibility without any settings or
     * playback change, so re-evaluate on those broadcasts. These are
     * protected system broadcasts; dynamic registration receives them
     * without an exported/not-exported flag.
     */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refresh()
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        VisualizerSettingsStore.init(context)
        CompanionStore.init(context)
        WaifuThemeStore.init(context)
        ThemeSettingsStore.init(context)
        if (!observing) {
            observing = true
            scope.launch {
                VisualizerSettingsStore.settings.collect { refresh() }
            }
            try {
                context.applicationContext.registerReceiver(
                    screenReceiver,
                    IntentFilter().apply {
                        addAction(Intent.ACTION_SCREEN_OFF)
                        addAction(Intent.ACTION_SCREEN_ON)
                        addAction(Intent.ACTION_USER_PRESENT)
                    }
                )
            } catch (e: Exception) {
                // refresh() still checks screen/keyguard state on every
                // other trigger; only the instant reaction is lost.
            }
        }
    }

    fun setPlaying(isPlaying: Boolean) {
        playing = isPlaying
        refresh()
    }

    /** Called from MainActivity onStart (true) / onStop (false). */
    fun setAppForeground(foreground: Boolean) {
        foregroundCount = if (foreground) {
            foregroundCount + 1
        } else {
            (foregroundCount - 1).coerceAtLeast(0)
        }
        refresh()
    }

    fun canDraw(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            Settings.canDrawOverlays(context)

    private fun screenInteractive(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java)
        return power?.isInteractive ?: true
    }

    private fun keyguardLocked(context: Context): Boolean {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        return keyguard?.isKeyguardLocked ?: false
    }

    /** Re-evaluate visibility from setting + permission + playback + UI state. */
    fun refresh() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            scope.launch { refresh() }
            return
        }
        val context = appContext ?: return
        val settings = VisualizerSettingsStore.settings.value
        val shouldShow = playing && settings.enabled && settings.anywhere &&
            canDraw(context) &&
            foregroundCount == 0 &&
            screenInteractive(context) &&
            !keyguardLocked(context)
        if (shouldShow) show(context) else hide()
    }

    private fun show(context: Context) {
        val settings = VisualizerSettingsStore.settings.value
        val density = context.resources.displayMetrics.density
        val heightPx = (88f * settings.sizeScale * density).toInt()
            .coerceAtLeast((36f * density).toInt())
        val existing = view
        if (existing != null) {
            // Already up: just follow size changes, stay locked to bottom.
            params?.let { lp ->
                if (lp.height != heightPx || lp.y != 0 ||
                    lp.gravity != (Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                ) {
                    lp.height = heightPx
                    lp.x = 0
                    lp.y = 0
                    lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    try {
                        windowManager?.updateViewLayout(existing, lp)
                    } catch (e: Exception) { /* window gone */ }
                }
            }
            existing.invalidate()
            return
        }
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            heightPx,
            // minSdk 26, so TYPE_APPLICATION_OVERLAY always exists.
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                // Fully non-touchable: every touch passes through to
                // the app/navigation below; tapping the wave must
                // never open Hibiki by accident.
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            // Locked to the very bottom (navigation-bar area), never moved.
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams
                        .LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Do not let the system inset this window above the
                // navigation bar: the wave must sit flush against the
                // absolute bottom border of the screen, rising from
                // behind/within the nav-bar area with no gap below.
                setFitInsetsTypes(0)
                setFitInsetsSides(0)
                isFitInsetsIgnoringVisibility = true
            }
        }
        val waveView = FloatingWaveView(context)
        try {
            wm.addView(waveView, lp)
            windowManager = wm
            view = waveView
            params = lp
        } catch (e: Exception) {
            // Permission revoked between check and add, OEM quirk, etc.
            view = null
            params = null
        }
    }

    fun hide() {
        val v = view ?: return
        try {
            windowManager?.removeView(v)
        } catch (e: Exception) {
            // Already removed.
        }
        view = null
        params = null
    }
}

/** Canvas wave view for the overlay; reads the same FFT bus as in-app. */
private class FloatingWaveView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val displayed = FloatArray(VisualizerBus.BAR_COUNT)
    private var attached = false

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!attached) return
            invalidate()
            postDelayed(this, 33L) // ~30 fps
        }
    }

    init {
        contentDescription = "Hibiki visualizer"
        // Bars are drawn to the view's bottom edge; keep it flush.
        setPadding(0, 0, 0, 0)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        // Visible surface: FFT analysis may run for this overlay.
        VisualizerBus.acquireSurface()
        post(frameRunnable)
    }

    override fun onDetachedFromWindow() {
        attached = false
        VisualizerBus.releaseSurface()
        removeCallbacks(frameRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val settings = VisualizerSettingsStore.settings.value
        val target = VisualizerBus.levels.value
        // Local smoothing; speed setting scales how fast bars chase FFT.
        // Speed already applied in FFT smoothing; do not double-apply.
        // Fast attack / slower release: a flat chase factor damped
        // beat kicks on the overlay even though in-app bars jumped.
        for (i in displayed.indices) {
            val t = if (i < target.size) target[i] else 0f
            val chase = if (t > displayed[i]) 0.85f else 0.35f
            displayed[i] += (t - displayed[i]) * chase
        }
        // Waifu Theme UI: fixed character theme color, no RGB
        // cycling. Auto RGB only applies in the main/normal theme.
        val waifuColor = if (WaifuThemeStore.state.value.enabled) {
            val choice = resolveCompanion(CompanionStore.choice.value).choice
            val light = ThemeSettingsStore.settings.value.mode == ThemeMode.LIGHT
            waifuVisualizerColorArgb(choice, light)?.toInt()
        } else null
        val baseColor = when {
            WaifuThemeStore.state.value.enabled ->
                waifuColor ?: settings.staticColorArgb.toInt()
            settings.colorMode == VisualizerColorMode.RGB -> {
                val hue = ((System.currentTimeMillis() / 25L) % 360L).toFloat()
                AndroidColor.HSVToColor(floatArrayOf(hue, 0.72f, 1f))
            }
            else -> settings.staticColorArgb.toInt()
        }
        val bars = displayed.size
        if (bars == 0 || width == 0 || height == 0) return
        val gap = width * 0.012f
        val slotWidth = (width - gap * (bars + 1)) / bars
        val barWidth = (slotWidth * settings.thickness)
            .coerceAtMost(slotWidth + gap * 0.8f)
        val opacity = settings.opacity.coerceIn(0.1f, 1f)
        val minH = 4f
        for (i in 0 until bars) {
            // No centre envelope: treble corners jump freely.
            val level = displayed[i].coerceIn(0f, 1f)
            val x = gap + i * (slotWidth + gap) + (slotWidth - barWidth) / 2f
            when (settings.style) {
                VisualizerStyle.BEAM -> {
                    val h = minH + level * (height - minH)
                    paint.color = baseColor
                    paint.alpha = (235 * opacity).toInt()
                    rect.set(x, height - h, x + barWidth, height.toFloat())
                    val r = barWidth / 2f
                    canvas.drawRoundRect(rect, r, r, paint)
                }
                VisualizerStyle.BOX -> {
                    val boxGap = (barWidth * 0.38f).coerceAtLeast(2.5f)
                    val boxH = (barWidth * 0.92f).coerceAtLeast(5f)
                    val rows = ((height + boxGap) / (boxH + boxGap))
                        .toInt().coerceAtLeast(1)
                    val filled = (level * rows + 0.5f).toInt()
                        .coerceIn(if (level > 0.02f) 1 else 0, rows)
                    if (filled == 0) {
                        paint.color = baseColor
                        paint.alpha = (76 * opacity).toInt()
                        rect.set(x, height - boxH, x + barWidth, height.toFloat())
                        canvas.drawRoundRect(rect, 2.5f, 2.5f, paint)
                    } else {
                        for (row in 0 until filled) {
                            val y = height - (row + 1) * boxH - row * boxGap
                            if (y < -boxH) break
                            paint.color = baseColor
                            // Solid full height (0.5.93),
                            // like the in-app wave, in
                            // every identity and theme.
                            paint.alpha =
                                (235 * opacity).toInt()
                            rect.set(x, y, x + barWidth, y + boxH)
                            canvas.drawRoundRect(rect, 2.5f, 2.5f, paint)
                        }
                    }
                }
            }
        }
    }
}
