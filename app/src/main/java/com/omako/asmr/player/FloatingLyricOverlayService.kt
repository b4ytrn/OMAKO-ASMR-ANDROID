package com.omako.asmr.player

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.omako.asmr.MainActivity
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.theme.OmakoPalettes
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.hypot

@AndroidEntryPoint
class FloatingLyricOverlayService : Service() {

    companion object {
        const val ACTION_STOP = "com.omako.asmr.ACTION_STOP_FLOATING_LYRICS"

        fun requestOverlayPermission(context: Context) {
            val pkgIntent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            runCatching { context.startActivity(pkgIntent) }.onFailure {
                val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    if (context !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                runCatching { context.startActivity(fallback) }
            }
        }
    }

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    lateinit var configRepository: ConfigRepository

    private val localBinder = Binder()
    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var lyricTextView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var pillBackground: GradientDrawable? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private data class OverlayRenderState(
        val floatingEnabled: Boolean,
        val themeKey: String,
        val lyricsMode: String,
        val lyricsFontSizeSp: Int,
        val trackTitle: String?,
        val activeText: String?,
        val activeTranslated: String?,
        val isTranslating: Boolean
    )

    override fun onBind(intent: Intent?): IBinder = localBinder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val createdAtMs = SystemClock.elapsedRealtime()
        val dm = resources.displayMetrics
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()

        val params = WindowManager.LayoutParams(
            computeFixedOverlayWidthPx(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dpInt(8f)
        }
        layoutParams = params

        val bg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xEC11141E.toInt(), 0xEC090B10.toInt())
        ).apply {
            cornerRadius = dp(20f)
            setStroke(dpInt(1.0f).coerceAtLeast(1), 0x6638BDF8)
        }
        pillBackground = bg

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            elevation = dp(12f)
            setPadding(dpInt(12f), dpInt(10f), dpInt(10f), dpInt(10f))
        }

        val accentBarBg = GradientDrawable().apply {
            cornerRadius = dp(4f)
            setColor(0xFF38BDF8.toInt())
        }
        val accentBar = View(this).apply {
            background = accentBarBg
            layoutParams = LinearLayout.LayoutParams(dpInt(3.5f).coerceAtLeast(3), dpInt(22f)).apply {
                marginEnd = dpInt(10f)
            }
        }

        val tv = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setLineSpacing(dp(3f), 1.06f)
            setShadowLayer(dp(2f), 0f, dp(1f), 0x88000000.toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "OMAKO ASMR"
        }
        lyricTextView = tv

        val closeBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x1EFFFFFF)
            setStroke(1, 0x28FFFFFF)
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(0xFFB8C2D4.toInt())
            textSize = 11f
            gravity = Gravity.CENTER
            background = closeBg
            minWidth = dpInt(24f)
            minHeight = dpInt(24f)
            val lp = LinearLayout.LayoutParams(dpInt(24f), dpInt(24f)).apply {
                marginStart = dpInt(8f)
            }
            layoutParams = lp
            isClickable = true
            isFocusable = false
            setOnClickListener {
                scope.launch {
                    playbackController.setFloatingLyricsEnabled(false)
                    stopSelf()
                }
            }
        }

        container.addView(accentBar)
        container.addView(tv)
        container.addView(closeBtn)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false
        var lastTapTime = 0L

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    container.alpha = 0.88f
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!isDragging && hypot(dx, dy) > touchSlop) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.x = initialX + dx.toInt()
                        params.y = initialY + dy.toInt()
                        clampParamsToScreen(params, container)
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    container.alpha = 1f
                    if (!isDragging) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastTapTime < 350L) {
                            lastTapTime = 0L
                            val openIntent = Intent(this, MainActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                                )
                            }
                            runCatching { startActivity(openIntent) }
                        } else {
                            lastTapTime = now
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    container.alpha = 1f
                    isDragging = false
                    true
                }
                else -> false
            }
        }

        rootContainer = container
        val added = runCatching { wm.addView(container, params) }.isSuccess
        if (!added) {
            rootContainer = null
            stopSelf()
            return
        }

        var sawEnabledTrue = false
        var lastThemeKey: String? = null

        scope.launch {
            combine(playbackController.state, configRepository.configFlow) { st, cfg ->
                val line = st.lrcDocument?.lines?.getOrNull(st.activeLyricIndex)
                OverlayRenderState(
                    floatingEnabled = cfg.floatingLyricsEnabled,
                    themeKey = cfg.themeKey,
                    lyricsMode = cfg.lyricsMode,
                    lyricsFontSizeSp = cfg.lyricsFontSizeSp,
                    trackTitle = st.currentTrack?.title,
                    activeText = line?.text,
                    activeTranslated = line?.translatedText,
                    isTranslating = st.isTranslatingLyrics
                )
            }.distinctUntilChanged().collectLatest { render ->
                if (render.floatingEnabled) {
                    sawEnabledTrue = true
                } else {
                    val elapsed = SystemClock.elapsedRealtime() - createdAtMs
                    if (sawEnabledTrue || elapsed > 600L) {
                        stopSelf()
                    }
                    return@collectLatest
                }

                val palette = OmakoPalettes.byKey(render.themeKey)
                val accentInt = palette.accent.toArgb()
                val primaryInt = palette.textPrimary.toArgb()
                val mutedInt = palette.textSecondary.toArgb()

                if (lastThemeKey != render.themeKey) {
                    lastThemeKey = render.themeKey
                    val topBg = (palette.bgElevated.toArgb() and 0x00FFFFFF) or 0xEC000000.toInt()
                    val botBg = (palette.bgSidebar.toArgb() and 0x00FFFFFF) or 0xEC000000.toInt()
                    val softBorder = (accentInt and 0x00FFFFFF) or 0x66000000
                    bg.colors = intArrayOf(topBg, botBg)
                    bg.setStroke(dpInt(1.0f).coerceAtLeast(1), softBorder)
                    accentBarBg.setColor(accentInt)
                    closeBtn.setTextColor(mutedInt)
                }

                tv.textSize = (render.lyricsFontSizeSp - 1).coerceIn(12, 20).toFloat()
                val formatted = formatOverlayText(render, primaryInt, accentInt, mutedInt)
                if (tv.text.toString() != formatted.toString()) {
                    tv.alpha = 0.72f
                    tv.text = formatted
                    tv.animate().alpha(1f).setDuration(150L).start()
                } else {
                    tv.text = formatted
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        params.width = computeFixedOverlayWidthPx()
        clampParamsToScreen(params, container)
        runCatching { windowManager?.updateViewLayout(container, params) }
    }

    private fun formatOverlayText(
        render: OverlayRenderState,
        primaryColor: Int,
        accentColor: Int,
        mutedColor: Int
    ): CharSequence {
        val activeText = render.activeText
        if (activeText.isNullOrBlank()) {
            val fallback = when {
                render.isTranslating -> "Translating lyrics…"
                !render.trackTitle.isNullOrBlank() -> "♪ ${render.trackTitle}"
                else -> "OMAKO ASMR • Ready"
            }
            return SpannableStringBuilder(fallback).apply {
                setSpan(ForegroundColorSpan(mutedColor), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        val builder = SpannableStringBuilder()
        val trans = render.activeTranslated
        val hasTrans = !trans.isNullOrBlank()
        val showOrig = render.lyricsMode != "translated" || !hasTrans
        val showTrans = when (render.lyricsMode) {
            "translated" -> hasTrans
            "original" -> false
            else -> hasTrans && trans != activeText
        }

        if (showOrig) {
            val start = builder.length
            builder.append(activeText)
            builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(ForegroundColorSpan(primaryColor), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (showTrans && trans != null) {
            if (builder.isNotEmpty()) builder.append("\n")
            val start = builder.length
            builder.append(trans)
            if (render.lyricsMode == "translated") {
                builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                builder.setSpan(RelativeSizeSpan(0.92f), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            builder.setSpan(ForegroundColorSpan(accentColor), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return if (builder.isNotEmpty()) builder else activeText
    }

    private fun clampParamsToScreen(params: WindowManager.LayoutParams, container: View) {
        val dm = resources.displayMetrics
        val halfScreen = dm.widthPixels / 2
        val halfView = (params.width.takeIf { it > 0 } ?: container.width) / 2
        val maxAbsX = (halfScreen - halfView).coerceAtLeast(0)
        params.x = params.x.coerceIn(-maxAbsX, maxAbsX)

        val viewHeight = container.height.coerceAtLeast(dpInt(40f))
        val maxY = (dm.heightPixels - viewHeight - dpInt(24f)).coerceAtLeast(0)
        params.y = params.y.coerceIn(0, maxY)
    }

    private fun computeFixedOverlayWidthPx(): Int {
        val screenW = resources.displayMetrics.widthPixels
        val minW = dpInt(240f).coerceAtMost(screenW)
        return (screenW * 0.88f).toInt().coerceIn(minW, dpInt(420f))
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    private fun dpInt(value: Float): Int = dp(value).toInt()

    override fun onDestroy() {
        scope.cancel()
        rootContainer?.let { v -> runCatching { windowManager?.removeView(v) } }
        rootContainer = null
        lyricTextView = null
        pillBackground = null
        layoutParams = null
        super.onDestroy()
    }
}
