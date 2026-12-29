package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.random.Random

/**
 * Local two-player military chess.
 * Default mode is classic deployment; dark-piece flip mode is selectable in Settings.
 */
class ArmyChessView(context: Context, private val onBack: () -> Unit) : View(context) {
    private data class Piece(val side: Int, val rank: Int, val label: String, var revealed: Boolean = false)
    private enum class Mode { DEPLOY, DARK }
    private val prefs = context.getSharedPreferences("army_chess", Context.MODE_PRIVATE)
    private var mode = if (prefs.getString("mode", "DEPLOY") == "DARK") Mode.DARK else Mode.DEPLOY
    private val board = Array(12) { arrayOfNulls<Piece>(5) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cellRects = Array(12) { Array(5) { RectF() } }
    private val buttonRects = HashMap<String, RectF>()
    private var cell = 0f
    private var boardLeft = 0f
    private var boardTop = 0f
    private var selectedR = -1
    private var selectedC = -1
    private var currentSide = 1
    private var setup = true
    private var gameOver = false
    private var winner = -1
    private var settingsOpen = false
    private var status = "红方先手"
    private val density = resources.displayMetrics.density
    private val names = mapOf(10 to "司令", 9 to "军长", 8 to "师长", 7 to "旅长", 6 to "团长", 5 to "营长", 4 to "连长", 3 to "排长", 2 to "工兵", 1 to "炸弹", 0 to "地雷", -1 to "军旗")

    init { isClickable = true; newGame() }

    private fun pieceSet(side: Int): MutableList<Piece> {
        val result = mutableListOf<Piece>()
        fun add(rank: Int, count: Int) { repeat(count) { result.add(Piece(side, rank, names[rank] ?: "棋子")) } }
        add(10, 1); add(9, 1); add(8, 2); add(7, 2); add(6, 2); add(5, 2)
        add(4, 3); add(3, 3); add(2, 3); add(1, 2); add(0, 3); add(-1, 1)
        return result
    }

    private fun newGame() {
        for (r in 0..11) for (c in 0..4) board[r][c] = null
        selectedR = -1; selectedC = -1; currentSide = 1; setup = mode == Mode.DEPLOY
        gameOver = false; winner = -1; settingsOpen = false
        if (mode == Mode.DEPLOY) {
            val blue = pieceSet(0).shuffled().toMutableList()
            val red = pieceSet(1).shuffled().toMutableList()
            var k = 0
            for (r in 0..4) for (c in 0..4) board[r][c] = blue[k++]
            k = 0
            for (r in 7..11) for (c in 0..4) board[r][c] = red[k++]
            status = "调整双方布阵，完成后开始"
        } else {
            val all = (pieceSet(0) + pieceSet(1)).shuffled().toMutableList()
            val slots = (0 until 60).shuffled()
            for (i in all.indices) {
                val pos = slots[i]
                val p = all[i]
                p.revealed = false
                board[pos / 5][pos % 5] = p
            }
            setup = false
            status = "翻开任意棋子开始"
        }
        invalidate()
    }

    private fun startGame() {
        setup = false; selectedR = -1; selectedC = -1; currentSide = 1
        status = "红方回合"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(12, 12, 12))
        val w = width.toFloat(); val h = height.toFloat()
        val u = min(w, h)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(190, 190, 190)
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        paint.textSize = (u * .060f).coerceIn(22f, 38f)
        canvas.drawText("军 棋", w / 2f, 34f * density + paint.textSize, paint)
        paint.color = Color.rgb(150, 150, 150)
        paint.textSize = (u * .024f).coerceIn(10f, 15f)
        val modeText = if (mode == Mode.DEPLOY) "布阵军棋" else "翻棋暗棋"
        canvas.drawText("$modeText  ·  ${if (setup) "布阵阶段" else if (gameOver) "对局结束" else if (currentSide == 1) "红方回合" else "蓝方回合"}", w / 2f, 66f * density + paint.textSize, paint)
        paint.color = Color.rgb(185, 185, 185); paint.textSize = (u * .021f).coerceIn(9f, 13f); paint.typeface = android.graphics.Typeface.DEFAULT
        canvas.drawText(status, w / 2f, 84f * density, paint)

        val landscape = w > h
        val topReserve = if (landscape) 58f * density else 96f * density
        val bottomReserve = if (landscape) 62f * density else 98f * density
        val usableW = w - 32f * density
        val usableH = h - topReserve - bottomReserve
        cell = if (landscape) min(usableW / 11f, usableH / 4f) else min(usableW / 4f, usableH / 11f)
        cell = cell.coerceAtLeast(10f * density)
        val boardW = if (landscape) cell * 11f else cell * 4f
        val boardH = if (landscape) cell * 4f else cell * 11f
        boardLeft = (w - boardW) / 2f
        boardTop = topReserve + (usableH - boardH) / 2f
        fun nodeX(r: Int, col: Int) = boardLeft + (if (landscape) r else col) * cell
        fun nodeY(r: Int, col: Int) = boardTop + (if (landscape) col else r) * cell

        // Traditional 5 x 12 military-chess route board: intersections, roads,
        // railway corridors, camps and headquarters rather than checkerboard tiles.
        paint.color = Color.rgb(31, 31, 31)
        canvas.drawRoundRect(RectF(boardLeft - cell * .48f, boardTop - cell * .48f,
            boardLeft + boardW + cell * .48f, boardTop + boardH + cell * .48f),
            8f * density, 8f * density, paint)
        paint.color = Color.rgb(116, 116, 116)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.35f * density
        for (r in 0..11) for (col in 0..4) {
            val x = nodeX(r, col); val y = nodeY(r, col)
            if (col < 4) canvas.drawLine(x, y, nodeX(r, col + 1), nodeY(r, col + 1), paint)
            if (r < 11) canvas.drawLine(x, y, nodeX(r + 1, col), nodeY(r + 1, col), paint)
        }
        // Railway tracks are emphasized with parallel rails.
        paint.color = Color.rgb(158, 158, 158)
        paint.strokeWidth = 2.7f * density
        val railCols = listOf(0, 2, 4)
        for (col in railCols) {
            val x1 = nodeX(0, col); val y1 = nodeY(0, col)
            val x2 = nodeX(11, col); val y2 = nodeY(11, col)
            if (!landscape) {
                canvas.drawLine(x1 - 2.2f * density, y1, x2 - 2.2f * density, y2, paint)
                canvas.drawLine(x1 + 2.2f * density, y1, x2 + 2.2f * density, y2, paint)
            } else {
                canvas.drawLine(x1, y1 - 2.2f * density, x2, y2 - 2.2f * density, paint)
                canvas.drawLine(x1, y1 + 2.2f * density, x2, y2 + 2.2f * density, paint)
            }
        }
        // River boundary.
        paint.color = Color.rgb(92, 92, 92)
        paint.strokeWidth = 1.2f * density
        if (!landscape) {
            canvas.drawLine(boardLeft - cell * .34f, nodeY(5, 0) + cell * .5f, boardLeft + boardW + cell * .34f, nodeY(5, 0) + cell * .5f, paint)
            canvas.drawLine(boardLeft - cell * .34f, nodeY(6, 0) + cell * .5f, boardLeft + boardW + cell * .34f, nodeY(6, 0) + cell * .5f, paint)
        } else {
            canvas.drawLine(nodeX(5, 0) + cell * .5f, boardTop - cell * .34f, nodeX(5, 0) + cell * .5f, boardTop + boardH + cell * .34f, paint)
            canvas.drawLine(nodeX(6, 0) + cell * .5f, boardTop - cell * .34f, nodeX(6, 0) + cell * .5f, boardTop + boardH + cell * .34f, paint)
        }
        paint.style = Paint.Style.FILL
        // Camps (safe positions) and headquarters are marked at intersections.
        val camps = listOf(
            1 to 1, 1 to 3, 2 to 2, 3 to 1, 3 to 3,
            8 to 1, 8 to 3, 9 to 2, 10 to 1, 10 to 3
        )
        for ((r, col) in camps) {
            val x = nodeX(r, col); val y = nodeY(r, col)
            paint.color = Color.rgb(94, 94, 94)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f * density
            canvas.drawCircle(x, y, cell * .31f, paint)
            paint.style = Paint.Style.FILL
        }
        val hqs = listOf(0 to 0, 0 to 4, 11 to 0, 11 to 4)
        for ((r, col) in hqs) {
            val x = nodeX(r, col); val y = nodeY(r, col)
            paint.color = Color.rgb(178, 178, 178)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.8f * density
            canvas.drawRect(x - cell * .34f, y - cell * .34f, x + cell * .34f, y + cell * .34f, paint)
            paint.style = Paint.Style.FILL
        }
        for (r in 0..11) for (col in 0..4) {
            val x = nodeX(r, col); val y = nodeY(r, col)
            val hit = RectF(x - cell * .46f, y - cell * .46f, x + cell * .46f, y + cell * .46f)
            cellRects[r][col] = hit
            paint.color = Color.rgb(174, 174, 174)
            canvas.drawCircle(x, y, cell * .065f, paint)
            val piece = board[r][col]
            if (piece != null) drawPiece(canvas, hit, piece, r, col)
        }

        buttonRects.clear()
        val y = h - 54f * density
        val gap = 9f * density
        val labels = if (setup) listOf("开始对局", "设置", "新局") else listOf("设置", "新局", "返回")
        val actions = if (setup) listOf("start", "settings", "new") else listOf("settings", "new", "back")
        val bwButton = min((w - 36f * density - 2f * gap) / 3f, 126f * density)
        val total = bwButton * 3f + gap * 2f
        var x = (w - total) / 2f
        for (i in labels.indices) {
            val r = RectF(x, y, x + bwButton, y + 38f * density); buttonRects[actions[i]] = r
            paint.color = Color.rgb(24, 24, 24); canvas.drawRoundRect(r, 7f * density, 7f * density, paint)
            paint.color = Color.rgb(145, 145, 145); paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.3f * density
            canvas.drawRoundRect(r, 7f * density, 7f * density, paint); paint.style = Paint.Style.FILL
            paint.textSize = 14f * density; paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            canvas.drawText(labels[i], r.centerX(), r.centerY() + 5f * density, paint)
            x += bwButton + gap
        }

        paint.color = Color.LTGRAY; paint.textSize = (u * .023f).coerceIn(10f, 14f)
        paint.typeface = android.graphics.Typeface.DEFAULT
        val hint = when {
            gameOver -> "本局结束 · 点击新局再玩"
            setup -> "点击己方区域的两个位置交换棋子"
            selectedR >= 0 -> "已选中棋子 · 点击相邻格移动或进攻"
            mode == Mode.DARK -> "翻开棋子，或选择己方明棋移动"
            else -> "点击己方棋子，再点击相邻格移动或进攻"
        }
        canvas.drawText(hint, w / 2f, h - 66f * density, paint)

        if (settingsOpen) drawSettings(canvas, w, h)
        if (gameOver) {
            paint.color = 0x99000000.toInt(); canvas.drawRect(0f, 0f, w, h, paint)
            paint.color = Color.rgb(205, 205, 205); paint.textSize = 28f * density; paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            canvas.drawText(if (winner == 1) "红方胜利" else "蓝方胜利", w / 2f, h / 2f, paint)
            paint.textSize = 14f * density; paint.typeface = android.graphics.Typeface.DEFAULT
            canvas.drawText("点击新局重新开始", w / 2f, h / 2f + 30f * density, paint)
        }
    }

    private fun drawPiece(canvas: Canvas, rect: RectF, piece: Piece, r: Int, c: Int) {
        val hidden = (mode == Mode.DARK && !piece.revealed) ||
            (mode == Mode.DEPLOY && !setup && piece.side != currentSide && !piece.revealed)
        val cx = rect.centerX()
        val cy = rect.centerY()
        val radius = cell * .39f
        if (hidden) {
            paint.color = Color.rgb(25, 25, 25)
            canvas.drawCircle(cx, cy, radius, paint)
            paint.color = Color.rgb(174, 174, 174)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f * density
            canvas.drawCircle(cx, cy, radius, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(178, 178, 178)
            paint.textSize = cell * .34f
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("军", cx, cy + paint.textSize * .34f, paint)
            return
        }
        val isLight = piece.side == 1
        paint.color = if (isLight) Color.rgb(184, 184, 184) else Color.rgb(37, 37, 37)
        canvas.drawCircle(cx, cy, radius, paint)
        paint.color = if (isLight) Color.rgb(28, 28, 28) else Color.rgb(190, 190, 190)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * density
        canvas.drawCircle(cx, cy, radius, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (isLight) Color.rgb(25, 25, 25) else Color.rgb(205, 205, 205)
        paint.textSize = (cell * if (piece.label.length >= 3) .205f else .27f).coerceAtLeast(7f * density)
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(piece.label, cx, cy + paint.textSize * .34f, paint)
        if (r == selectedR && c == selectedC) {
            paint.color = Color.rgb(220, 220, 220)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.8f * density
            canvas.drawCircle(cx, cy, radius + 3f * density, paint)
            paint.style = Paint.Style.FILL
        }
    }

    private fun drawSettings(canvas: Canvas, w: Float, h: Float) {
        paint.color = 0xE8000000.toInt(); canvas.drawRect(0f, 0f, w, h, paint)
        val box = RectF(w * .10f, h * .32f, w * .90f, h * .68f)
        paint.color = Color.rgb(26, 26, 26); canvas.drawRoundRect(box, 12f * density, 12f * density, paint)
        paint.color = Color.WHITE; paint.textSize = 20f * density; paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText("军棋设置", w / 2f, box.top + 38f * density, paint)
        val options = listOf("布阵军棋（默认）", "翻棋暗棋", "关闭")
        val ids = listOf("mode_deploy", "mode_dark", "close_settings")
        for (i in options.indices) {
            val r = RectF(box.left + 18f * density, box.top + 58f * density + i * 48f * density, box.right - 18f * density, box.top + 98f * density + i * 48f * density)
            buttonRects[ids[i]] = r
            paint.color = if ((i == 0 && mode == Mode.DEPLOY) || (i == 1 && mode == Mode.DARK)) Color.rgb(70, 65, 48) else Color.rgb(22, 22, 22)
            canvas.drawRoundRect(r, 7f * density, 7f * density, paint)
            paint.color = Color.LTGRAY; paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f * density
            canvas.drawRoundRect(r, 7f * density, 7f * density, paint); paint.style = Paint.Style.FILL
            paint.textSize = 15f * density; paint.typeface = android.graphics.Typeface.DEFAULT
            canvas.drawText(options[i], r.centerX(), r.centerY() + 5f * density, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        val x = event.x; val y = event.y
        if (settingsOpen) {
            when {
                buttonRects["mode_deploy"]?.contains(x, y) == true -> changeMode(Mode.DEPLOY)
                buttonRects["mode_dark"]?.contains(x, y) == true -> changeMode(Mode.DARK)
                else -> { settingsOpen = false; invalidate() }
            }
            return true
        }
        buttonRects["settings"]?.let { if (it.contains(x, y)) { settingsOpen = true; invalidate(); return true } }
        buttonRects["new"]?.let { if (it.contains(x, y)) { newGame(); return true } }
        buttonRects["back"]?.let { if (it.contains(x, y)) { onBack(); return true } }
        buttonRects["start"]?.let { if (it.contains(x, y) && setup) { startGame(); return true } }
        if (gameOver) return true
        for (r in 0..11) for (c in 0..4) if (cellRects[r][c].contains(x, y)) { onCell(r, c); return true }
        return true
    }

    private fun changeMode(next: Mode) {
        mode = next; prefs.edit().putString("mode", if (next == Mode.DEPLOY) "DEPLOY" else "DARK").apply()
        newGame()
    }

    private fun onCell(r: Int, c: Int) {
        val p = board[r][c]
        if (setup) {
            if (selectedR < 0) {
                if (p != null) { selectedR = r; selectedC = c }
            } else {
                val old = board[selectedR][selectedC]
                val owner = old?.side
                val inOwnerZone = owner != null && if (owner == 0) r in 0..4 else r in 7..11
                if (owner != null && inOwnerZone && (p == null || p.side == owner)) {
                    board[selectedR][selectedC] = p
                    board[r][c] = old
                }
                selectedR = -1; selectedC = -1
            }
            invalidate(); return
        }
        if (mode == Mode.DARK && p != null && !p.revealed) {
            p.revealed = true
            status = "${if (p.side == 1) "红方" else "蓝方"}翻开了${p.label}"
            nextTurn()
            invalidate(); return
        }
        if (selectedR < 0) {
            if (p != null && p.side == currentSide && (mode != Mode.DARK || p.revealed) && p.rank > -1) {
                selectedR = r; selectedC = c
            }
            invalidate(); return
        }
        if (r == selectedR && c == selectedC) {
            selectedR = -1; selectedC = -1; invalidate(); return
        }
        val sr = selectedR; val sc = selectedC
        val attacker = board[sr][sc]
        if (attacker == null) { selectedR = -1; selectedC = -1; invalidate(); return }
        if (p != null && p.side == currentSide) {
            if (p.rank > -1) { selectedR = r; selectedC = c }
            invalidate(); return
        }
        if (kotlin.math.abs(r - sr) + kotlin.math.abs(c - sc) != 1) {
            selectedR = -1; selectedC = -1; invalidate(); return
        }
        if (attacker.rank <= 1) { selectedR = -1; selectedC = -1; invalidate(); return }
        if (p == null) {
            board[r][c] = attacker; board[sr][sc] = null
        } else {
            resolveBattle(sr, sc, r, c, attacker, p)
        }
        selectedR = -1; selectedC = -1
        if (!gameOver) nextTurn()
        invalidate()
    }

    private fun resolveBattle(sr: Int, sc: Int, r: Int, c: Int, a: Piece, d: Piece) {
        a.revealed = true
        d.revealed = true
        when {
            d.rank == -1 -> { gameOver = true; winner = a.side; status = "军旗被夺，${if (winner == 1) "红方" else "蓝方"}胜利" }
            a.rank == 1 || d.rank == 1 -> { board[sr][sc] = null; board[r][c] = null; status = "炸弹同归于尽" }
            d.rank == 0 -> {
                if (a.rank == 2) { board[r][c] = a; board[sr][sc] = null; status = "工兵排雷成功" }
                else { board[sr][sc] = null; status = "触雷，进攻方被消灭" }
            }
            a.rank > d.rank -> { board[r][c] = a; board[sr][sc] = null; status = "${a.label}战胜${d.label}" }
            a.rank < d.rank -> { board[sr][sc] = null; status = "${d.label}击败${a.label}" }
            else -> { board[sr][sc] = null; board[r][c] = null; status = "同级棋子，同归于尽" }
        }
        if (!gameOver) {
            val alive = board.any { row -> row.any { it != null && it.side != currentSide && it.rank != -1 } }
            val flagAlive = board.any { row -> row.any { it != null && it.side != currentSide && it.rank == -1 } }
            if (!alive || !flagAlive) { gameOver = true; winner = currentSide; status = if (winner == 1) "红方胜利" else "蓝方胜利" }
        }
    }

    private fun nextTurn() {
        currentSide = 1 - currentSide
        if (!gameOver) status = if (currentSide == 1) "红方回合" else "蓝方回合"
    }
}
