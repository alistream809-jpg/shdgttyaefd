package com.dynamicstatusbar

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

class StatusBarService : AccessibilityService() {

    companion object {
        @Volatile var running = false
    }

    private lateinit var wm: WindowManager
    private lateinit var sp: SharedPreferences
    private var view: IosStatusView? = null
    private var monitor: SystemMonitor? = null
    private var state = SystemMonitor.State()
    private val spl = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> applyConfig() }

    override fun onServiceConnected() {
        running = true
        wm = getSystemService(WindowManager::class.java)
        sp = getSharedPreferences("dsb", MODE_PRIVATE)
        sp.registerOnSharedPreferenceChangeListener(spl)
        monitor = SystemMonitor(this) { s ->
            state = s
            view?.update(s, Config.load(sp))
        }.also { it.start() }
        applyConfig()
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id)
        else (24 * resources.displayMetrics.density).toInt()
    }

    private fun applyConfig() {
        val cfg = Config.load(sp)
        if (!cfg.enabled) { removeView(); return }
        val lp = WindowManager.LayoutParams(
            (cfg.widthDp * resources.displayMetrics.density).toInt(),
            statusBarHeight(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        try {
            val v = view
            if (v == null) {
                val nv = IosStatusView(this)
                view = nv
                wm.addView(nv, lp)
            } else {
                wm.updateViewLayout(v, lp)
            }
            view?.update(state, cfg)
        } catch (e: Exception) {
            view = null
        }
    }

    private fun removeView() {
        view?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        view = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        removeView()
        monitor?.stop()
        if (::sp.isInitialized) sp.unregisterOnSharedPreferenceChangeListener(spl)
        super.onDestroy()
    }
}
