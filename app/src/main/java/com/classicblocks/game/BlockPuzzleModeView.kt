package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

class BlockPuzzleModeView(context: Context, private val onChoose: (String) -> Unit, private val onHome: () -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private val buttons = Array(3) { RectF() }
    private val difficultyButtons = Array(3) { RectF() }
    private val home = RectF()
    private val modes = listOf("classic", "level", "timed")
    private val names = listOf("经典模式", "闯关模式（50关）", "限时模式")
    private val hints = listOf("使用完整方块库（原困难模式）", "经典方块外观，收集线框图案", "120秒内尽可能多得分")
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        c.drawColor(Color.BLACK)
        val w = width.toFloat(); val h = height.toFloat(); val u = minOf(w, h)
        paint.color = Color.LTGRAY; paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        paint.textSize = (u * .075f).coerceIn(25f, 42f)
        c.drawText("经典方块", w / 2f, h * .16f, paint)
        paint.color = Color.GRAY; paint.textSize = 14f * d
        c.drawText("选择游戏模式", w / 2f, h * .21f, paint)
        val top = h * .30f
        val bh = minOf(76f * d, h * .17f)
        val gap = 12f * d
        for (i in 0..2) {
            val r = RectF(w * .10f, top + i * (bh + gap), w * .90f, top + i * (bh + gap) + bh)
            buttons[i] = r
            paint.color = Color.rgb(20, 20, 20); c.drawRoundRect(r, 9f * d, 9f * d, paint)
            paint.color = Color.LTGRAY; paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.4f * d
            c.drawRoundRect(r, 9f * d, 9f * d, paint); paint.style = Paint.Style.FILL
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD; paint.textSize = 19f * d
            c.drawText(names[i], w / 2f, r.centerY() - 4f * d, paint)
            paint.typeface = android.graphics.Typeface.DEFAULT; paint.color = Color.GRAY; paint.textSize = 12f * d
            c.drawText(hints[i], w / 2f, r.centerY() + 19f * d, paint)
        }
        home.set(w * .34f, h * .86f, w * .66f, h * .93f)
        paint.color = Color.rgb(20, 20, 20); c.drawRoundRect(home, 7f * d, 7f * d, paint)
        paint.color = Color.LTGRAY; paint.style = Paint.Style.STROKE; c.drawRoundRect(home, 7f * d, 7f * d, paint); paint.style = Paint.Style.FILL
        paint.textSize = 15f * d; c.drawText("返回游戏列表", w / 2f, home.centerY() + 5f * d, paint)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            buttons.forEachIndexed { i, r -> if (r.contains(e.x, e.y)) {
                onChoose(if (i == 0) "classic_hard" else modes[i])
                return true
            } }
            if (home.contains(e.x, e.y)) {
                onHome()
                return true
            }
        }
        return true
    }
}
