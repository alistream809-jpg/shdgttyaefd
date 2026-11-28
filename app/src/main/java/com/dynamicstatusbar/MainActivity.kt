package com.dynamicstatusbar

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var sp: SharedPreferences
    private lateinit var preview: IosStatusView
    private lateinit var info: TextView
    private lateinit var actBody: LinearLayout
    private lateinit var actBtn: TextView
    private lateinit var col: LinearLayout
    private var monitor: SystemMonitor? = null
    private var last = SystemMonitor.State()
    private val spl = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        preview.update(last, Config.load(sp))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun bgGrad() = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF07070C.toInt(), 0xFF1B1033.toInt())
    )

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun glass(r: Int, fill: Int = 0x1AFFFFFF) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(r).toFloat(); setStroke(dp(1), 0x33FFFFFF)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sp = getSharedPreferences("dsb", MODE_PRIVATE)

        val root = FrameLayout(this)
        root.background = bgGrad()
        setContentView(root)
        root.setOnApplyWindowInsetsListener { v, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(0, b.top, 0, b.bottom)
            ins
        }

        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(32))
        }
        val scroll = ScrollView(this).apply { addView(col); isVerticalScrollBarEnabled = false }
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))

        col.addView(tv("Dynamic Status Bar", 30f, Color.WHITE, true))
        col.addView(tv("iOS 26 style battery, Wi-Fi and signal", 14f, 0x99FFFFFF.toInt()))

        // Live preview (real data)
        val pc = card("LIVE PREVIEW (REAL DEVICE DATA)")
        preview = IosStatusView(this)
        preview.background = glass(14, 0xFF000000.toInt())
        pc.addView(preview, LinearLayout.LayoutParams(-1, dp(34)).apply { topMargin = dp(10) })
        info = tv("Reading system state…", 13f, 0xCCFFFFFF.toInt()).apply { setPadding(0, dp(10), 0, 0) }
        pc.addView(info)

        // Activation
        val ac = card("ACTIVATION")
        actBody = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ac.addView(actBody)
        actBtn = button("Activate") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        ac.addView(actBtn, btnLp())
        ac.addView(button("App info (allow restricted settings)") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }, btnLp())
        ac.addView(button("Grant phone-state permission (signal bars)") {
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), 1)
        }, btnLp())

        // Settings
        val s = card("SETTINGS")
        switchRow(s, "Enable Dynamic Status Bar", "enabled", true)
        switchRow(s, "Show battery percentage", "pct", true)
        switchRow(s, "Charging / critical pulse animation", "pulse", true)
        switchRow(s, "Show Wi-Fi icon", "wifi", true)
        switchRow(s, "Show cellular signal icon", "cell", true)
        choiceRow(s, "Battery icon style", "bstyle", 0, listOf("Filled", "Outlined"))
        choiceRow(s, "Low battery colour (≤20%)", "low", 0, listOf("Red", "Orange", "Pink"))
        choiceRow(s, "Theme", "theme", 0, listOf("Auto", "Dark", "Light"))
        seekRow(s, "Icon size", "scale", 80, 130, 100, "%")
        seekRow(s, "Overlay width", "width", 110, 240, 150, " dp")

        // Samsung / limits
        val l = card("SAMSUNG ONE UI & LIMITATIONS")
        l.addView(tv(
            "• Android does not let normal apps replace system status bar icons (needs root / system signature / Samsung theme privileges). " +
            "This app draws real-data icons in the right part of the status bar using an Accessibility Service overlay, covering the original icons there.\n\n" +
            "• Other tray icons (alarm, VPN…) in that region are hidden by the overlay. Reduce 'Overlay width' to uncover them.\n\n" +
            "• Backdrop is solid black/white following the theme setting, so it cannot match every app colour.\n\n" +
            "• Start on boot: Android restarts enabled accessibility services automatically after reboot, so there is nothing to toggle.\n\n" +
            "• Sideloaded app on Android 13+: you may first need App info → ⋮ → 'Allow restricted settings' before the service can be enabled.\n\n" +
            "• Samsung Good Lock (QuickStar) / root tools can change real icons; this app does not.",
            13f, 0xCCFFFFFF.toInt()
        ))

        // Premium loading screen
        val splash = FrameLayout(this).apply {
            background = bgGrad()
            addView(tv("Dynamic Status Bar", 28f, Color.WHITE, true).apply { gravity = Gravity.CENTER },
                FrameLayout.LayoutParams(-1, -1))
            alpha = 0f
        }
        root.addView(splash, FrameLayout.LayoutParams(-1, -1))
        splash.animate().alpha(1f).setDuration(500).withEndAction {
            splash.postDelayed({
                splash.animate().alpha(0f).setDuration(400).withEndAction { splash.visibility = View.GONE }.start()
            }, 450)
        }.start()
    }

    override fun onStart() {
        super.onStart()
        sp.registerOnSharedPreferenceChangeListener(spl)
        monitor = SystemMonitor(this) { st ->
            last = st
            preview.update(st, Config.load(sp))
            info.text = "Battery: ${st.level}% · " +
                (if (st.full) "fully charged" else if (st.charging) "charging" else if (st.level <= 10) "critical" else if (st.level <= 20) "low" else "discharging") +
                "\nWi-Fi: " + (if (st.wifiOn) "connected, level ${st.wifiLevel}/4" else "not connected") +
                "\nMobile: " + (if (st.simReady) "SIM ready, signal ${st.cellLevel}/4" else "no SIM / not ready") +
                (if (st.onMobileData) " (data active)" else "") +
                "\nInternet: " + (if (st.online) "online" else "offline")
        }.also { it.start() }
    }

    override fun onStop() {
        monitor?.stop(); monitor = null
        sp.unregisterOnSharedPreferenceChangeListener(spl)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshActivation()
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        refreshActivation()
    }

    // ---- Activation ----
    private fun serviceEnabled(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val cn = ComponentName(this, StatusBarService::class.java)
        return s.split(':').any { it.equals(cn.flattenToString(), true) || it.equals(cn.flattenToShortString(), true) }
    }

    private fun oneUi(): String? = try {
        val v = Build.VERSION::class.java.getDeclaredField("SEM_PLATFORM_INT").getInt(null)
        if (v <= 0) null else "${v / 10000 - 9}.${(v % 10000) / 100}"
    } catch (_: Throwable) { null }

    private fun refreshActivation() {
        actBody.removeAllViews()
        val ok = 0xFF30D158.toInt(); val bad = 0xFFFF453A.toInt(); val warn = 0xFFFF9F0A.toInt()
        fun row(k: String, v: String, c: Int) {
            val r = LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)) }
            r.addView(tv(k, 14f, 0xCCFFFFFF.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(tv(v, 14f, c, true))
            actBody.addView(r)
        }
        val sdk = Build.VERSION.SDK_INT
        row("Android", "${Build.VERSION.RELEASE} (API $sdk)", if (sdk >= 33) ok else bad)
        val samsung = Build.MANUFACTURER.equals("samsung", true)
        val ui = oneUi()
        row("Device", Build.MODEL + if (samsung) (if (ui != null) " · One UI $ui" else " · Samsung") else " · not Samsung",
            if (samsung) ok else warn)
        val granted = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        row("Phone-state permission (signal bars)", if (granted) "Granted" else "Missing", if (granted) ok else warn)
        val en = serviceEnabled()
        row("Accessibility service", if (en) "Enabled" else "Disabled", if (en) ok else bad)
        val active = en && StatusBarService.running
        val cfgOn = sp.getBoolean("enabled", true)
        row("Status bar overlay", when {
            !active -> "Not active"
            !cfgOn -> "Active (switched off in settings)"
            else -> "Running"
        }, if (active && cfgOn) ok else if (active) warn else bad)
        sp.edit().putBoolean("activated", active).apply()
        actBtn.text = if (active) "Deactivate (open Accessibility settings)" else "Activate (open Accessibility settings)"
    }

    // ---- UI helpers ----
    private fun card(title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = glass(24)
        }
        c.addView(tv(title, 12f, 0x99FFFFFF.toInt(), true))
        col.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        return c
    }

    private fun btnLp() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }

    private fun button(label: String, onClick: () -> Unit) = tv(label, 15f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(13), dp(12), dp(13))
        background = glass(16, 0x33FFFFFF)
        setOnClickListener { onClick() }
    }

    private fun switchRow(parent: LinearLayout, label: String, key: String, def: Boolean) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        row.addView(tv(label, 16f, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Switch(this).apply {
            isChecked = sp.getBoolean(key, def)
            setOnCheckedChangeListener { _, v -> sp.edit().putBoolean(key, v).apply() }
        })
        parent.addView(row)
    }

    private fun choiceRow(parent: LinearLayout, label: String, key: String, def: Int, opts: List<String>) {
        parent.addView(tv(label, 14f, 0xB3FFFFFF.toInt()).apply { setPadding(0, dp(10), 0, dp(4)) })
        val row = LinearLayout(this)
        val views = opts.map { tv(it, 14f, Color.WHITE).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(10), dp(8), dp(10)) } }
        fun paint() {
            val sel = sp.getInt(key, def)
            views.forEachIndexed { i, v ->
                v.background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat(); setColor(if (i == sel) 0x66FFFFFF else 0x14FFFFFF)
                }
            }
        }
        views.forEachIndexed { i, v ->
            v.setOnClickListener { sp.edit().putInt(key, i).apply(); paint() }
            row.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        paint()
        parent.addView(row)
    }

    private fun seekRow(parent: LinearLayout, label: String, key: String, lo: Int, hi: Int, def: Int, suffix: String) {
        val t = tv("", 14f, 0xB3FFFFFF.toInt()).apply { setPadding(0, dp(12), 0, 0) }
        val v0 = sp.getInt(key, def)
        t.text = "$label: $v0$suffix"
        val sb = SeekBar(this)
        sb.max = hi - lo
        sb.progress = v0 - lo
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                t.text = "$label: ${p + lo}$suffix"
                if (fromUser) sp.edit().putInt(key, p + lo).apply()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        parent.addView(t)
        parent.addView(sb, ViewGroup.LayoutParams(-1, -2))
    }
}
