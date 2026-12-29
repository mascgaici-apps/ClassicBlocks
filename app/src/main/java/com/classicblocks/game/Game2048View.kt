package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.random.Random

class Game2048View(context: Context, private val onHome: () -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val board = Array(4) { IntArray(4) }
    private val bestPrefs = context.getSharedPreferences("classicblocks_2048", Context.MODE_PRIVATE)
    private var score = 0
    private var best = bestPrefs.getInt("best", 0)
    private var over = false
    private var won = false
    private var keepPlaying = false
    private var landscape = false
    private var gridRect = RectF()
    private var tileRects = Array(4) { Array(4) { RectF() } }
    private var newRect = RectF()
    private var homeRect = RectF()
    private var continueRect = RectF()
    private var downX = 0f
    private var downY = 0f
    private val gap get() = 7f * resources.displayMetrics.density

    init { newGame() }

    private fun newGame() {
        for (r in 0..3) board[r].fill(0)
        score = 0
        over = false
        won = false
        keepPlaying = false
        spawn(); spawn()
        invalidate()
    }

    private fun spawn() {
        val empty = mutableListOf<Pair<Int, Int>>()
        for (r in 0..3) for (c in 0..3) if (board[r][c] == 0) empty.add(r to c)
        if (empty.isEmpty()) return
        val (r, c) = empty.random()
        board[r][c] = if (Random.nextInt(10) == 0) 4 else 2
    }

    private fun move(direction: Int) {
        if (over || (won && !keepPlaying)) return
        val before = Array(4) { board[it].clone() }
        var gained = 0
        for (line in 0..3) {
            val values = (0..3).map { index ->
                when (direction) {
                    0 -> board[line][index]       // left
                    1 -> board[line][3 - index]   // right
                    2 -> board[index][line]       // up
                    else -> board[3 - index][line] // down
                }
            }.filter { it != 0 }.toMutableList()
            val merged = mutableListOf<Int>()
            var i = 0
            while (i < values.size) {
                if (i + 1 < values.size && values[i] == values[i + 1]) {
                    val v = values[i] * 2
                    merged.add(v); gained += v; i += 2
                    if (v == 2048) won = true
                } else {
                    merged.add(values[i]); i++
                }
            }
            while (merged.size < 4) merged.add(0)
            for (index in 0..3) {
                when (direction) {
                    0 -> board[line][index] = merged[index]
                    1 -> board[line][3 - index] = merged[index]
                    2 -> board[index][line] = merged[index]
                    else -> board[3 - index][line] = merged[index]
                }
            }
        }
        var changed = false
        for (r in 0..3) for (c in 0..3) if (before[r][c] != board[r][c]) changed = true
        if (!changed) return
        score += gained
        if (score > best) {
            best = score
            bestPrefs.edit().putInt("best", best).apply()
        }
        spawn()
        over = !canMove()
        invalidate()
    }

    private fun canMove(): Boolean {
        for (r in 0..3) for (c in 0..3) {
            if (board[r][c] == 0) return true
            if (r < 3 && board[r][c] == board[r + 1][c]) return true
            if (c < 3 && board[r][c] == board[r][c + 1]) return true
        }
        return false
    }

    private fun tileColor(value: Int): Int = when (value) {
        0 -> Color.rgb(38, 38, 38)
        2 -> Color.rgb(205, 205, 195)
        4 -> Color.rgb(190, 190, 170)
        8 -> Color.rgb(170, 145, 105)
        16 -> Color.rgb(165, 115, 75)
        32 -> Color.rgb(160, 90, 65)
        64 -> Color.rgb(145, 65, 55)
        128 -> Color.rgb(185, 165, 95)
        256 -> Color.rgb(185, 155, 65)
        512 -> Color.rgb(190, 140, 45)
        1024 -> Color.rgb(190, 125, 35)
        else -> Color.rgb(205, 175, 55)
    }

    private fun drawButton(c: Canvas, rect: RectF, label: String) {
        paint.color = Color.rgb(30, 30, 30); paint.style = Paint.Style.FILL
        c.drawRoundRect(rect, 8f, 8f, paint)
        paint.color = Color.rgb(195, 195, 185); paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f * resources.displayMetrics.density
        c.drawRoundRect(rect, 8f, 8f, paint)
        paint.style = Paint.Style.FILL; paint.color = Color.rgb(220, 220, 210)
        paint.textAlign = Paint.Align.CENTER; paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textSize = (rect.height() * .34f).coerceIn(12f, 22f)
        c.drawText(label, rect.centerX(), rect.centerY() + paint.textSize * .34f, paint)
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        c.drawColor(Color.BLACK)
        val w = width.toFloat(); val h = height.toFloat(); val u = minOf(w, h)
        landscape = w > h * 1.15f
        paint.color = Color.rgb(220, 220, 210); paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        paint.textSize = (u * .085f).coerceIn(30f, 48f)
        c.drawText("2048", if (landscape) w * .28f else w / 2f, h * .105f, paint)

        if (landscape) {
            val side = minOf(h * .72f, w * .48f)
            val left = w * .055f
            val top = (h - side) / 2f + h * .035f
            gridRect = RectF(left, top, left + side, top + side)
        } else {
            val side = minOf(w * .91f, h * .52f)
            val top = h * .27f
            gridRect = RectF((w - side) / 2f, top, (w + side) / 2f, top + side)
        }
        drawStats(c, w, h, u)
        drawBoard(c)
        drawActions(c, w, h, u)
        if (won && !keepPlaying) drawOverlay(c, w, h, "达到 2048！", "继续挑战或重新开始")
        else if (over) drawOverlay(c, w, h, "游戏结束", "再来一局吧")
    }

    private fun drawStats(c: Canvas, w: Float, h: Float, u: Float) {
        val boxW = if (landscape) w * .19f else w * .27f
        val boxH = if (landscape) h * .15f else h * .085f
        val y = if (landscape) h * .12f else h * .15f
        val center = if (landscape) w * .73f else w / 2f
        val gapX = u * .035f
        val labels = listOf("SCORE" to score.toString(), "BEST" to best.toString())
        for (i in labels.indices) {
            val x = center + (i - .5f) * (boxW + gapX)
            val r = RectF(x - boxW / 2f, y, x + boxW / 2f, y + boxH)
            paint.color = Color.rgb(35, 35, 35); paint.style = Paint.Style.FILL
            c.drawRoundRect(r, 7f, 7f, paint)
            paint.color = Color.rgb(145, 145, 135); paint.textAlign = Paint.Align.CENTER
            paint.textSize = (boxH * .25f).coerceIn(9f, 13f)
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            c.drawText(labels[i].first, r.centerX(), r.top + boxH * .32f, paint)
            paint.color = Color.rgb(230, 230, 220); paint.textSize = (boxH * .43f).coerceIn(14f, 23f)
            c.drawText(labels[i].second, r.centerX(), r.top + boxH * .79f, paint)
        }
    }

    private fun drawBoard(c: Canvas) {
        paint.color = Color.rgb(75, 75, 65); paint.style = Paint.Style.FILL
        c.drawRoundRect(gridRect, 10f, 10f, paint)
        val side = gridRect.width()
        val cell = side / 4f
        for (r in 0..3) for (col in 0..3) {
            val rect = RectF(gridRect.left + col * cell + gap / 2f, gridRect.top + r * cell + gap / 2f,
                gridRect.left + (col + 1) * cell - gap / 2f, gridRect.top + (r + 1) * cell - gap / 2f)
            val v = board[r][col]
            paint.color = tileColor(v); paint.style = Paint.Style.FILL
            c.drawRoundRect(rect, 6f, 6f, paint)
            if (v != 0) {
                paint.color = if (v <= 4) Color.rgb(55, 55, 48) else Color.WHITE
                paint.textAlign = Paint.Align.CENTER; paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
                paint.textSize = (cell * when { v < 100 -> .43f; v < 1000 -> .34f; else -> .27f }).coerceIn(13f, 36f)
                c.drawText(v.toString(), rect.centerX(), rect.centerY() + paint.textSize * .34f, paint)
            }
            tileRects[r][col] = rect
        }
    }

    private fun drawActions(c: Canvas, w: Float, h: Float, u: Float) {
        if (landscape) {
            val x = gridRect.right + w * .055f
            val width = w - x - w * .055f
            val bh = minOf(h * .13f, 54f * resources.displayMetrics.density)
            val gapY = h * .035f
            newRect = RectF(x, gridRect.top + gridRect.height() * .30f, x + width, gridRect.top + gridRect.height() * .30f + bh)
            homeRect = RectF(x, newRect.bottom + gapY, x + width, newRect.bottom + gapY + bh)
            continueRect = RectF(x, homeRect.bottom + gapY, x + width, homeRect.bottom + gapY + bh)
        } else {
            val bw = w * .40f; val bh = minOf(u * .09f, 52f * resources.displayMetrics.density)
            val y = gridRect.bottom + u * .045f
            newRect = RectF(w / 2f - bw - u * .025f, y, w / 2f - u * .025f, y + bh)
            homeRect = RectF(w / 2f + u * .025f, y, w / 2f + bw + u * .025f, y + bh)
            continueRect = RectF(w * .22f, y + bh + u * .025f, w * .78f, y + 2 * bh + u * .025f)
        }
        drawButton(c, newRect, "新游戏")
        drawButton(c, homeRect, "返回")
        if (won && !keepPlaying) drawButton(c, continueRect, "继续挑战")
    }

    private fun drawOverlay(c: Canvas, w: Float, h: Float, title: String, subtitle: String) {
        val r = RectF(w * .10f, h * .40f, w * .90f, h * .60f)
        paint.color = Color.argb(225, 0, 0, 0); c.drawRoundRect(r, 12f, 12f, paint)
        paint.color = Color.WHITE; paint.textAlign = Paint.Align.CENTER
        paint.textSize = (minOf(w, h) * .065f).coerceIn(22f, 34f)
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(title, w / 2f, r.top + r.height() * .43f, paint)
        paint.textSize = (minOf(w, h) * .032f).coerceIn(12f, 18f)
        c.drawText(subtitle, w / 2f, r.top + r.height() * .72f, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; return true }
            MotionEvent.ACTION_UP -> {
                val dx = e.x - downX; val dy = e.y - downY
                if (abs(dx) > 24f * resources.displayMetrics.density || abs(dy) > 24f * resources.displayMetrics.density) {
                    if (abs(dx) > abs(dy)) move(if (dx < 0) 0 else 1) else move(if (dy < 0) 2 else 3)
                    return true
                }
                when {
                    newRect.contains(e.x, e.y) -> newGame()
                    homeRect.contains(e.x, e.y) -> onHome()
                    won && !keepPlaying && continueRect.contains(e.x, e.y) -> { keepPlaying = true; invalidate() }
                    gridRect.contains(e.x, e.y) -> { /* Tap is intentionally ignored; use swipe gestures. */ }
                }
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
