package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.os.Handler
import android.os.Looper
import kotlin.math.min
import kotlin.random.Random

/**
 * Local two-player military chess.
 * Default mode is classic deployment; dark-piece flip mode is selectable in Settings.
 */
class ArmyChessView(context: Context, private val onBack: () -> Unit) : View(context) {
    private data class Piece(val side: Int, val rank: Int, val label: String, var revealed: Boolean = false)
    private enum class Mode { DEPLOY, DARK }
    private val handler = Handler(Looper.getMainLooper())
    private var vsAi = prefsBool("vs_ai", false)
    private var difficulty = prefsInt("difficulty", 1).coerceIn(0, 2)
    private var aiThinking = false
    private fun prefsBool(key: String, fallback: Boolean) = context.getSharedPreferences("army_chess", Context.MODE_PRIVATE).getBoolean(key, fallback)
    private fun prefsInt(key: String, fallback: Int) = context.getSharedPreferences("army_chess", Context.MODE_PRIVATE).getInt(key, fallback)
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
        handler.removeCallbacksAndMessages(null)
        aiThinking = false
        for (r in 0..11) for (c in 0..4) board[r][c] = null
        selectedR = -1; selectedC = -1; currentSide = 1; setup = mode == Mode.DEPLOY
        gameOver = false; winner = -1; settingsOpen = false
        if (mode == Mode.DEPLOY) {
            fun deploy(side: Int) {
                val rows = if (side == 0) 0..5 else 6..11
                val camps = if (side == 0) setOf(1 to 1, 1 to 3, 2 to 2, 3 to 1, 3 to 3)
                    else setOf(8 to 1, 8 to 3, 9 to 2, 10 to 1, 10 to 3)
                val slots = rows.flatMap { r -> (0..4).map { c -> r to c } }.filter { it !in camps }.shuffled().toMutableList()
                val pieces = pieceSet(side).shuffled().toMutableList()
                val flag = pieces.first { it.rank == -1 }; pieces.remove(flag)
                val hqRow = if (side == 0) 5 else 6
                val flagCol = listOf(1, 3).random()
                board[hqRow][flagCol] = flag
                slots.remove(hqRow to flagCol)
                var i = 0
                for ((r, c) in slots) if (i < pieces.size) board[r][c] = pieces[i++]
            }
            deploy(0); deploy(1)
            status = if (vsAi) "调整红方布阵，电脑已完成布阵" else "调整双方布阵，完成后开始"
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
        canvas.drawText("$modeText · ${if (vsAi) "人机${listOf("简单","普通","困难")[difficulty]}" else "双人"} · ${if (setup) "布阵阶段" else if (gameOver) "对局结束" else if (currentSide == 1) "红方回合" else "蓝方回合"}", w / 2f, 66f * density + paint.textSize, paint)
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

        // Traditional Luzhanqi: posts, camps, headquarters, frontline and mountain barriers.
        paint.color = Color.rgb(31, 31, 31)
        canvas.drawRoundRect(RectF(boardLeft-cell*.48f,boardTop-cell*.48f,boardLeft+boardW+cell*.48f,boardTop+boardH+cell*.48f),8f*density,8f*density,paint)
        val campNodes = listOf(1 to 1,1 to 3,2 to 2,3 to 1,3 to 3,8 to 1,8 to 3,9 to 2,10 to 1,10 to 3)
        // Thin road links; the two mountain positions interrupt the center boundary.
        paint.color=Color.rgb(105,105,105); paint.style=Paint.Style.STROKE; paint.strokeWidth=1.15f*density
        for(r in 0..11) for(col in 0..4) {
            if(col<4) canvas.drawLine(nodeX(r,col),nodeY(r,col),nodeX(r,col+1),nodeY(r,col+1),paint)
            if(r<11 && !(r==5 && (col==1 || col==3))) canvas.drawLine(nodeX(r,col),nodeY(r,col),nodeX(r+1,col),nodeY(r+1,col),paint)
        }
        // Diagonal roads enter and leave camps.
        paint.color=Color.rgb(125,125,125)
        for((r,c) in campNodes) for(dr in -1..1 step 2) for(dc in -1..1 step 2) {
            val nr=r+dr; val nc=c+dc
            if(nr in 0..11 && nc in 0..4) canvas.drawLine(nodeX(r,c),nodeY(r,c),nodeX(nr,nc),nodeY(nr,nc),paint)
        }
        // Three railway corridors and the three legal frontline crossings.
        paint.color=Color.rgb(168,168,168); paint.strokeWidth=2.5f*density
        for(col in listOf(0,2,4)) canvas.drawLine(nodeX(0,col),nodeY(0,col),nodeX(11,col),nodeY(11,col),paint)
        for(r in listOf(1,4,7,10)) canvas.drawLine(nodeX(r,0),nodeY(r,0),nodeX(r,4),nodeY(r,4),paint)
        for(col in listOf(0,2,4)) canvas.drawLine(nodeX(5,col),nodeY(5,col),nodeX(6,col),nodeY(6,col),paint)
        paint.style=Paint.Style.FILL
        // Ten round camps, marked with a double ring.
        for((r,col) in campNodes) {
            val x=nodeX(r,col); val y=nodeY(r,col)
            paint.color=Color.rgb(24,24,24); canvas.drawCircle(x,y,cell*.34f,paint)
            paint.color=Color.rgb(176,176,176); paint.style=Paint.Style.STROKE; paint.strokeWidth=1.8f*density
            canvas.drawCircle(x,y,cell*.34f,paint); canvas.drawCircle(x,y,cell*.25f,paint)
            paint.style=Paint.Style.FILL; paint.color=Color.rgb(178,178,178)
            paint.textSize=(cell*.12f).coerceAtLeast(5f*density); paint.typeface=android.graphics.Typeface.DEFAULT
            canvas.drawText("营",x,y+paint.textSize*.35f,paint)
        }
        // Two headquarters per side are the inner two stations of each half.
        for((r,col) in listOf(5 to 1,5 to 3,6 to 1,6 to 3)) {
            val x=nodeX(r,col); val y=nodeY(r,col)
            val box=RectF(x-cell*.38f,y-cell*.30f,x+cell*.38f,y+cell*.30f)
            paint.color=Color.rgb(22,22,22); canvas.drawRoundRect(box,3f*density,3f*density,paint)
            paint.color=Color.rgb(205,205,205); paint.style=Paint.Style.STROKE; paint.strokeWidth=1.8f*density
            canvas.drawRoundRect(box,3f*density,3f*density,paint); paint.style=Paint.Style.FILL
            paint.textSize=(cell*.13f).coerceAtLeast(5f*density); paint.typeface=android.graphics.Typeface.DEFAULT_BOLD
            canvas.drawText("本营",x,y+paint.textSize*.35f,paint)
        }
        // Two mountain barriers between the halves; no road crosses them.
        for(col in listOf(1,3)) {
            val x=(nodeX(5,col)+nodeX(6,col))/2f; val y=(nodeY(5,col)+nodeY(6,col))/2f
            paint.color=Color.rgb(28,28,28); canvas.drawCircle(x,y,cell*.25f,paint)
            paint.color=Color.rgb(145,145,145); paint.style=Paint.Style.STROKE; paint.strokeWidth=1.6f*density
            canvas.drawCircle(x,y,cell*.25f,paint); canvas.drawCircle(x,y,cell*.16f,paint)
            paint.style=Paint.Style.FILL; paint.textSize=(cell*.10f).coerceAtLeast(4f*density)
            paint.color=Color.rgb(180,180,180); canvas.drawText("山",x,y+paint.textSize*.35f,paint)
        }
        // Three frontline crossings.
        for(col in listOf(0,2,4)) {
            val x=(nodeX(5,col)+nodeX(6,col))/2f; val y=(nodeY(5,col)+nodeY(6,col))/2f
            paint.color=Color.rgb(185,185,185); canvas.drawRect(x-cell*.10f,y-cell*.10f,x+cell*.10f,y+cell*.10f,paint)
        }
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
        val tile = RectF(cx - cell * .45f, cy - cell * .31f, cx + cell * .45f, cy + cell * .31f)
        val isLight = piece.side == 1
        paint.color = if (hidden) Color.rgb(35, 35, 35) else if (isLight) Color.rgb(190, 190, 190) else Color.rgb(42, 42, 42)
        canvas.drawRoundRect(tile, 3f * density, 3f * density, paint)
        paint.color = if (hidden) Color.rgb(150, 150, 150) else if (isLight) Color.rgb(30, 30, 30) else Color.rgb(205, 205, 205)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (r == selectedR && c == selectedC) 3f * density else 1.7f * density
        canvas.drawRoundRect(tile, 3f * density, 3f * density, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (hidden) Color.rgb(190, 190, 190) else if (isLight) Color.rgb(25, 25, 25) else Color.rgb(215, 215, 215)
        paint.textSize = (cell * if (hidden) .28f else if (piece.label.length >= 3) .205f else .25f).coerceAtLeast(7f * density)
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(if (hidden) "军" else piece.label, cx, cy + paint.textSize * .34f, paint)
    }

    private fun drawSettings(canvas: Canvas, w: Float, h: Float) {
        paint.color = 0xE8000000.toInt(); canvas.drawRect(0f, 0f, w, h, paint)
        val box = RectF(w * .08f, h * .12f, w * .92f, h * .88f)
        paint.color = Color.rgb(26, 26, 26); canvas.drawRoundRect(box, 12f * density, 12f * density, paint)
        paint.color = Color.WHITE; paint.textSize = 20f * density; paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText("军棋设置", w / 2f, box.top + 38f * density, paint)
        val options = listOf("布阵军棋（默认）", "翻棋暗棋", if (vsAi) "对战方式：人机（点击切换）" else "对战方式：双人（点击切换）", "难度：${listOf("简单","普通","困难")[difficulty]}（点击切换）", "关闭")
        val ids = listOf("mode_deploy", "mode_dark", "toggle_ai", "difficulty", "close_settings")
        for (i in options.indices) {
            val r = RectF(box.left + 18f * density, box.top + 42f * density + i * 38f * density, box.right - 18f * density, box.top + 74f * density + i * 38f * density)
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
                buttonRects["toggle_ai"]?.contains(x, y) == true -> { vsAi = !vsAi; prefs.edit().putBoolean("vs_ai", vsAi).apply(); newGame() }
                buttonRects["difficulty"]?.contains(x, y) == true -> { difficulty = (difficulty + 1) % 3; prefs.edit().putInt("difficulty", difficulty).apply(); invalidate() }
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
        // In human-vs-AI mode the human must never be able to select, reveal,
        // move or attack with the computer's pieces during the computer turn.
        // This also blocks input during the short AI-thinking delay.
        if (!setup && vsAi && currentSide == 0) {
            status = if (aiThinking) "电脑思考中，请等待…" else "电脑回合，请等待电脑行动"
            invalidate()
            return
        }
        val p = board[r][c]
        if (setup) {
            if (selectedR < 0) {
                if (p != null) { selectedR = r; selectedC = c }
            } else {
                val old = board[selectedR][selectedC]
                val owner = old?.side
                val inOwnerZone = owner != null && if (owner == 0) r in 0..5 else r in 6..11
                if (owner != null && (!vsAi || owner == 1) && inOwnerZone && (p == null || p.side == owner)) {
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
        if (!isLegalMove(sr, sc, r, c, attacker, p)) {
            status = "不能这样移动：请沿公路或铁路行棋"
            selectedR = -1; selectedC = -1; invalidate(); return
        }
        if (p == null) {
            board[r][c] = attacker; board[sr][sc] = null
        } else {
            resolveBattle(sr, sc, r, c, attacker, p)
        }
        selectedR = -1; selectedC = -1
        if (!gameOver) nextTurn()
        invalidate()
    }

    private fun isCamp(r: Int, c: Int): Boolean =
        (r to c) in setOf(1 to 1, 1 to 3, 2 to 2, 3 to 1, 3 to 3,
            8 to 1, 8 to 3, 9 to 2, 10 to 1, 10 to 3)

    private fun isHeadquarters(r: Int, c: Int): Boolean =
        (r to c) in setOf(5 to 1, 5 to 3, 6 to 1, 6 to 3)

    // Rail edges follow the three longitudinal railways, four cross-rail rows,
    // and the three permitted crossings of the central boundary.
    private fun isRailEdge(r1: Int, c1: Int, r2: Int, c2: Int): Boolean {
        val dr = r2 - r1; val dc = c2 - c1
        if (kotlin.math.abs(dr) + kotlin.math.abs(dc) != 1) return false
        if (dc == 0) {
            if (c1 in listOf(0, 2, 4)) return !(minOf(r1, r2) == 5 && c1 in listOf(1, 3))
            return minOf(r1, r2) == 5 && c1 in listOf(0, 2, 4)
        }
        if (dr == 0) return r1 in listOf(1, 4, 7, 10)
        return false
    }

    private fun roadAdjacent(r1: Int, c1: Int, r2: Int, c2: Int): Boolean {
        val dr = kotlin.math.abs(r2-r1); val dc = kotlin.math.abs(c2-c1)
        if (dr + dc == 1) return true
        return dr == 1 && dc == 1 && (isCamp(r1,c1) || isCamp(r2,c2))
    }

    private fun isLegalMove(sr: Int, sc: Int, r: Int, c: Int, a: Piece, target: Piece?): Boolean {
        if (r !in 0..11 || c !in 0..4 || (sr == r && sc == c)) return false
        if (target?.side == a.side) return false
        if (target != null && isCamp(r,c)) return false // a camp protects its occupant
        if (a.rank == -1 || a.rank == 0) return false // flag and mines never move
        if (isHeadquarters(sr,sc)) return false // entering headquarters ends movement
        if (roadAdjacent(sr,sc,r,c)) return true
        if (!isRailEdge(sr,sc, if (r == sr) r else sr, if (c == sc) c else sc) &&
            kotlin.math.abs(r-sr) + kotlin.math.abs(c-sc) == 1) return false

        // Ordinary pieces travel straight on rails; engineers may turn at rail junctions.
        if (a.rank != 2) {
            if (sr != r && sc != c) return false
            val stepR = (r-sr).compareTo(0); val stepC = (c-sc).compareTo(0)
            var cr=sr; var cc=sc
            while (cr != r || cc != c) {
                val nr=cr+stepR; val nc=cc+stepC
                if (!isRailEdge(cr,cc,nr,nc)) return false
                cr=nr; cc=nc
                if ((cr != r || cc != c) && board[cr][cc] != null) return false
            }
            return true
        }
        val queue = ArrayDeque<Pair<Int,Int>>()
        val seen = mutableSetOf(sr to sc)
        queue.add(sr to sc)
        while(queue.isNotEmpty()) {
            val (cr,cc)=queue.removeFirst()
            for((dr,dc) in listOf(-1 to 0,1 to 0,0 to -1,0 to 1)) {
                val nr=cr+dr; val nc=cc+dc
                if(nr !in 0..11 || nc !in 0..4 || !isRailEdge(cr,cc,nr,nc) || (nr to nc) in seen) continue
                if(nr != r || nc != c) {
                    if(board[nr][nc] != null) continue
                }
                if(nr == r && nc == c) return true
                seen.add(nr to nc); queue.add(nr to nc)
            }
        }
        return false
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
        if (!gameOver) {
            status = if (currentSide == 1) "红方回合" else if (vsAi) "电脑思考中…" else "蓝方回合"
            if (vsAi && currentSide == 0) scheduleAiTurn()
        }
    }

    private data class Move(val sr: Int, val sc: Int, val r: Int, val c: Int, val score: Int)

    private fun scheduleAiTurn() {
        if (!vsAi || gameOver || setup || currentSide != 0 || aiThinking) return
        aiThinking = true
        handler.postDelayed({ aiThinking = false; if (vsAi && !gameOver && !setup && currentSide == 0) performAiTurn() }, 650L)
    }

    private fun performAiTurn() {
        if (mode == Mode.DARK) {
            val hidden = mutableListOf<Pair<Int, Int>>()
            for (r in 0..11) for (c in 0..4) if (board[r][c]?.revealed == false) hidden.add(r to c)
            if (hidden.isNotEmpty() && (difficulty == 0 || Random.nextInt(100) < (if (difficulty == 1) 62 else 38))) {
                val pos = hidden.random(); board[pos.first][pos.second]?.revealed = true
                status = "电脑翻开了${board[pos.first][pos.second]?.label ?: "棋子"}"
                nextTurn(); invalidate(); return
            }
        }
        val moves = mutableListOf<Move>()
        for (r in 0..11) for (c in 0..4) {
            val a = board[r][c] ?: continue
            if (a.side != 0 || a.rank <= 0 || isHeadquarters(r,c) || (mode == Mode.DARK && !a.revealed)) continue
            for (nr in 0..11) for (nc in 0..4) {
                val d = board[nr][nc]
                if (d?.side == 0 || !isLegalMove(r,c,nr,nc,a,d)) continue
                if (d == null) moves.add(Move(r,c,nr,nc, if (difficulty == 0) Random.nextInt(0,8) else 1))
                else if (d.side == 1 && (mode != Mode.DARK || d.revealed)) {
                    val score = when {
                        d.rank == -1 -> 10000
                        a.rank == 1 || d.rank == 1 -> 15
                        d.rank == 0 -> if (a.rank == 2) 90 else -30
                        a.rank > d.rank -> 45 + d.rank * 4
                        a.rank == d.rank -> 8
                        else -> -60
                    }
                    moves.add(Move(r,c,nr,nc,score))
                }
            }
        }
        if (moves.isEmpty()) { status = "电脑无棋可走"; nextTurn(); invalidate(); return }
        val chosen = when (difficulty) {
            0 -> moves.filter { it.score >= 0 }.randomOrNull() ?: moves.random()
            1 -> moves.sortedByDescending { it.score }.take((moves.size * .45f).toInt().coerceAtLeast(1)).random()
            else -> moves.maxByOrNull { it.score } ?: moves.random()
        }
        val a = board[chosen.sr][chosen.sc] ?: run { nextTurn(); return }
        val d = board[chosen.r][chosen.c]
        if (d == null) { board[chosen.r][chosen.c] = a; board[chosen.sr][chosen.sc] = null }
        else resolveBattle(chosen.sr, chosen.sc, chosen.r, chosen.c, a, d)
        selectedR = -1; selectedC = -1
        if (!gameOver) nextTurn()
        invalidate()
    }

    override fun onDetachedFromWindow() { handler.removeCallbacksAndMessages(null); super.onDetachedFromWindow() }
}
