package com.dynamicstatusbar

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager

/** Reads REAL battery / Wi-Fi / cellular state. Callbacks always run on the main thread. */
class SystemMonitor(private val ctx: Context, private val cb: (State) -> Unit) {

    data class State(
        val level: Int = 100,
        val charging: Boolean = false,
        val full: Boolean = false,
        val online: Boolean = false,
        val wifiOn: Boolean = false,
        val wifiLevel: Int = 0,      // 0..4
        val simReady: Boolean = false,
        val cellLevel: Int = 0,      // 0..4
        val onMobileData: Boolean = false
    )

    private val h = Handler(Looper.getMainLooper())
    private val cm = ctx.getSystemService(ConnectivityManager::class.java)
    private val wm = ctx.applicationContext.getSystemService(WifiManager::class.java)
    private val tm = ctx.getSystemService(TelephonyManager::class.java)
    private var started = false

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = refresh()
    }
    private val net = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { h.post { refresh() } }
        override fun onLost(n: Network) { h.post { refresh() } }
        override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) { h.post { refresh() } }
    }
    private val tick = object : Runnable {
        override fun run() { refresh(); h.postDelayed(this, 3000) }
    }

    fun start() {
        if (started) return
        started = true
        ctx.registerReceiver(rx, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        try { cm.registerDefaultNetworkCallback(net) } catch (_: Exception) {}
        h.post(tick)
    }

    fun stop() {
        if (!started) return
        started = false
        h.removeCallbacksAndMessages(null)
        try { ctx.unregisterReceiver(rx) } catch (_: Exception) {}
        try { cm.unregisterNetworkCallback(net) } catch (_: Exception) {}
    }

    @Suppress("DEPRECATION")
    fun refresh() {
        val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lv = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val sc = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (lv >= 0 && sc > 0) lv * 100 / sc else 0
        val status = b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1

        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val wl = if (wifi) {
            try { wm.calculateSignalLevel(wm.connectionInfo.rssi).coerceIn(0, 4) } catch (_: Exception) { 0 }
        } else 0

        val cl = try { tm.signalStrength?.level ?: 0 } catch (_: SecurityException) { 0 }

        cb(
            State(
                level = pct,
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING,
                full = status == BatteryManager.BATTERY_STATUS_FULL,
                online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
                wifiOn = wifi,
                wifiLevel = wl,
                simReady = tm.simState == TelephonyManager.SIM_STATE_READY,
                cellLevel = cl.coerceIn(0, 4),
                onMobileData = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            )
        )
    }
}
