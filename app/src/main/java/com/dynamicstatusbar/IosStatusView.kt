package com.dynamicstatusbar

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/** Draws iOS 26 style cell bars, Wi-Fi and battery from live SystemMonitor.State. */
class IosStatusView(ctx: Context) : View(ctx) {

    private var st = SystemMonitor.State()
    private var cfg = Config()
    private var pulse = 1f
    private var anim: ValueAnimator? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()
    private val lowColors = intArrayOf(0xFFFF3B30.toInt(), 0xFFFF9500.toInt(), 0xFFFF2D92.toInt())

    fun update(s: SystemMonitor.State, c: Config) {
        st = s; cfg = c
        syncAnim()
        invalidate()
    }

    private fun d(v: Float) = v * resources.displayMetrics.density * cfg.scale
    private fun alpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    private fun dark() = when (cfg.theme) {
        1 -> true
        2 -> false
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    private fun syncAnim() {
        val need = isAttachedToWindow && ((st.charging && cfg.pulse) || (!st.charging && !st.full && st.level <= 10))
        if (need && anim == null) {
            anim = ValueAnimator.ofFloat(1f, 0.5f).apply {
                duration = 900
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener { pulse = it.animatedValue as Float; invalidate() }
                start()
            }
        } else if (!need && anim != null) {
            anim?.cancel(); anim = null; pulse = 1f
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); syncAnim() }
    override fun onDetachedFromWindow() { anim?.cancel(); anim = null; super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val dk = dark()
        val fg = if (dk) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        val bg = if (dk) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        c.drawColor(bg)
        var right = width - d(14f)
        right = drawBattery(c, right, fg, bg) - d(7f)
        if (cfg.showWifi && st.wifiOn) right = drawWifi(c, right, fg) - d(7f)
        if (cfg.showCell) drawCell(c, right, fg)
    }

    private fun drawBattery(c: Canvas, right: Float, fg: Int, bg: Int): Float {
        val cy = height / 2f
        val bw = d(27f); val bh = d(13f)
        val bodyRight = right - d(3.5f)
        val bodyLeft = bodyRight - bw
        val top = cy - bh / 2; val bottom = cy + bh / 2
        val lvl = st.level.coerceIn(0, 100)
        val col = when {
            st.full -> 0xFF30D158.toInt()
            st.charging -> 0xFFFFD60A.toInt()
            lvl <= 10 -> lowColors[0]
            lvl <= 20 -> lowColors[cfg.lowIdx.coerceIn(0, 2)]
            else -> fg
        }
        val animating = (st.charging && cfg.pulse) || (!st.charging && !st.full && lvl <= 10)
        val fa = if (animating) pulse else 1f

        // tip
        p.style = Paint.Style.FILL
        p.color = alpha(fg, 0x80)
        rect.set(bodyRight + d(1f), cy - d(2.2f), bodyRight + d(2.6f), cy + d(2.2f))
        c.drawRoundRect(rect, d(1f), d(1f), p)

        var left = bodyLeft
        rect.set(bodyLeft, top, bodyRight, bottom)

        if (cfg.battStyle == 0) {
            // iOS 26 filled style: gray track, colored fill, number + bolt inside
            p.color = alpha(fg, 0x80)
            c.drawRoundRect(rect, d(4f), d(4f), p)
            c.save()
            path.reset(); path.addRoundRect(rect, d(4f), d(4f), Path.Direction.CW)
            c.clipPath(path)
            p.color = alpha(col, (255 * fa).toInt())
            c.drawRect(bodyLeft, top, bodyLeft + bw * lvl / 100f, bottom, p)
            c.restore()

            val txt = if (cfg.showPct) "$lvl" else ""
            p.textSize = d(if (lvl >= 100) 9.5f else 11f)
            p.typeface = Typeface.DEFAULT_BOLD
            val tw = if (txt.isEmpty()) 0f else p.measureText(txt)
            val boltW = if (st.charging) d(6f) else 0f
            val gap = if (tw > 0 && boltW > 0) d(0.5f) else 0f
            var x = bodyLeft + (bw - (tw + gap + boltW)) / 2
            p.color = bg
            if (tw > 0) {
                val fm = p.fontMetrics
                c.drawText(txt, x, cy - (fm.ascent + fm.descent) / 2, p)
                x += tw + gap
            }
            if (boltW > 0) drawBolt(c, x, cy - d(5f), boltW, d(10f))
        } else {
            // outlined style, percent outside on the left
            p.style = Paint.Style.STROKE
            p.strokeWidth = d(1.2f)
            p.color = alpha(fg, 0x80)
            rect.inset(d(0.6f), d(0.6f))
            c.drawRoundRect(rect, d(4f), d(4f), p)
            p.style = Paint.Style.FILL
            val iw = (bw - d(4f)) * lvl / 100f
            if (iw > 0) {
                p.color = alpha(col, (255 * fa).toInt())
                rect.set(bodyLeft + d(2f), top + d(2f), bodyLeft + d(2f) + iw, bottom - d(2f))
                c.drawRoundRect(rect, d(2.2f), d(2.2f), p)
            }
            if (st.charging) {
                p.color = alpha(fg, 0xFF)
                drawBolt(c, bodyLeft - d(8f), cy - d(5f), d(6f), d(10f))
                left = bodyLeft - d(9f)
            }
            if (cfg.showPct) {
                p.textSize = d(11f); p.typeface = Typeface.DEFAULT_BOLD
                p.color = fg; p.textAlign = Paint.Align.RIGHT
                val fm = p.fontMetrics
                c.drawText("$lvl", left - d(3f), cy - (fm.ascent + fm.descent) / 2, p)
                p.textAlign = Paint.Align.LEFT
                left -= d(3f) + p.measureText("$lvl")
            }
        }
        return left
    }

    private fun drawBolt(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        path.reset()
        path.moveTo(x + w * 0.62f, y)
        path.lineTo(x, y + h * 0.58f)
        path.lineTo(x + w * 0.46f, y + h * 0.58f)
        path.lineTo(x + w * 0.36f, y + h)
        path.lineTo(x + w, y + h * 0.38f)
        path.lineTo(x + w * 0.54f, y + h * 0.38f)
        path.close()
        p.style = Paint.Style.FILL
        c.drawPath(path, p)
    }

    private fun drawWifi(c: Canvas, right: Float, fg: Int): Float {
        val w = d(19f)
        val cx = right - w / 2
        val by = height / 2f + d(6.2f)
        val on = st.wifiLevel
        p.style = Paint.Style.FILL
        p.color = fg
        rect.set(cx - d(4.3f), by - d(4.3f), cx + d(4.3f), by + d(4.3f))
        c.drawArc(rect, 225f, 90f, true, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = d(2.3f)
        p.strokeCap = Paint.Cap.ROUND
        val radii = floatArrayOf(d(7.9f), d(11.5f))
        for (i in radii.indices) {
            p.color = if (on >= i + 2) fg else alpha(fg, 0x55)
            val r = radii[i]
            rect.set(cx - r, by - r, cx + r, by + r)
            c.drawArc(rect, 225f, 90f, false, p)
        }
        p.strokeCap = Paint.Cap.BUTT
        p.style = Paint.Style.FILL
        return right - w
    }

    private fun drawCell(c: Canvas, right: Float, fg: Int) {
        val bw = d(3.3f); val gap = d(1.8f)
        val hs = floatArrayOf(4.5f, 7f, 9.5f, 12.5f)
        val left = right - (4 * bw + 3 * gap)
        val base = height / 2f + d(6.25f)
        p.style = Paint.Style.FILL
        for (i in 0..3) {
            val lit = st.simReady && st.cellLevel >= i + 1
            p.color = if (lit) fg else alpha(fg, 0x55)
            val x = left + i * (bw + gap)
            rect.set(x, base - d(hs[i]), x + bw, base)
            c.drawRoundRect(rect, d(1.2f), d(1.2f), p)
        }
    }
}
