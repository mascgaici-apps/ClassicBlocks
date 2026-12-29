package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.random.Random

class SudokuView(context: Context, private val onHome: () -> Unit) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fg = Color.rgb(205, 205, 205)
    private val muted = Color.rgb(125, 125, 125)
    private val dark = Color.rgb(18, 18, 18)
    private val grid = Array(9) { IntArray(9) }
    private val solution = Array(9) { IntArray(9) }
    private val given = Array(9) { BooleanArray(9) }
    private val notes = Array(9) { Array(9) { linkedSetOf<Int>() } }
    private var selectedRow = 4
    private var selectedCol = 4
    private var selectedNumber = 0
    private var noteMode = false
    private var difficulty = 1
    private var mistakes = 0
    private var completed = false
    private var showDifficulty = false
    private var board = RectF()
    private var cell = 0f
    private var numberKeys = Array(9) { RectF() }
    private var noteButton = RectF()
    private var eraseButton = RectF()
    private var hintButton = RectF()
    private var newButton = RectF()
    private var homeButton = RectF()
    private var settingsButton = RectF()
    private var difficultyButtons = Array(3) { RectF() }
    private var closeButton = RectF()
    private var landscape = false

    init { newGame() }

    private fun newGame() {
        val full = Array(9) { IntArray(9) }
        fillGrid(full)
        for (r in 0..8) for (c in 0..8) solution[r][c] = full[r][c]
        for (r in 0..8) for (c in 0..8) {
            grid[r][c] = solution[r][c]
            given[r][c] = true
            notes[r][c].clear()
        }
        val removals = when (difficulty) { 0 -> 34; 1 -> 44; else -> 51 }
        val positions = (0 until 81).shuffled()
        var removed = 0
        for (pos in positions) {
            if (removed >= removals) break
            val r = pos / 9; val c = pos % 9
            val old = grid[r][c]
            grid[r][c] = 0
            if (countSolutions(grid, 2) == 1) {
                given[r][c] = false
                removed++
            } else grid[r][c] = old
        }
        selectedRow = 4; selectedCol = 4; selectedNumber = 0
        noteMode = false; mistakes = 0; completed = false
        invalidate()
    }

    private fun fillGrid(a: Array<IntArray>): Boolean {
        var br = -1; var bc = -1; var candidates: List<Int> = emptyList()
        for (r in 0..8) for (c in 0..8) if (a[r][c] == 0) {
            val opts = (1..9).filter { valid(a, r, c, it) }
            if (opts.isEmpty()) return false
            if (br == -1 || opts.size < candidates.size) { br = r; bc = c; candidates = opts }
        }
        if (br == -1) return true
        for (v in candidates.shuffled()) {
            a[br][bc] = v
            if (fillGrid(a)) return true
            a[br][bc] = 0
        }
        return false
    }

    private fun valid(a: Array<IntArray>, r: Int, c: Int, v: Int): Boolean {
        for (i in 0..8) if (a[r][i] == v || a[i][c] == v) return false
        val sr = r / 3 * 3; val sc = c / 3 * 3
        for (y in sr until sr + 3) for (x in sc until sc + 3) if (a[y][x] == v) return false
        return true
    }

    private fun countSolutions(a: Array<IntArray>, limit: Int): Int {
        var br = -1; var bc = -1; var candidates: List<Int> = emptyList()
        for (r in 0..8) for (c in 0..8) if (a[r][c] == 0) {
            val opts = (1..9).filter { valid(a, r, c, it) }
            if (opts.isEmpty()) return 0
            if (br == -1 || opts.size < candidates.size) { br = r; bc = c; candidates = opts }
        }
        if (br == -1) return 1
        var count = 0
        for (v in candidates) {
            a[br][bc] = v
            count += countSolutions(a, limit - count)
            a[br][bc] = 0
            if (count >= limit) return count
        }
        return count
    }

    private fun conflicts(r: Int, c: Int): Boolean {
        val v = grid[r][c]
        if (v == 0) return false
        for (i in 0..8) if (i != c && grid[r][i] == v) return true
        for (i in 0..8) if (i != r && grid[i][c] == v) return true
        val sr = r / 3 * 3; val sc = c / 3 * 3
        for (y in sr until sr + 3) for (x in sc until sc + 3)
            if ((y != r || x != c) && grid[y][x] == v) return true
        return false
    }

    private fun enterNumber(v: Int) {
        if (completed || given[selectedRow][selectedCol]) return
        if (noteMode) {
            val set = notes[selectedRow][selectedCol]
            if (!set.add(v)) set.remove(v)
        } else {
            grid[selectedRow][selectedCol] = v
            notes[selectedRow][selectedCol].clear()
            if (v != solution[selectedRow][selectedCol]) mistakes++
            if (isSolved()) completed = true
        }
        selectedNumber = v
        invalidate()
    }

    private fun isSolved(): Boolean {
        for (r in 0..8) for (c in 0..8) if (grid[r][c] != solution[r][c]) return false
        return true
    }

    private fun button(c: Canvas, r: RectF, label: String, selected: Boolean = false) {
        p.style = Paint.Style.FILL
        p.color = if (selected) Color.rgb(65, 65, 65) else dark
        c.drawRoundRect(r, 8f, 8f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = if (selected) 3f else 1.5f
        p.color = fg
        c.drawRoundRect(r, 8f, 8f, p)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        p.textSize = (r.height() * .39f).coerceIn(12f, 28f)
        c.drawText(label, r.centerX(), r.centerY() + p.textSize * .34f, p)
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c); c.drawColor(Color.BLACK)
        val w = width.toFloat(); val h = height.toFloat(); val u = minOf(w, h)
        landscape = w > h * 1.18f
        p.color = fg; p.textAlign = Paint.Align.CENTER
        p.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        p.textSize = (u * .055f).coerceIn(18f, 30f)
        c.drawText("数 独", w / 2, h * .065f, p)

        val side = if (landscape) minOf(h * .75f, w * .54f) else minOf(w * .92f, h * .49f)
        val top = if (landscape) h * .13f else h * .12f
        val left = if (landscape) w * .055f else (w - side) / 2f
        board = RectF(left, top, left + side, top + side)
        cell = side / 9f
        drawBoard(c)
        p.color = muted; p.typeface = android.graphics.Typeface.DEFAULT
        p.textSize = (u * .026f).coerceIn(10f, 15f)
        val status = if (completed) "恭喜完成！" else "难度：${listOf("简单", "普通", "困难")[difficulty]}    错误：$mistakes"
        c.drawText(status, if (landscape) board.centerX() else w / 2,
            if (landscape) board.bottom + u * .04f else board.bottom + u * .035f, p)
        drawControls(c, w, h, u)
        if (showDifficulty) drawDifficulty(c, w, h, u)
        if (completed) {
            p.color = Color.argb(210, 0, 0, 0)
            c.drawRoundRect(RectF(w * .12f, h * .40f, w * .88f, h * .60f), 12f, 12f, p)
            p.color = Color.WHITE; p.textSize = (u * .065f).coerceIn(22f, 34f)
            c.drawText("完成挑战！", w / 2, h * .49f, p)
        }
    }

    private fun drawBoard(c: Canvas) {
        p.style = Paint.Style.FILL; p.color = Color.BLACK; c.drawRect(board, p)
        val selectedValue = grid[selectedRow][selectedCol]
        for (r in 0..8) for (col in 0..8) {
            val rect = RectF(board.left + col * cell, board.top + r * cell,
                board.left + (col + 1) * cell, board.top + (r + 1) * cell)
            val related = r == selectedRow || col == selectedCol ||
                (r / 3 == selectedRow / 3 && col / 3 == selectedCol / 3)
            val same = selectedValue != 0 && grid[r][col] == selectedValue
            p.color = when {
                r == selectedRow && col == selectedCol -> Color.rgb(75, 75, 75)
                same -> Color.rgb(58, 58, 58)
                related -> Color.rgb(30, 30, 30)
                else -> Color.BLACK
            }
            c.drawRect(rect, p)
        }
        for (i in 0..9) {
            p.color = if (i % 3 == 0) Color.rgb(205, 205, 205) else Color.rgb(92, 92, 92)
            p.strokeWidth = if (i % 3 == 0) maxOf(2f, cell * .035f) else maxOf(1f, cell * .012f)
            c.drawLine(board.left + i * cell, board.top, board.left + i * cell, board.bottom, p)
            c.drawLine(board.left, board.top + i * cell, board.right, board.top + i * cell, p)
        }
        for (r in 0..8) for (col in 0..8) {
            val v = grid[r][col]
            val cx = board.left + (col + .5f) * cell; val cy = board.top + (r + .5f) * cell
            if (v != 0) {
                p.textAlign = Paint.Align.CENTER
                p.typeface = if (given[r][col]) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
                p.textSize = cell * .57f
                p.color = when {
                    conflicts(r, col) || (!given[r][col] && v != solution[r][col]) -> Color.rgb(255, 115, 115)
                    given[r][col] -> Color.rgb(230, 230, 230)
                    else -> Color.rgb(170, 210, 230)
                }
                c.drawText(v.toString(), cx, cy + p.textSize * .34f, p)
            } else if (notes[r][col].isNotEmpty()) {
                p.textAlign = Paint.Align.CENTER; p.typeface = android.graphics.Typeface.DEFAULT
                p.textSize = cell * .20f; p.color = muted
                for (nv in notes[r][col]) {
                    val nr = (nv - 1) / 3; val nc = (nv - 1) % 3
                    c.drawText(nv.toString(), board.left + col * cell + (nc + .5f) * cell / 3f,
                        board.top + r * cell + (nr + .5f) * cell / 3f + p.textSize * .34f, p)
                }
            }
        }
    }

    private fun drawControls(c: Canvas, w: Float, h: Float, u: Float) {
        if (landscape) {
            val x0 = board.right + w * .045f
            val panelW = w - x0 - w * .045f
            val gap = panelW * .035f
            val keyW = (panelW - 2 * gap) / 3f
            val keyH = minOf(h * .13f, keyW * 1.02f)
            val y0 = h * .18f
            for (i in 0..8) {
                val row = i / 3; val col = i % 3
                numberKeys[i] = RectF(x0 + col * (keyW + gap), y0 + row * (keyH + gap),
                    x0 + col * (keyW + gap) + keyW, y0 + row * (keyH + gap) + keyH)
                button(c, numberKeys[i], (i + 1).toString(), selectedNumber == i + 1)
            }
            val y = y0 + 3 * (keyH + gap) + h * .025f
            val bh = minOf(h * .095f, 48f * resources.displayMetrics.density)
            val bw = (panelW - gap) / 2f
            noteButton = RectF(x0, y, x0 + bw, y + bh)
            eraseButton = RectF(x0 + bw + gap, y, x0 + panelW, y + bh)
            hintButton = RectF(x0, y + bh + gap, x0 + bw, y + 2 * bh + gap)
            newButton = RectF(x0 + bw + gap, y + bh + gap, x0 + panelW, y + 2 * bh + gap)
            homeButton = RectF(x0, y + 2 * bh + 2 * gap, x0 + bw, y + 3 * bh + 2 * gap)
            settingsButton = RectF(x0 + bw + gap, y + 2 * bh + 2 * gap, x0 + panelW, y + 3 * bh + 2 * gap)
        } else {
            val gap = u * .012f
            val keyW = (w * .88f - 2 * gap) / 3f
            val keyH = minOf(u * .073f, h * .047f)
            val x0 = (w - (3 * keyW + 2 * gap)) / 2f
            val y0 = board.bottom + u * .065f
            for (i in 0..8) {
                val row = i / 3; val col = i % 3
                numberKeys[i] = RectF(x0 + col * (keyW + gap), y0 + row * (keyH + gap),
                    x0 + col * (keyW + gap) + keyW, y0 + row * (keyH + gap) + keyH)
                button(c, numberKeys[i], (i + 1).toString(), selectedNumber == i + 1)
            }
            val y = y0 + 3 * (keyH + gap) + u * .018f
            val actionGap = w * .025f
            val bw = (w * .88f - 2 * actionGap) / 3f
            val bh = minOf(u * .075f, h * .047f)
            noteButton = RectF(x0, y, x0 + bw, y + bh)
            eraseButton = RectF(x0 + bw + actionGap, y, x0 + 2 * bw + actionGap, y + bh)
            hintButton = RectF(x0 + 2 * (bw + actionGap), y, x0 + 3 * bw + 2 * actionGap, y + bh)
            val y2 = y + bh + gap
            newButton = RectF(x0, y2, x0 + bw, y2 + bh)
            homeButton = RectF(x0 + bw + actionGap, y2, x0 + 2 * bw + actionGap, y2 + bh)
            settingsButton = RectF(x0 + 2 * (bw + actionGap), y2, x0 + 3 * bw + 2 * actionGap, y2 + bh)
        }
        button(c, noteButton, if (noteMode) "笔记开" else "笔记", noteMode)
        button(c, eraseButton, "擦除")
        button(c, hintButton, "提示")
        button(c, newButton, "新局")
        button(c, homeButton, "返回")
        button(c, settingsButton, "难度")
    }

    private fun drawDifficulty(c: Canvas, w: Float, h: Float, u: Float) {
        val panel = RectF(w * .08f, h * .32f, w * .92f, h * .68f)
        p.color = Color.argb(245, 0, 0, 0); c.drawRoundRect(panel, 14f, 14f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = fg
        c.drawRoundRect(panel, 14f, 14f, p); p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER; p.textSize = (u * .05f).coerceIn(18f, 26f)
        c.drawText("选择难度", w / 2, panel.top + panel.height() * .30f, p)
        val bw = panel.width() * .25f; val gap = panel.width() * .035f
        val total = 3 * bw + 2 * gap; val x = (w - total) / 2f
        val y = panel.top + panel.height() * .43f
        for (i in 0..2) {
            difficultyButtons[i] = RectF(x + i * (bw + gap), y, x + i * (bw + gap) + bw, y + panel.height() * .27f)
            button(c, difficultyButtons[i], listOf("简单", "普通", "困难")[i], difficulty == i)
        }
        closeButton = RectF(w * .36f, panel.bottom - panel.height() * .20f, w * .64f, panel.bottom - panel.height() * .07f)
        button(c, closeButton, "关闭")
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_UP) return true
        if (showDifficulty) {
            for (i in 0..2) if (difficultyButtons[i].contains(e.x, e.y)) {
                difficulty = i; showDifficulty = false; newGame(); return true
            }
            if (closeButton.contains(e.x, e.y)) showDifficulty = false
            invalidate(); return true
        }
        when {
            settingsButton.contains(e.x, e.y) -> showDifficulty = true
            noteButton.contains(e.x, e.y) -> noteMode = !noteMode
            eraseButton.contains(e.x, e.y) -> if (!given[selectedRow][selectedCol]) {
                grid[selectedRow][selectedCol] = 0; notes[selectedRow][selectedCol].clear(); completed = false
            }
            hintButton.contains(e.x, e.y) -> if (!given[selectedRow][selectedCol] && !completed) {
                grid[selectedRow][selectedCol] = solution[selectedRow][selectedCol]
                notes[selectedRow][selectedCol].clear()
                if (isSolved()) completed = true
            }
            newButton.contains(e.x, e.y) -> newGame()
            homeButton.contains(e.x, e.y) -> onHome()
            board.contains(e.x, e.y) -> {
                selectedCol = ((e.x - board.left) / cell).toInt().coerceIn(0, 8)
                selectedRow = ((e.y - board.top) / cell).toInt().coerceIn(0, 8)
                selectedNumber = grid[selectedRow][selectedCol]
            }
            else -> for (i in 0..8) if (numberKeys[i].contains(e.x, e.y)) {
                enterNumber(i + 1); break
            }
        }
        invalidate(); performClick(); return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
