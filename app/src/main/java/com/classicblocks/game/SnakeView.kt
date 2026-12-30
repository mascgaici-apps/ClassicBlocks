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

class SnakeView(context: Context, private val onHome: () -> Unit) : View(context) {
    private data class Cell(val x: Int, val y: Int)
    private enum class Dir { UP, DOWN, LEFT, RIGHT }
    private enum class Control { BOARD, UP, DOWN, LEFT, RIGHT }

    private val cols = 20
    private val rows = 20
    private val snake = ArrayList<Cell>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())
    private val prefs = context.getSharedPreferences("snake_game", Context.MODE_PRIVATE)
    private var direction = Dir.RIGHT
    private var queued = Dir.RIGHT
    private var food = Cell(13, 10)
    private var score = 0
    private var high = prefs.getInt("high", 0)
    private var speed = prefs.getInt("speed", 5).coerceIn(1, 10)
    private var running = true
    private var lifecyclePaused = false
    private var gameOver = false
    private var board = RectF()
    private var cell = 0f
    private var up = RectF()
    private var down = RectF()
    private var left = RectF()
    private var right = RectF()
    private var pause = RectF()
    private var restart = RectF()
    private var home = RectF()
    private var settings = RectF()
    private var finishLayout = RectF()
    private var resetLayout = RectF()
    private var editingLayout = false
    private var dragging: Control? = null
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f
    private var touchX = 0f
    private var touchY = 0f
    private var layoutProfile = "port"
    private var resizing: Control? = null
    private var pinchStartDistance = 0f
    private var pinchStartScale = 1f

    private val tick = object : Runnable {
        override fun run() {
            if (running && !lifecyclePaused && !gameOver && !editingLayout) {
                step()
                invalidate()
            }
            handler.postDelayed(this, interval())
        }
    }

    init {
        resetGame()
        handler.postDelayed(tick, interval())
    }

    private fun interval() = (330L - speed * 24L).coerceAtLeast(85L)

    fun pauseForLifecycle() {
        lifecyclePaused = true
        invalidate()
    }

    fun resumeForLifecycle() {
        lifecyclePaused = false
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, interval())
        invalidate()
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    private fun resetGame() {
        snake.clear()
        for (i in 0..4) snake.add(Cell(9 - i, 10))
        direction = Dir.RIGHT
        queued = Dir.RIGHT
        score = 0
        gameOver = false
        running = true
        spawnFood()
        invalidate()
    }

    private fun spawnFood() {
        var candidate: Cell
        do {
            candidate = Cell(Random.nextInt(cols), Random.nextInt(rows))
        } while (snake.contains(candidate))
        food = candidate
    }

    private fun setDirection(d: Dir) {
        val opposite = (queued == Dir.UP && d == Dir.DOWN) ||
            (queued == Dir.DOWN && d == Dir.UP) ||
            (queued == Dir.LEFT && d == Dir.RIGHT) ||
            (queued == Dir.RIGHT && d == Dir.LEFT)
        if (!opposite) queued = d
    }

    private fun step() {
        direction = queued
        val head = snake.first()
        val next = when (direction) {
            Dir.UP -> Cell(head.x, head.y - 1)
            Dir.DOWN -> Cell(head.x, head.y + 1)
            Dir.LEFT -> Cell(head.x - 1, head.y)
            Dir.RIGHT -> Cell(head.x + 1, head.y)
        }
        val eating = next == food
        val body = if (eating) snake else snake.dropLast(1)
        if (next.x !in 0 until cols || next.y !in 0 until rows || body.contains(next)) {
            gameOver = true
            running = false
            return
        }
        snake.add(0, next)
        if (eating) {
            score += 10
            if (score > high) {
                high = score
                prefs.edit().putInt("high", high).apply()
            }
            spawnFood()
        } else {
            snake.removeAt(snake.lastIndex)
        }
    }

    private fun drawButton(c: Canvas, r: RectF, label: String, active: Boolean = true) {
        paint.style = Paint.Style.FILL
        paint.color = if (active) Color.rgb(18, 18, 18) else Color.rgb(8, 8, 8)
        c.drawRoundRect(r, 9f, 9f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = if (active) Color.rgb(190, 190, 190) else Color.DKGRAY
        c.drawRoundRect(r, 9f, 9f, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (active) Color.rgb(220, 220, 220) else Color.GRAY
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textSize = r.height() * .42f
        c.drawText(label, r.centerX(), r.centerY() + paint.textSize * .34f, paint)
    }

    private fun controlRect(control: Control): RectF = when (control) {
        Control.BOARD -> board
        Control.UP -> up
        Control.DOWN -> down
        Control.LEFT -> left
        Control.RIGHT -> right
    }

    private fun setControlRect(control: Control, rect: RectF) {
        when (control) {
            Control.BOARD -> board = rect
            Control.UP -> up = rect
            Control.DOWN -> down = rect
            Control.LEFT -> left = rect
            Control.RIGHT -> right = rect
        }
    }

    private fun applySavedControlPosition(control: Control) {
        if (editingLayout && dragging == control) return
        val key = if (control == Control.BOARD) "${layoutProfile}_board" else "${layoutProfile}_${control.name.lowercase()}"
        val nx = prefs.getFloat("${key}_x", -1f)
        val ny = prefs.getFloat("${key}_y", -1f)
        val rect = controlRect(control)
        if (control != Control.BOARD) {
            val scale = prefs.getFloat("${key}_scale",1f).coerceIn(.65f,1.55f)
            val cx0=rect.centerX(); val cy0=rect.centerY()
            rect.set(cx0-rect.width()*scale/2f,cy0-rect.height()*scale/2f,cx0+rect.width()*scale/2f,cy0+rect.height()*scale/2f)
        }
        if (nx >= 0f && ny >= 0f) {
            val cx = nx * width
            val cy = ny * height
            val halfW = rect.width() / 2f
            val halfH = rect.height() / 2f
            rect.offsetTo(
                (cx - halfW).coerceIn(0f, (width - rect.width()).coerceAtLeast(0f)),
                (cy - halfH).coerceIn(0f, (height - rect.height()).coerceAtLeast(0f))
            )
        }
        setControlRect(control, rect)
    }

    private fun saveControlPosition(control: Control) {
        val rect = controlRect(control)
        val key = "${layoutProfile}_${control.name.lowercase()}"
        prefs.edit()
            .putFloat("${key}_x", rect.centerX() / width.coerceAtLeast(1))
            .putFloat("${key}_y", rect.centerY() / height.coerceAtLeast(1))
            .apply()
    }

    private fun restoreControlPositions() {
        val prefix = "${layoutProfile}_"
        prefs.edit().remove("${prefix}board_x").remove("${prefix}board_y").remove("${prefix}board_scale")
            .remove("${prefix}up_scale").remove("${prefix}down_scale").remove("${prefix}left_scale").remove("${prefix}right_scale")
            .remove("${prefix}up_x").remove("${prefix}up_y")
            .remove("${prefix}down_x").remove("${prefix}down_y")
            .remove("${prefix}left_x").remove("${prefix}left_y")
            .remove("${prefix}right_x").remove("${prefix}right_y").apply()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        c.drawColor(Color.BLACK)
        val w = width.toFloat()
        val h = height.toFloat()
        val landscape = w > h * 1.18f
        val cover = w / h.coerceAtLeast(1f) in .78f..1.22f
        val sideBySide = landscape || cover
        layoutProfile = when { cover -> "cover"; landscape -> "land"; else -> "port" }

        paint.color = Color.rgb(190, 190, 190)
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        paint.textSize = (minOf(w, h) * .055f).coerceIn(18f, 30f)
        c.drawText("贪 食 蛇", w / 2, minOf(h * .075f, 38f * resources.displayMetrics.density), paint)

        val boardScale = prefs.getFloat("${layoutProfile}_board_scale",1f).coerceIn(.68f,1.35f)
        val side = (if (sideBySide) minOf(h * .70f, w * .52f) else minOf(w * .88f, h * .55f)) * boardScale
        val top = if (sideBySide) h * .13f else h * .105f
        val l = if (sideBySide) w * .06f else (w - side) / 2f
        board = RectF(l, top, l + side, top + side)
        applySavedControlPosition(Control.BOARD)
        cell = side / cols

        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        c.drawRect(board, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(.7f, cell * .025f)
        paint.color = Color.rgb(105, 105, 105)
        c.drawRect(board, paint)
        paint.strokeWidth = maxOf(.4f, cell * .012f)
        for (i in 1 until cols) {
            val x = board.left + i * cell
            c.drawLine(x, board.top, x, board.bottom, paint)
        }
        for (i in 1 until rows) {
            val y = board.top + i * cell
            c.drawLine(board.left, y, board.right, y, paint)
        }

        paint.style = Paint.Style.FILL
        val foodRect = RectF(
            board.left + food.x * cell + cell * .18f,
            board.top + food.y * cell + cell * .18f,
            board.left + (food.x + 1) * cell - cell * .18f,
            board.top + (food.y + 1) * cell - cell * .18f
        )
        paint.color = Color.rgb(205, 205, 205)
        c.drawRoundRect(foodRect, cell * .22f, cell * .22f, paint)
        paint.color = Color.WHITE
        c.drawCircle(foodRect.centerX(), foodRect.centerY(), cell * .09f, paint)

        snake.forEachIndexed { i, s ->
            val inset = cell * .10f
            val r = RectF(
                board.left + s.x * cell + inset,
                board.top + s.y * cell + inset,
                board.left + (s.x + 1) * cell - inset,
                board.top + (s.y + 1) * cell - inset
            )
            paint.color = if (i == 0) Color.rgb(225, 225, 225) else Color.rgb(135, 135, 135)
            c.drawRoundRect(r, cell * .16f, cell * .16f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = maxOf(1f, cell * .035f)
            paint.color = Color.rgb(35, 35, 35)
            c.drawRoundRect(r, cell * .16f, cell * .16f, paint)
            paint.style = Paint.Style.FILL
            if (i == 0) {
                paint.color = Color.BLACK
                val eye = cell * .07f
                when (direction) {
                    Dir.UP -> {
                        c.drawCircle(r.centerX() - cell * .17f, r.centerY() - cell * .12f, eye, paint)
                        c.drawCircle(r.centerX() + cell * .17f, r.centerY() - cell * .12f, eye, paint)
                    }
                    Dir.DOWN -> {
                        c.drawCircle(r.centerX() - cell * .17f, r.centerY() + cell * .12f, eye, paint)
                        c.drawCircle(r.centerX() + cell * .17f, r.centerY() + cell * .12f, eye, paint)
                    }
                    Dir.LEFT -> {
                        c.drawCircle(r.centerX() - cell * .12f, r.centerY() - cell * .17f, eye, paint)
                        c.drawCircle(r.centerX() - cell * .12f, r.centerY() + cell * .17f, eye, paint)
                    }
                    Dir.RIGHT -> {
                        c.drawCircle(r.centerX() + cell * .12f, r.centerY() - cell * .17f, eye, paint)
                        c.drawCircle(r.centerX() + cell * .12f, r.centerY() + cell * .17f, eye, paint)
                    }
                }
            }
        }

        paint.color = Color.rgb(190, 190, 190)
        paint.textSize = (minOf(w, h) * .029f).coerceIn(11f, 17f)
        paint.typeface = android.graphics.Typeface.DEFAULT
        val infoY = board.bottom + cell * .75f
        c.drawText("得分 $score    最高 $high    速度 $speed", if (sideBySide) board.centerX() else w / 2, infoY.coerceAtMost(h * .91f), paint)

        if (sideBySide) {
            val cx = w * .79f
            val cy = h * .51f
            val bw = minOf(w * .13f, h * .20f)
            val bh = bw * .78f
            val gap = bh * .12f
            up = RectF(cx - bw / 2, cy - bh - gap, cx + bw / 2, cy - gap)
            down = RectF(cx - bw / 2, cy + gap, cx + bw / 2, cy + bh + gap)
            left = RectF(cx - bw * 1.55f, cy - bh / 2, cx - bw * .55f, cy + bh / 2)
            right = RectF(cx + bw * .55f, cy - bh / 2, cx + bw * 1.55f, cy + bh / 2)
            val aw = minOf(w * .17f, h * .24f)
            val ay = h * .84f
            pause = RectF(w * .66f, ay - aw * .32f, w * .66f + aw, ay + aw * .32f)
            restart = RectF(w * .66f + aw + 8f, ay - aw * .32f, w * .66f + 2 * aw + 8f, ay + aw * .32f)
            home = RectF(w * .66f + 2 * aw + 16f, ay - aw * .32f, minOf(w * .98f, w * .66f + 3 * aw + 16f), ay + aw * .32f)
        } else {
            val cy = board.bottom + cell * 2.55f
            val cx = w / 2
            val bw = minOf(w * .17f, cell * 2.65f)
            val bh = bw * .76f
            val gap = cell * .12f
            up = RectF(cx - bw / 2, cy - bh - gap, cx + bw / 2, cy - gap)
            down = RectF(cx - bw / 2, cy + gap, cx + bw / 2, cy + bh + gap)
            left = RectF(cx - bw * 1.55f, cy - bh / 2, cx - bw * .55f, cy + bh / 2)
            right = RectF(cx + bw * .55f, cy - bh / 2, cx + bw * 1.55f, cy + bh / 2)
            val y = minOf(h * .94f, cy + bh + cell * .55f)
            val aw = w * .25f
            pause = RectF(w * .08f, y - bh * .38f, w * .08f + aw, y + bh * .38f)
            restart = RectF(w * .375f, y - bh * .38f, w * .375f + aw, y + bh * .38f)
            home = RectF(w * .67f, y - bh * .38f, w * .67f + aw, y + bh * .38f)
        }

        applySavedControlPosition(Control.UP)
        applySavedControlPosition(Control.DOWN)
        applySavedControlPosition(Control.LEFT)
        applySavedControlPosition(Control.RIGHT)

        drawButton(c, up, "▲")
        drawButton(c, down, "▼")
        drawButton(c, left, "◀")
        drawButton(c, right, "▶")
        drawButton(c, pause, if (running) "暂停" else "继续")
        drawButton(c, restart, "重开")
        drawButton(c, home, "返回")

        settings = if (landscape) {
            RectF(w * .84f, h * .055f, w * .98f, h * .12f)
        } else {
            RectF(w * .78f, h * .025f, w * .98f, h * .085f)
        }
        drawButton(c, settings, "设置")

        if (editingLayout) {
            finishLayout = RectF(w * .58f, h * .025f, w * .78f, h * .09f)
            resetLayout = RectF(w * .80f, h * .025f, w * .99f, h * .09f)
            drawButton(c, finishLayout, "完成")
            drawButton(c, resetLayout, "恢复默认")
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = Color.YELLOW
            listOf(up, down, left, right).forEach { c.drawRoundRect(it, 9f, 9f, paint) }
            paint.style = Paint.Style.FILL
            paint.color = Color.YELLOW
            paint.textSize = (minOf(w, h) * .032f).coerceIn(12f, 18f)
            c.drawText("拖动棋盘或方向键；双指捏合调整大小", w / 2, h * .115f, paint)
        }

        if (!running || gameOver || lifecyclePaused) {
            val overlay = RectF(board.left + cell, board.centerY() - cell * 1.05f, board.right - cell, board.centerY() + cell * 1.05f)
            paint.color = Color.argb(220, 0, 0, 0)
            c.drawRoundRect(overlay, 10f, 10f, paint)
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = (cell * 1.15f).coerceIn(18f, 30f)
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            c.drawText(when {
                gameOver -> "游戏结束"
                lifecyclePaused -> "已暂停"
                else -> "暂停中"
            }, overlay.centerX(), overlay.centerY() + paint.textSize * .35f, paint)
        }
    }

    private fun hit(r: RectF, x: Float, y: Float) = r.contains(x, y)

    private fun controlAt(x: Float, y: Float): Control? = when {
        hit(up, x, y) -> Control.UP
        hit(down, x, y) -> Control.DOWN
        hit(left, x, y) -> Control.LEFT
        hit(right, x, y) -> Control.RIGHT
        else -> null
    }

    private fun moveControl(control: Control, x: Float, y: Float) {
        val rect = controlRect(control)
        val nx = (x - dragOffsetX - rect.width() / 2f).coerceIn(0f, (width - rect.width()).coerceAtLeast(0f))
        val ny = (y - dragOffsetY - rect.height() / 2f).coerceIn(0f, (height - rect.height()).coerceAtLeast(0f))
        rect.offsetTo(nx, ny)
        saveControlPosition(control)
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchX = e.x
                touchY = e.y
                if (editingLayout) {
                    dragging = if (board.contains(e.x,e.y)) Control.BOARD else controlAt(e.x, e.y)
                    dragging?.let {
                        val r = controlRect(it)
                        dragOffsetX = e.x - r.centerX()
                        dragOffsetY = e.y - r.centerY()
                    }
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val target = dragging
                if (editingLayout && target != null && e.pointerCount >= 2) {
                    val dx=e.getX(0)-e.getX(1); val dy=e.getY(0)-e.getY(1)
                    pinchStartDistance=kotlin.math.sqrt(dx*dx+dy*dy).coerceAtLeast(1f)
                    val key=if(target==Control.BOARD) "${layoutProfile}_board_scale" else "${layoutProfile}_${target.name.lowercase()}_scale"
                    pinchStartScale=prefs.getFloat(key,1f)
                    resizing=target; dragging=null
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (editingLayout && resizing != null && e.pointerCount >= 2) {
                    val dx=e.getX(0)-e.getX(1); val dy=e.getY(0)-e.getY(1)
                    val scale=(pinchStartScale*kotlin.math.sqrt(dx*dx+dy*dy)/pinchStartDistance).coerceIn(.65f,1.55f)
                    val target=resizing!!
                    val key=if(target==Control.BOARD) "${layoutProfile}_board_scale" else "${layoutProfile}_${target.name.lowercase()}_scale"
                    prefs.edit().putFloat(key,scale).apply()
                    invalidate()
                } else dragging?.let { moveControl(it, e.x, e.y) }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (editingLayout) {
                    val moving = dragging
                    if (moving != null) {
                        moveControl(moving, e.x, e.y)
                        saveControlPosition(moving)
                    } else if (hit(finishLayout, e.x, e.y)) {
                        editingLayout = false
                    } else if (hit(resetLayout, e.x, e.y)) {
                        restoreControlPositions()
                    } else if (hit(settings, e.x, e.y)) {
                        editingLayout = false
                    } else if (hit(up, e.x, e.y)) {
                        // Keep the edit surface predictable: controls are moved by dragging.
                    }
                    dragging = null
                    resizing = null
                    invalidate()
                    return true
                }

                when {
                    hit(home, e.x, e.y) -> {
                        handler.removeCallbacks(tick)
                        onHome()
                    }
                    hit(restart, e.x, e.y) -> resetGame()
                    hit(pause, e.x, e.y) -> {
                        if (!gameOver) {
                            running = !running
                            invalidate()
                        }
                    }
                    hit(settings, e.x, e.y) -> {
                        editingLayout = true
                        running = false
                    }
                    hit(up, e.x, e.y) -> setDirection(Dir.UP)
                    hit(down, e.x, e.y) -> setDirection(Dir.DOWN)
                    hit(left, e.x, e.y) -> setDirection(Dir.LEFT)
                    hit(right, e.x, e.y) -> setDirection(Dir.RIGHT)
                    else -> {
                        // Swipe steering is accepted anywhere, including directly on the board.
                        val dx = e.x - touchX
                        val dy = e.y - touchY
                        val threshold = maxOf(cell * .22f, 12f * resources.displayMetrics.density)
                        if (maxOf(abs(dx), abs(dy)) > threshold) {
                            if (abs(dx) > abs(dy)) setDirection(if (dx > 0) Dir.RIGHT else Dir.LEFT)
                            else setDirection(if (dy > 0) Dir.DOWN else Dir.UP)
                        }
                    }
                }
                invalidate()
                performClick()
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> { resizing = null; return true }
            MotionEvent.ACTION_CANCEL -> {
                dragging = null
                resizing = null
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
