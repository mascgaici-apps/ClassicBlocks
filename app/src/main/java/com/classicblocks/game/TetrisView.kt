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
import kotlin.math.abs
import kotlin.random.Random

class TetrisView(context: Context) : View(context) {
    private val black = Color.BLACK
    private val gray = Color.rgb(150, 150, 150)
    private val dim = Color.rgb(55, 55, 55)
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
    private fun piece(type: Int = Random.nextInt(7)) =
        Piece(type, shapes[type].map { it.copyOf() }.toTypedArray())

    private var current = piece()
    private var nextType = Random.nextInt(7)
    private var score = 0
    private var lines = 0
    private var high = context.getSharedPreferences("game", Context.MODE_PRIVATE).getInt("high", 0)
    private var speed = context.getSharedPreferences("game", Context.MODE_PRIVATE).getInt("speed", 5).coerceIn(1, 10)
    private var running = true
    private var lifecyclePaused = false
    private var gameOver = false
    private var lastDrop = System.currentTimeMillis()
    private var cell = 0f
    private var boardLeft = 0f
    private var boardTop = 0f
    private var boardWidth = 0f
    private var boardHeight = 0f
    private var controlTop = 0f
    private var controlHeight = 0f
    private var pauseRect = RectF()
    private var restartRect = RectF()
    private var downRect = RectF()
    private var leftRect = RectF()
    private var rotateRect = RectF()
    private var rightRect = RectF()
    private var speedRect = RectF()
    private var downHeld = false
    private var draggingSpeed = false
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var lastMoveAt = 0L
    private var tickerAttached = false

    private val ticker = object : Runnable {
        override fun run() {
            if (running && !lifecyclePaused && !gameOver) {
                val interval = (1200L - (speed - 1) * 100L).coerceAtLeast(300L)
                val threshold = if (downHeld) 55L else interval
                if (System.currentTimeMillis() - lastDrop >= threshold) {
                    if (!move(0, 1)) lockPiece()
                    lastDrop = System.currentTimeMillis()
                    invalidate()
                }
            }
            if (tickerAttached) handler.postDelayed(this, 35L)
        }
    }

    init { isFocusable = true }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!tickerAttached) {
            tickerAttached = true
            handler.removeCallbacks(ticker)
            handler.post(ticker)
        }
    }

    override fun onDetachedFromWindow() {
        tickerAttached = false
        handler.removeCallbacks(ticker)
        downHeld = false
        draggingSpeed = false
        super.onDetachedFromWindow()
    }

    private fun valid(p: Piece, dx: Int = 0, dy: Int = 0, cells: Array<IntArray> = p.cells): Boolean =
        cells.all { c ->
            val x = p.x + c[0] + dx
            val y = p.y + c[1] + dy
            x in 0 until cols && y < rows && (y < 0 || board[y][x] == 0)
        }

    private fun move(dx: Int, dy: Int): Boolean {
        if (!valid(current, dx, dy)) return false
        current.x += dx
        current.y += dy
        return true
    }

    private fun rotate() {
        if (current.type == 3) return
        val rotated = current.cells.map { intArrayOf(1 - it[1], it[0]) }.toTypedArray()
        val minX = rotated.minOf { it[0] }
        val minY = rotated.minOf { it[1] }
        rotated.forEach { it[0] -= minX; it[1] -= minY }
        for (kick in intArrayOf(0, -1, 1, -2, 2)) {
            if (valid(current, kick, 0, rotated)) {
                current.x += kick
                current.cells = rotated
                return
            }
        }
    }

    private fun lockPiece() {
        current.cells.forEach { c ->
            val x = current.x + c[0]
            val y = current.y + c[1]
            if (y in 0 until rows && x in 0 until cols) board[y][x] = current.type + 1
        }
        var cleared = 0
        var r = rows - 1
        while (r >= 0) {
            if (board[r].all { it != 0 }) {
                for (y in r downTo 1) board[y] = board[y - 1].copyOf()
                board[0] = IntArray(cols)
                cleared++
            } else r--
        }
        if (cleared > 0) {
            score += intArrayOf(0, 100, 300, 500, 800)[cleared.coerceAtMost(4)]
            lines += cleared
        }
        if (score > high) {
            high = score
            context.getSharedPreferences("game", Context.MODE_PRIVATE).edit().putInt("high", high).apply()
        }
        current = Piece(nextType, shapes[nextType].map { it.copyOf() }.toTypedArray())
        nextType = Random.nextInt(7)
        if (!valid(current)) {
            gameOver = true
            running = false
        }
    }

    private fun restart() {
        for (r in 0 until rows) board[r].fill(0)
        score = 0
        lines = 0
        current = piece()
        nextType = Random.nextInt(7)
        gameOver = false
        running = true
        lifecyclePaused = false
        lastDrop = System.currentTimeMillis()
        invalidate()
    }

    fun pauseForLifecycle() {
        lifecyclePaused = true
        downHeld = false
        draggingSpeed = false
        lastDrop = System.currentTimeMillis()
        invalidate()
    }

    fun resumeForLifecycle() {
        lifecyclePaused = false
        lastDrop = System.currentTimeMillis()
        invalidate()
    }

    private fun text(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
                     align: Paint.Align = Paint.Align.LEFT) {
        paint.color = gray
        paint.style = Paint.Style.FILL
        paint.textAlign = align
        paint.textSize = size
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        canvas.drawText(value, x, y, paint)
    }

    private fun button(canvas: Canvas, rect: RectF, label: String, size: Float) {
        paint.color = black
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(rect, 8f, 8f, paint)
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        canvas.drawRoundRect(rect, 8f, 8f, paint)
        paint.style = Paint.Style.FILL
        text(canvas, label, rect.centerX(), rect.centerY() + size * .34f, size, Paint.Align.CENTER)
    }

    private fun setSpeedFromTouch(x: Float) {
        val ratio = ((x - speedRect.left) / speedRect.width()).coerceIn(0f, 1f)
        speed = (1 + (ratio * 9f).toInt()).coerceIn(1, 10)
        context.getSharedPreferences("game", Context.MODE_PRIVATE).edit().putInt("speed", speed).apply()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(black)
        val w = width.toFloat()
        val h = height.toFloat()
        val ratio = if (h == 0f) 0f else w / h
        val coverLayout = ratio in 0.78f..1.22f
        if (coverLayout) drawCoverLayout(canvas, w, h) else drawHandheldLayout(canvas, w, h)
    }

    // Near-square cover screens use a dedicated center-board / side-controls layout.
    private fun drawCoverLayout(canvas: Canvas, w: Float, h: Float) {
        val unit = minOf(w, h)
        val titleSize = (unit * .045f).coerceIn(14f, 23f)
        text(canvas, "经典方块", w / 2f, h * .055f, titleSize, Paint.Align.CENTER)
        val statSize = (unit * .027f).coerceIn(9f, 14f)
        text(canvas, "分数  $score", w * .25f, h * .105f, statSize, Paint.Align.CENTER)
        text(canvas, "最高  $high", w * .50f, h * .105f, statSize, Paint.Align.CENTER)
        text(canvas, "消行  $lines", w * .75f, h * .105f, statSize, Paint.Align.CENTER)

        val boardAreaW = w * .39f
        val boardAreaH = h * .70f
        cell = minOf(boardAreaW / cols, boardAreaH / rows)
        boardWidth = cell * cols
        boardHeight = cell * rows
        boardLeft = (w - boardWidth) / 2f
        boardTop = h * .145f

        drawBoard(canvas)

        val sideButtonW = w * .19f
        val sideButtonH = (h * .075f).coerceIn(34f, 58f)
        val leftX = w * .025f
        val rightX = w - w * .025f - sideButtonW
        val centerY = boardTop + boardHeight * .48f
        val gap = h * .035f

        leftRect = RectF(leftX, centerY - sideButtonH - gap / 2f,
            leftX + sideButtonW, centerY - gap / 2f)
        rightRect = RectF(leftX, centerY + gap / 2f,
            leftX + sideButtonW, centerY + sideButtonH + gap / 2f)
        pauseRect = RectF(leftX, centerY + sideButtonH + gap * 1.5f,
            leftX + sideButtonW, centerY + sideButtonH * 2f + gap * 1.5f)

        rotateRect = RectF(rightX, centerY - sideButtonH - gap / 2f,
            rightX + sideButtonW, centerY - gap / 2f)
        downRect = RectF(rightX, centerY + gap / 2f,
            rightX + sideButtonW, centerY + sideButtonH + gap / 2f)
        restartRect = RectF(rightX, centerY + sideButtonH + gap * 1.5f,
            rightX + sideButtonW, centerY + sideButtonH * 2f + gap * 1.5f)

        val buttonSize = (unit * .036f).coerceIn(13f, 20f)
        button(canvas, leftRect, "◀", buttonSize)
        button(canvas, rightRect, "▶", buttonSize)
        button(canvas, pauseRect, if (gameOver) "结束" else if (running) "暂停" else "继续", buttonSize * .72f)
        button(canvas, rotateRect, "旋转", buttonSize * .72f)
        button(canvas, downRect, "▼", buttonSize)
        button(canvas, restartRect, "重开", buttonSize * .72f)

        val speedY = h * .925f
        text(canvas, "速度", w * .08f, speedY + buttonSize * .25f, buttonSize * .7f)
        speedRect = RectF(w * .25f, speedY - buttonSize * .12f,
            w * .82f, speedY + buttonSize * .18f)
        drawSpeedSlider(canvas, speedRect, buttonSize)
        text(canvas, "$speed/10", w * .94f, speedY + buttonSize * .25f,
            buttonSize * .68f, Paint.Align.RIGHT)

        if (!running || lifecyclePaused || gameOver) {
            paint.color = Color.rgb(35, 35, 35)
            paint.style = Paint.Style.FILL
            val overlay = RectF(boardLeft + 3, boardTop + boardHeight * .40f,
                boardLeft + boardWidth - 3, boardTop + boardHeight * .60f)
            canvas.drawRoundRect(overlay, 7f, 7f, paint)
            text(canvas, if (gameOver) "游戏结束" else "已暂停",
                overlay.centerX(), overlay.centerY(), titleSize * .8f, Paint.Align.CENTER)
        }
    }

    // Tall inner screens retain the classic handheld-console presentation.
    private fun drawHandheldLayout(canvas: Canvas, w: Float, h: Float) {
        val titleSize = (minOf(w, h) * .055f).coerceIn(15f, 34f)
        text(canvas, "经典方块", w / 2f, h * .075f, titleSize, Paint.Align.CENTER)
        val boardAreaHeight = h * .59f
        val boardAreaWidth = w * .68f
        cell = minOf(boardAreaWidth / cols, boardAreaHeight / rows)
        boardWidth = cell * cols
        boardHeight = cell * rows
        boardLeft = w * .045f
        boardTop = h * .135f
        drawBoard(canvas)

        val sideX = boardLeft + boardWidth + w * .035f
        val sideSize = (minOf(w, h) * .032f).coerceIn(10f, 20f)
        text(canvas, "下一个", sideX, boardTop + sideSize, sideSize)
        shapes[nextType].forEach {
            drawMini(canvas, sideX + it[0] * cell * .20f,
                boardTop + sideSize * 1.7f + it[1] * cell * .20f, cell * .17f)
        }
        val statsY = boardTop + cell * 3.0f
        text(canvas, "分数", sideX, statsY, sideSize)
        text(canvas, score.toString(), sideX, statsY + sideSize * 1.35f, sideSize * 1.15f)
        text(canvas, "最高分", sideX, statsY + sideSize * 2.8f, sideSize)
        text(canvas, high.toString(), sideX, statsY + sideSize * 4.15f, sideSize * 1.15f)
        text(canvas, "消行", sideX, statsY + sideSize * 5.6f, sideSize)
        text(canvas, lines.toString(), sideX, statsY + sideSize * 6.95f, sideSize * 1.15f)

        controlTop = maxOf(boardTop + boardHeight + h * .025f, h * .72f)
        controlHeight = (minOf(h * .068f, w * .13f)).coerceAtLeast(28f)
        val gap = w * .025f
        val bw = (w - gap * 5f) / 4f
        leftRect = RectF(gap, controlTop, gap + bw, controlTop + controlHeight)
        rotateRect = RectF(gap * 2f + bw, controlTop, gap * 2f + bw * 2f, controlTop + controlHeight)
        rightRect = RectF(gap * 3f + bw * 2f, controlTop, gap * 3f + bw * 3f, controlTop + controlHeight)
        downRect = RectF(gap * 4f + bw * 3f, controlTop, gap * 4f + bw * 4f, controlTop + controlHeight)
        val btnSize = (minOf(w, h) * .052f).coerceIn(16f, 27f)
        button(canvas, leftRect, "◀", btnSize)
        button(canvas, rotateRect, "旋转", btnSize * .72f)
        button(canvas, rightRect, "▶", btnSize)
        button(canvas, downRect, "▼", btnSize)

        val bottom = controlTop + controlHeight + h * .018f
        pauseRect = RectF(w * .10f, bottom, w * .46f, bottom + controlHeight * .82f)
        restartRect = RectF(w * .54f, bottom, w * .90f, bottom + controlHeight * .82f)
        button(canvas, pauseRect, if (gameOver) "结束" else if (running) "暂停" else "继续", btnSize * .72f)
        button(canvas, restartRect, "重新开始", btnSize * .72f)

        val sliderY = bottom + controlHeight * .82f + h * .045f
        text(canvas, "速度", w * .10f, sliderY + btnSize * .25f, btnSize * .68f)
        speedRect = RectF(w * .27f, sliderY - btnSize * .12f, w * .82f, sliderY + btnSize * .18f)
        drawSpeedSlider(canvas, speedRect, btnSize)
        text(canvas, "$speed/10", w * .90f, sliderY + btnSize * .25f, btnSize * .65f, Paint.Align.RIGHT)

        if (!running || lifecyclePaused || gameOver) {
            paint.color = Color.rgb(35, 35, 35)
            paint.style = Paint.Style.FILL
            val overlay = RectF(boardLeft + 4, boardTop + boardHeight * .38f,
                boardLeft + boardWidth - 4, boardTop + boardHeight * .62f)
            canvas.drawRoundRect(overlay, 8f, 8f, paint)
            text(canvas, if (gameOver) "游戏结束" else "已暂停",
                overlay.centerX(), overlay.centerY(), titleSize * .85f, Paint.Align.CENTER)
        }
    }

    private fun drawBoard(canvas: Canvas) {
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        canvas.drawRect(boardLeft, boardTop, boardLeft + boardWidth, boardTop + boardHeight, paint)
        paint.strokeWidth = .55f
        for (c in 1 until cols) canvas.drawLine(boardLeft + c * cell, boardTop, boardLeft + c * cell, boardTop + boardHeight, paint)
        for (r in 1 until rows) canvas.drawLine(boardLeft, boardTop + r * cell, boardLeft + boardWidth, boardTop + r * cell, paint)
        paint.style = Paint.Style.FILL
        for (r in 0 until rows) for (c in 0 until cols) if (board[r][c] != 0) drawBlock(canvas, c, r)
        current.cells.forEach { drawBlock(canvas, current.x + it[0], current.y + it[1]) }
    }

    private fun drawSpeedSlider(canvas: Canvas, rect: RectF, buttonSize: Float) {
        paint.color = dim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        canvas.drawLine(rect.left, rect.centerY(), rect.right, rect.centerY(), paint)
        paint.color = gray
        paint.style = Paint.Style.FILL
        val knobX = rect.left + rect.width() * (speed - 1) / 9f
        canvas.drawCircle(knobX, rect.centerY(), buttonSize * .34f, paint)
    }

    private fun drawBlock(canvas: Canvas, x: Int, y: Int) {
        if (y < 0) return
        val l = boardLeft + x * cell
        val t = boardTop + y * cell
        paint.color = gray
        paint.style = Paint.Style.FILL
        canvas.drawRect(l + 1, t + 1, l + cell - 1, t + cell - 1, paint)
    }

    private fun drawMini(canvas: Canvas, x: Float, y: Float, size: Float) {
        paint.color = gray
        paint.style = Paint.Style.FILL
        canvas.drawRect(x, y, x + size, y + size, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x
                touchStartY = event.y
                lastMoveAt = 0L
                if (speedRect.contains(event.x, event.y)) {
                    draggingSpeed = true
                    setSpeedFromTouch(event.x)
                } else if (leftRect.contains(event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) { move(-1, 0); invalidate() }
                } else if (rightRect.contains(event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) { move(1, 0); invalidate() }
                } else if (rotateRect.contains(event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) { rotate(); invalidate() }
                } else if (downRect.contains(event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) {
                        downHeld = true
                        if (!move(0, 1)) lockPiece()
                        invalidate()
                    }
                } else if (pauseRect.contains(event.x, event.y)) {
                    if (!gameOver && !lifecyclePaused) {
                        running = !running
                        lastDrop = System.currentTimeMillis()
                        invalidate()
                    }
                } else if (restartRect.contains(event.x, event.y)) restart()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (draggingSpeed) {
                    setSpeedFromTouch(event.x)
                    return true
                }
                if (downHeld) return true
                if (!running || lifecyclePaused || gameOver) return true
                val dx = event.x - touchStartX
                val dy = event.y - touchStartY
                val now = System.currentTimeMillis()
                if (abs(dx) > cell * .75f && now - lastMoveAt > 90L) {
                    move(if (dx > 0) 1 else -1, 0)
                    touchStartX = event.x
                    lastMoveAt = now
                    invalidate()
                } else if (dy > cell * .85f && now - lastMoveAt > 90L) {
                    if (!move(0, 1)) lockPiece()
                    touchStartY = event.y
                    lastMoveAt = now
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (downHeld) {
                    downHeld = false
                    lastDrop = System.currentTimeMillis()
                }
                draggingSpeed = false
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
