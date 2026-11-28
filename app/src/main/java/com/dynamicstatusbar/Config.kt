package com.dynamicstatusbar

import android.content.SharedPreferences

data class Config(
    val enabled: Boolean = true,
    val showPct: Boolean = true,
    val pulse: Boolean = true,
    val lowIdx: Int = 0,
    val theme: Int = 0,
    val battStyle: Int = 0,
    val showWifi: Boolean = true,
    val showCell: Boolean = true,
    val scale: Float = 1f,
    val widthDp: Int = 150
) {
    companion object {
        fun load(sp: SharedPreferences) = Config(
            sp.getBoolean("enabled", true),
            sp.getBoolean("pct", true),
            sp.getBoolean("pulse", true),
            sp.getInt("low", 0),
            sp.getInt("theme", 0),
            sp.getInt("bstyle", 0),
            sp.getBoolean("wifi", true),
            sp.getBoolean("cell", true),
            sp.getInt("scale", 100) / 100f,
            sp.getInt("width", 150)
        )
    }
}
