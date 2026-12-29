package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.random.Random

class TetrisView(context: Context) : View(context) {
    private val gray = Color.rgb(145, 145, 145)
    private val black = Color.BLACK
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())
    private val rows = 20
    private val cols = 10
    private val board = Array(rows) { IntArray(cols) }
    private val shapes = arrayOf(
        arrayOf(intArrayOf(0,1), intArrayOf(1,1), intArrayOf(2,1), intArrayOf(3,1)),
        arrayOf(intArrayOf(0,0), intArrayOf(0,1), intArrayOf(1,1), intArrayOf(2,1)),
        arrayOf(intArrayOf(2,0), intArrayOf(0,1), intArrayOf(1,1), intArrayOf(2,1)),
        arrayOf(intArrayOf(1,0), intArrayOf(2,0), intArrayOf(1,1), intArrayOf(2,1)),
        arrayOf(intArrayOf(1,0), intArrayOf(2,0), intArrayOf(0,1), intArrayOf(1,1)),
        arrayOf(intArrayOf(1,0), intArrayOf(0,1), intArrayOf(1,1), intArrayOf(2,1)),
        arrayOf(intArrayOf(0,0), intArrayOf(1,0), intArrayOf(1,1), intArrayOf(2,1))
    )
    private data class Piece(val type: Int, var cells: Array<IntArray>, var x: Int = 3, var y: Int = 0)
    private fun piece(type: Int = Random.nextInt(7)) = Piece(type, shapes[type].map { it.copyOf() }.toTypedArray())
    private var current = piece()
    private var nextType = Random.nextInt(7)
    private var score = 0
    private var lines = 0
    private var level = 1
    private var high = context.getSharedPreferences("game", Context.MODE_PRIVATE).getInt("high", 0)
    private var running = true
    private var lifecyclePaused = false
    private var gameOver = false
    private var lastDrop = System.currentTimeMillis()
    private var cell = 0f
    private var boardLeft = 0f
    private var boardTop = 0f
    private var boardWidth = 0f
    private var controlTop = 0f
    private var controlHeight = 0f
    private var pauseRect = RectF()
    private var restartRect = RectF()
    private var downRect = RectF()
    private var leftRect = RectF()
    private var rotateRect = RectF()
    private var rightRect = RectF()
    private var downHeld = false
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var lastMoveAt = 0L

    private val ticker = object : Runnable {
        override fun run() {
            if (running && !lifecyclePaused && !gameOver) {
                val interval = (650L - (level - 1) * 45L).coerceAtLeast(100L)
                if (System.currentTimeMillis() - lastDrop >= if (downHeld) 55L else interval) {
                    if (!move(0, 1)) lockPiece()
                    lastDrop = System.currentTimeMillis()
                    invalidate()
                }
            }
            handler.postDelayed(this, 35L)
        }
    }

    init { isFocusable = true; handler.post(ticker) }

    private fun valid(p: Piece, dx: Int = 0, dy: Int = 0, cells: Array<IntArray> = p.cells): Boolean =
        cells.all { c ->
            val x = p.x + c[0] + dx
            val y = p.y + c[1] + dy
            x in 0 until cols && y < rows && (y < 0 || board[y][x] == 0)
        }

    private fun move(dx: Int, dy: Int): Boolean {
        if (!valid(current, dx, dy)) return false
        current.x += dx; current.y += dy
        return true
    }

    private fun rotate() {
        val rotated = current.cells.map { intArrayOf(1 - it[1], it[0]) }.toTypedArray()
        val minX = rotated.minOf { it[0] }; val minY = rotated.minOf { it[1] }
        rotated.forEach { it[0] -= minX; it[1] -= minY }
        for (kick in intArrayOf(0, -1, 1, -2, 2)) {
            if (valid(current, kick, 0, rotated)) {
                current.x += kick; current.cells = rotated; return
            }
        }
    }

    private fun hardDrop() {
        while (move(0, 1)) score += 2
        lockPiece()
    }

    private fun lockPiece() {
        current.cells.forEach { c ->
            val x = current.x + c[0]; val y = current.y + c[1]
            if (y in 0 until rows && x in 0 until cols) board[y][x] = current.type + 1
        }
        var cleared = 0
        var r = rows - 1
        while (r >= 0) {
            if (board[r].all { it != 0 }) {
                for (y in r downTo 1) board[y] = board[y - 1].copyOf()
                board[0] = IntArray(cols); cleared++
            } else r--
        }
        if (cleared > 0) {
            score += intArrayOf(0, 100, 300, 500, 800)[cleared.coerceAtMost(4)] * level
            lines += cleared; level = lines / 10 + 1
        }
        if (score > high) {
            high = score
            context.getSharedPreferences("game", Context.MODE_PRIVATE).edit().putInt("high", high).apply()
        }
        current = Piece(nextType, shapes[nextType].map { it.copyOf() }.toTypedArray())
        nextType = Random.nextInt(7)
        if (!valid(current)) { gameOver = true; running = false }
    }

    private fun restart() {
        for (r in 0 until rows) board[r].fill(0)
        score = 0; lines = 0; level = 1
        current = piece(); nextType = Random.nextInt(7)
        gameOver = false; running = true; lifecyclePaused = false
        lastDrop = System.currentTimeMillis(); invalidate()
    }

    fun pauseForLifecycle() { lifecyclePaused = true; invalidate() }
    fun resumeForLifecycle() {
        lifecyclePaused = false
        lastDrop = System.currentTimeMillis()
        invalidate()
    }

    private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float, align: Paint.Align = Paint.Align.LEFT) {
        paint.color = gray; paint.style = Paint.Style.FILL; paint.textAlign = align
        paint.textSize = size; paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        canvas.drawText(value, x, y, paint)
    }

    private fun button(canvas: Canvas, rect: RectF, label: String, size: Float) {
        paint.color = black; paint.style = Paint.Style.FILL
        canvas.drawRoundRect(rect, 9f, 9f, paint)
        paint.color = gray; paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.6f
        canvas.drawRoundRect(rect, 9f, 9f, paint)
        paint.style = Paint.Style.FILL
        text(canvas, label, rect.centerX(), rect.centerY() + size * .34f, size, Paint.Align.CENTER)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas); canvas.drawColor(black)
        val w = width.toFloat(); val h = height.toFloat()
        text(canvas, "经典俄罗斯方块", w / 2, h * .075f, w * .065f, Paint.Align.CENTER)
        val availableBoardH = h * .62f
        val availableBoardW = w * .69f
        cell = minOf(availableBoardW / cols, availableBoardH / rows)
        boardWidth = cell * cols
        boardLeft = w * .045f
        boardTop = h * .16f
        val boardH = cell * rows
        paint.color = gray; paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f
        canvas.drawRect(boardLeft, boardTop, boardLeft + boardWidth, boardTop + boardH, paint)
        paint.strokeWidth = .65f
        for (c in 1 until cols) canvas.drawLine(boardLeft + c * cell, boardTop, boardLeft + c * cell, boardTop + boardH, paint)
        for (r in 1 until rows) canvas.drawLine(boardLeft, boardTop + r * cell, boardLeft + boardWidth, boardTop + r * cell, paint)
        paint.style = Paint.Style.FILL
        for (r in 0 until rows) for (c in 0 until cols) if (board[r][c] != 0) drawBlock(canvas, c, r)
        current.cells.forEach { drawBlock(canvas, current.x + it[0], current.y + it[1]) }

        val sx = boardLeft + boardWidth + w * .035f
        val sideSize = w * .034f
        text(canvas, "下一个", sx, boardTop + sideSize, sideSize)
        shapes[nextType].forEach { c -> drawMini(canvas, sx + c[0] * cell * .19f, boardTop + sideSize * 1.8f + c[1] * cell * .19f, cell * .17f) }
        val infoY = boardTop + cell * 3.2f
        text(canvas, "分数", sx, infoY, sideSize)
        text(canvas, score.toString(), sx, infoY + sideSize * 1.35f, sideSize)
        text(canvas, "最高", sx, infoY + sideSize * 2.8f, sideSize)
        text(canvas, high.toString(), sx, infoY + sideSize * 4.15f, sideSize)
        text(canvas, "等级", sx, infoY + sideSize * 5.6f, sideSize)
        text(canvas, level.toString(), sx, infoY + sideSize * 6.95f, sideSize)
        text(canvas, "消行", sx, infoY + sideSize * 8.4f, sideSize)
        text(canvas, lines.toString(), sx, infoY + sideSize * 9.75f, sideSize)

        controlTop = boardTop + boardH + h * .035f
        controlHeight = minOf(h * .075f, w * .15f)
        val gap = w * .025f
        val bw = (w - gap * 5) / 4
        leftRect = RectF(gap, controlTop, gap + bw, controlTop + controlHeight)
        rotateRect = RectF(gap * 2 + bw, controlTop, gap * 2 + bw * 2, controlTop + controlHeight)
        rightRect = RectF(gap * 3 + bw * 2, controlTop, gap * 3 + bw * 3, controlTop + controlHeight)
        downRect = RectF(gap * 4 + bw * 3, controlTop, gap * 4 + bw * 4, controlTop + controlHeight)
        val btnSize = w * .055f
        button(canvas, leftRect, "←", btnSize); button(canvas, rotateRect, "旋转", btnSize * .72f)
        button(canvas, rightRect, "→", btnSize); button(canvas, downRect, "↓", btnSize)
        val bottom = controlTop + controlHeight + h * .025f
        pauseRect = RectF(w * .10f, bottom, w * .46f, bottom + controlHeight)
        restartRect = RectF(w * .54f, bottom, w * .90f, bottom + controlHeight)
        button(canvas, pauseRect, if (running) "暂停" else "继续", btnSize * .72f)
        button(canvas, restartRect, "重新开始", btnSize * .72f)

        if (!running || lifecyclePaused || gameOver) {
            paint.color = Color.rgb(45, 45, 45); paint.style = Paint.Style.FILL
            val overlay = RectF(boardLeft + 5, boardTop + boardH * .38f, boardLeft + boardWidth - 5, boardTop + boardH * .62f)
            canvas.drawRoundRect(overlay, 8f, 8f, paint)
            text(canvas, if (gameOver) "游戏结束" else "已暂停", overlay.centerX(), overlay.centerY(), w * .055f, Paint.Align.CENTER)
        }
    }

    private fun drawBlock(canvas: Canvas, x: Int, y: Int) {
        if (y < 0) return
        val l = boardLeft + x * cell; val t = boardTop + y * cell
        paint.color = gray; paint.style = Paint.Style.FILL
        canvas.drawRect(l + 1, t + 1, l + cell - 1, t + cell - 1, paint)
    }
    private fun drawMini(canvas: Canvas, x: Float, y: Float, size: Float) {
        paint.color = gray; paint.style = Paint.Style.FILL
        canvas.drawRect(x, y, x + size, y + size, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x; touchStartY = event.y; lastMoveAt = 0L
                if (leftRect.contains(event.x, event.y)) { move(-1, 0); invalidate() }
                else if (rightRect.contains(event.x, event.y)) { move(1, 0); invalidate() }
                else if (rotateRect.contains(event.x, event.y)) { rotate(); invalidate() }
                else if (downRect.contains(event.x, event.y)) { downHeld = true; if (!move(0,1)) lockPiece(); invalidate() }
                else if (pauseRect.contains(event.x, event.y)) { running = !running; lastDrop = System.currentTimeMillis(); invalidate() }
                else if (restartRect.contains(event.x, event.y)) restart()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (downHeld) return true
                val dx = event.x - touchStartX
                val dy = event.y - touchStartY
                val now = System.currentTimeMillis()
                if (kotlin.math.abs(dx) > cell * .75f && now - lastMoveAt > 90L) {
                    move(if (dx > 0) 1 else -1, 0); touchStartX = event.x; lastMoveAt = now; invalidate()
                } else if (dy > cell * .85f && now - lastMoveAt > 90L) {
                    if (!move(0, 1)) lockPiece()
                    touchStartY = event.y; lastMoveAt = now; invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (downHeld) { downHeld = false; lastDrop = System.currentTimeMillis() }
                performClick(); return true
            }
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
