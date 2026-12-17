package com.omako.asmr.player

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.omako.asmr.MainActivity
import com.omako.asmr.core.config.AppConfig
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.theme.OmakoPalettes
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

@AndroidEntryPoint
class FloatingLyricOverlayService : Service() {

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    lateinit var configRepository: ConfigRepository

    private var windowManager: WindowManager? = null
    private var rootContainer: View? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val dm = resources.displayMetrics
        val maxTextWidthPx = (dm.widthPixels * 0.78f).toInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (dm.heightPixels * 0.12f).toInt()
        }

        val bg = GradientDrawable().apply {
            setColor(0xDD0A0B10.toInt())
            cornerRadius = 32f
            setStroke(2, 0xFF38BDF8.toInt())
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding(28, 16, 18, 16)
        }

        val tv = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            maxLines = 4
            maxWidth = maxTextWidthPx
            gravity = Gravity.CENTER
            text = "OMAKO ASMR"
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(0xFF9BA6BA.toInt())
            textSize = 14f
            setPadding(20, 4, 8, 4)
            setOnClickListener {
                scope.launch {
                    configRepository.update { it.copy(floatingLyricsEnabled = false) }
                    stopSelf()
                }
            }
        }

        container.addView(tv)
        container.addView(closeBtn)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var lastTapTime = 0L

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = abs(event.rawX - initialTouchX) + abs(event.rawY - initialTouchY)
                    if (moved < 12f) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapTime < 300L) {
                            val openIntent = Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            runCatching { startActivity(openIntent) }
                        }
                        lastTapTime = now
                    }
                    true
                }
                else -> false
            }
        }

        rootContainer = container
        wm.addView(container, params)

        scope.launch {
            combine(playbackController.state, configRepository.configFlow) { st, cfg ->
                st to cfg
            }.collectLatest { (st, cfg) ->
                if (!cfg.floatingLyricsEnabled) {
                    stopSelf()
                    return@collectLatest
                }
                val palette = OmakoPalettes.byKey(cfg.themeKey)
                val accentInt = palette.accent.toArgb()
                val primaryInt = palette.textPrimary.toArgb()
                val bgInt = (palette.bgSidebar.toArgb() and 0x00FFFFFF) or 0xDD000000.toInt()
                bg.setColor(bgInt)
                bg.setStroke(2, accentInt)

                tv.textSize = (cfg.lyricsFontSizeSp - 1).coerceIn(12, 20).toFloat()
                tv.text = formatOverlayText(st, cfg, primaryInt, accentInt)
            }
        }
    }

    private fun formatOverlayText(
        st: PlayerUiState,
        cfg: AppConfig,
        primaryColor: Int,
        accentColor: Int
    ): CharSequence {
        val activeLine = st.lrcDocument?.lines?.getOrNull(st.activeLyricIndex)
            ?: return st.currentTrack?.title ?: "OMAKO ASMR"

        val builder = SpannableStringBuilder()
        val showOrig = cfg.lyricsMode != "translated"
        val showTrans = cfg.lyricsMode != "original" &&
            !activeLine.translatedText.isNullOrBlank() &&
            activeLine.translatedText != activeLine.text

        if (showOrig) {
            val start = builder.length
            builder.append(activeLine.text)
            builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(ForegroundColorSpan(primaryColor), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (showTrans) {
            if (builder.isNotEmpty()) builder.append("\n")
            val start = builder.length
            builder.append(activeLine.translatedText)
            builder.setSpan(ForegroundColorSpan(accentColor), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return if (builder.isNotEmpty()) builder else activeLine.text
    }

    override fun onDestroy() {
        scope.cancel()
        rootContainer?.let { v -> runCatching { windowManager?.removeView(v) } }
        rootContainer = null
        super.onDestroy()
    }
}
