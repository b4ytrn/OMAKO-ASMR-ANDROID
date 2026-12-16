package com.omako.asmr.player

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class FloatingLyricOverlayService : Service() {

    @Inject
    lateinit var playbackController: PlaybackController

    private var windowManager: WindowManager? = null
    private var lyricView: TextView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 140
        }

        val bg = GradientDrawable().apply {
            setColor(0xCC0A0B10.toInt())
            cornerRadius = 28f
            setStroke(2, 0xFF38BDF8.toInt())
        }

        val tv = TextView(this).apply {
            background = bg
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(28, 16, 28, 16)
            maxLines = 3
            text = "OMAKO ASMR Lyrics"
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        tv.setOnTouchListener { _, event ->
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
                    windowManager?.updateViewLayout(tv, params)
                    true
                }
                else -> false
            }
        }

        lyricView = tv
        windowManager?.addView(tv, params)

        scope.launch {
            playbackController.state.collectLatest { st ->
                val text = st.activeLyricText
                if (text.isNullOrBlank()) {
                    tv.text = st.currentTrack?.title ?: "OMAKO ASMR"
                } else {
                    tv.text = text
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        lyricView?.let { v -> runCatching { windowManager?.removeView(v) } }
        lyricView = null
        super.onDestroy()
    }
}
