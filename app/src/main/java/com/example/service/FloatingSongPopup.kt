package com.example.service

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.data.Song
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

/**
 * Floating song popup ("Sage Float").
 *
 * When the track changes while MuZik is in the background, a small pill
 * (artwork, title, artist) floats near the top of the screen for ~3 seconds
 * over whatever app the user is in. Tap opens MuZik; swipe dismisses.
 *
 * Optional and OFF by default: it needs the "Display over other apps"
 * (SYSTEM_ALERT_WINDOW) permission, which the user grants explicitly from
 * Profile settings. Without the toggle + permission this does nothing and
 * the song-change notification remains the fallback.
 */
object FloatingSongPopup {

    private const val TAG = "FloatingSongPopup"
    private const val PREFS = "muzik_floating_popup"
    private const val KEY_ENABLED = "enabled"
    private const val SHOW_MS = 3200L

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var currentView: View? = null
    private var dismissRunnable: Runnable? = null
    private var currentSongId: Int? = null

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) dismiss()
    }

    fun hasOverlayPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            Settings.canDrawOverlays(context)

    /** Opens the system "Display over other apps" screen for MuZik. */
    fun openOverlayPermissionSettings(context: Context) {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Throwable) {
            Log.w(TAG, "Overlay settings unavailable: ${e.localizedMessage}")
        }
    }

    /**
     * Shows (or refreshes) the popup. Returns true when the popup is on
     * screen, false when disabled / not permitted / screen off or locked,
     * so the caller can fall back to the song-change notification.
     */
    fun show(context: Context, song: Song): Boolean {
        if (!isEnabled(context) || !hasOverlayPermission(context)) return false
        val appContext = context.applicationContext
        val power = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (power != null && !power.isInteractive) return false
        val keyguard =
            appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked == true) return false

        handler.post {
            try {
                showInternal(appContext, song)
            } catch (e: Throwable) {
                Log.w(TAG, "Popup failed: ${e.localizedMessage}")
                dismiss()
            }
        }
        return true
    }

    fun dismiss() {
        handler.post {
            dismissRunnable?.let { handler.removeCallbacks(it) }
            dismissRunnable = null
            val view = currentView ?: return@post
            currentView = null
            currentSongId = null
            view.animate().alpha(0f).translationY(-24f).setDuration(180)
                .withEndAction {
                    try {
                        windowManager?.removeView(view)
                    } catch (_: Throwable) {
                    }
                }.start()
        }
    }

    private fun showInternal(context: Context, song: Song) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        // Rapid track changes: replace content in place, reset the timer.
        val existing = currentView
        if (existing != null) {
            bindSong(existing, song)
            currentSongId = song.id
            scheduleDismiss()
            return
        }

        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setColor(0xF21C1C1E.toInt())
                setStroke(dp(1), 0x33FFFFFF)
            }
            elevation = dp(8).toFloat()
            alpha = 0f
            translationY = -dp(16).toFloat()
        }
        val artwork = ImageView(context).apply {
            tag = "artwork"
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0xFF2A2A2A.toInt())
            }
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(10).toFloat())
                }
            }
        }
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply { leftMargin = dp(12) }
        }
        val title = TextView(context).apply {
            tag = "title"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val artist = TextView(context).apply {
            tag = "artist"
            setTextColor(0xFFB3B3B3.toInt())
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        texts.addView(title)
        texts.addView(artist)
        fun controlButton(tagName: String, glyph: String, desc: String): TextView =
            TextView(context).apply {
                tag = tagName
                text = glyph
                contentDescription = desc
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 19f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            }
        val playPause = controlButton("playPause", "❚❚", "Pause")
        val next = controlButton("next", "⏭", "Next song")
        playPause.setOnClickListener {
            com.example.data.MusicPlayerManager.togglePlay()
            playPause.text =
                if (com.example.data.MusicPlayerManager.isPlaying.value) "❚❚" else "▶"
            scheduleDismiss()
        }
        next.setOnClickListener {
            com.example.data.MusicPlayerManager.playNextSong()
            scheduleDismiss()
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(artwork)
        row.addView(texts)
        row.addView(playPause)
        row.addView(next)
        root.addView(row)
        // Progress hint: thin bar that fills over the show window.
        val progressTrack = android.widget.FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(3)
            ).apply { topMargin = dp(8); leftMargin = dp(4); rightMargin = dp(4) }
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat(); setColor(0x33FFFFFF)
            }
        }
        val progressFill = View(context).apply {
            tag = "progressFill"
            layoutParams = android.widget.FrameLayout.LayoutParams(0, dp(3))
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat(); setColor(0xFF1ED760.toInt())
            }
        }
        progressTrack.addView(progressFill)
        root.addView(progressTrack)
        root.post {
            val width = progressTrack.width
            if (width > 0) {
                val anim = android.animation.ValueAnimator.ofInt(0, width)
                anim.duration = SHOW_MS
                anim.addUpdateListener { a ->
                    val lp = progressFill.layoutParams
                    lp.width = a.animatedValue as Int
                    progressFill.layoutParams = lp
                }
                anim.start()
            }
        }
        bindSong(root, song)

        var downX = 0f
        root.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(event.rawX - downX) > dp(48)) {
                        dismiss()
                    } else {
                        openApp(context)
                        dismiss()
                    }
                    true
                }
                else -> true
            }
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            // Adapt within screen: full width minus margins, long titles
            // ellipsize inside instead of overflowing the pill.
            context.resources.displayMetrics.widthPixels - dp(32),
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            // Below the status bar / display cutout on every device:
            // real status-bar height + breathing room (was a fixed
            // 48dp, which overlapped tall status bars).
            val statusBarId = context.resources.getIdentifier(
                "status_bar_height", "dimen", "android"
            )
            val statusBarPx = if (statusBarId > 0) {
                context.resources.getDimensionPixelSize(statusBarId)
            } else {
                dp(24)
            }
            y = statusBarPx + dp(16)
        }
        wm.addView(root, params)
        currentView = root
        currentSongId = song.id
        root.animate().alpha(1f).translationY(0f).setDuration(220).start()
        scheduleDismiss()
    }

    private fun bindSong(root: View, song: Song) {
        (root.findViewWithTag<TextView>("playPause"))?.text =
            if (com.example.data.MusicPlayerManager.isPlaying.value) "❚❚" else "▶"
        (root.findViewWithTag<TextView>("title"))?.text = song.title
        (root.findViewWithTag<TextView>("artist"))?.text = song.artist
        val artwork = root.findViewWithTag<ImageView>("artwork") ?: return
        artwork.setImageDrawable(null)
        val url = song.imageUrl
        if (url.isNullOrBlank()) return
        Thread {
            try {
                if (url.startsWith("content://")) {
                    val ctx = currentView?.context ?: return@Thread
                    ctx.contentResolver.openInputStream(Uri.parse(url))?.use { input ->
                        val bitmap = BitmapFactory.decodeStream(input)
                        if (bitmap != null) handler.post {
                            if (currentSongId == song.id) artwork.setImageBitmap(bitmap)
                        }
                    }
                    return@Thread
                }
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 4000
                connection.readTimeout = 4000
                connection.inputStream.use { input ->
                    val bitmap = BitmapFactory.decodeStream(input)
                    if (bitmap != null) {
                        handler.post {
                            if (currentSongId == song.id) {
                                artwork.setImageBitmap(bitmap)
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                // Artwork is decoration; the pill works without it.
            }
        }.start()
    }

    private fun scheduleDismiss() {
        dismissRunnable?.let { handler.removeCallbacks(it) }
        val runnable = Runnable { dismiss() }
        dismissRunnable = runnable
        handler.postDelayed(runnable, SHOW_MS)
    }

    private fun openApp(context: Context) {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra("OPEN_SCREEN", "nowplaying")
            }
            context.startActivity(intent)
        } catch (e: Throwable) {
            Log.w(TAG, "Open app failed: ${e.localizedMessage}")
        }
    }
}
