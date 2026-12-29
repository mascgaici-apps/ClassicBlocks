package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.os.SystemClock
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Drag-and-place 10x10 block puzzle. Pieces do not fall or rotate. */
class BlockPuzzleView(context: Context, private val mode: String = "classic", private val onHome: () -> Unit) : View(context) {
    private data class Piece(val cells: List<Pair<Int, Int>>)
    private val prefs = context.getSharedPreferences("classicblocks_block_puzzle", Context.MODE_PRIVATE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val board = Array(10) { BooleanArray(10) }
    private var pieces = mutableListOf<Piece?>()
    private var score = 0
    private var best = prefs.getInt("best_$mode", 0)
    private var currentLevel = prefs.getInt("unlocked_level", 1).coerceIn(1, 50)
    private var clearedLines = 0
    private var levelComplete = false
    private var startedAt = 0L
    private var timeExpired = false
    private val timeLimitMs = 120_000L
    private var selected = -1
    private var gameOver = false
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var dragX = 0f
    private var dragY = 0f
    private var boardRect = RectF()
    private var cell = 0f
    private val trayRects = Array(3) { RectF() }
    private val homeRect = RectF()
    private val restartRect = RectF()
    private val continueRect = RectF()
    private var preview: Pair<Int, Int>? = null
    private val d = resources.displayMetrics.density
    private val gap get() = max(2f * d, cell * .055f)
    private val shapes = listOf(
        listOf(0 to 0), listOf(0 to 0, 0 to 1),
        listOf(0 to 0, 0 to 1, 0 to 2), listOf(0 to 0, 1 to 0, 1 to 1),
        listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1),
        listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0),
        listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3),
        listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1),
        listOf(0 to 1, 1 to 1, 2 to 0, 2 to 1),
        listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1),
        listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2),
        listOf(0 to 0, 0 to 1, 1 to 1, 1 to 2),
        listOf(0 to 1, 0 to 2, 1 to 0, 1 to 1),
        listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2),
        listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1, 2 to 1),
        listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2, 2 to 1),
        listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3, 1 to 0),
        listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 3 to 1)
    )

    init { isClickable = true; newGame() }

    private fun newGame() {
        for (r in 0..9) board[r].fill(false)
        score = 0; selected = -1; gameOver = false; dragging = false; levelComplete = false; timeExpired = false; clearedLines = 0
        startedAt = SystemClock.elapsedRealtime()
        best = prefs.getInt("best_$mode", 0)
        pieces = MutableList(3) { randomPiece() }
        invalidate()
    }

    private fun randomPiece() = Piece(shapes[Random.nextInt(shapes.size)])

    private fun levelTarget() = 2 + (currentLevel - 1) / 5
    private fun remainingSeconds(): Int = ((timeLimitMs - (SystemClock.elapsedRealtime() - startedAt)).coerceAtLeast(0L) / 1000L).toInt()

    private fun dims(piece: Piece): Pair<Int, Int> =
        (piece.cells.maxOf { it.first } + 1) to (piece.cells.maxOf { it.second } + 1)

    private fun fits(piece: Piece, row: Int, col: Int): Boolean =
        piece.cells.all { (r, c) -> row + r in 0..9 && col + c in 0..9 && !board[row + r][col + c] }

    private fun hasAnyMove(): Boolean = pieces.filterNotNull().any { p ->
        (0..9).any { r -> (0..9).any { c -> fits(p, r, c) } }
    }

    private fun place(index: Int, row: Int, col: Int) {
        val piece = pieces.getOrNull(index) ?: return
        if (gameOver || !fits(piece, row, col)) return
        piece.cells.forEach { (r, c) -> board[row + r][col + c] = true }
        score += piece.cells.size
        val fullRows = (0..9).filter { r -> (0..9).all { c -> board[r][c] } }
        val fullCols = (0..9).filter { c -> (0..9).all { r -> board[r][c] } }
        fullRows.forEach { r -> for (c in 0..9) board[r][c] = false }
        fullCols.forEach { c -> for (r in 0..9) board[r][c] = false }
        val cleared = fullRows.size + fullCols.size
        if (cleared > 0) score += cleared * 10 + max(0, cleared - 1) * 5
        clearedLines += cleared
        if (score > best) { best = score; prefs.edit().putInt("best_$mode", best).apply() }
        if (mode == "level" && clearedLines >= levelTarget()) levelComplete = true
        pieces[index] = null
        selected = -1
        if (pieces.all { it == null } && !levelComplete) pieces = MutableList(3) { randomPiece() }
        if (!levelComplete && !hasAnyMove()) gameOver = true
        invalidate()
    }

    private fun layout() {
        val w = width.toFloat(); val h = height.toFloat()
        val landscape = w > h
        val side = min(w, h)
        val topInfo = if (landscape) 62f * d else 78f * d
        if (landscape) {
            cell = min((h - 42f * d) / 10f, (w * .59f) / 10f).coerceAtLeast(8f * d)
            val size = cell * 10f
            boardRect = RectF(18f * d, (h - size) / 2f + 8f * d, 18f * d + size, (h - size) / 2f + 8f * d + size)
            val trayX = boardRect.right + 22f * d
            val trayW = w - trayX - 14f * d
            for (i in 0..2) trayRects[i] = RectF(trayX, 42f * d + i * (h - 58f * d) / 3f, trayX + trayW, 42f * d + (i + 1) * (h - 58f * d) / 3f - 8f * d)
            homeRect.set(trayX, h - 42f * d, trayX + trayW * .46f, h - 8f * d)
            restartRect.set(trayX + trayW * .54f, h - 42f * d, trayX + trayW, h - 8f * d)
            continueRect.set(trayX, h - 82f * d, trayX + trayW, h - 48f * d)
        } else {
            cell = min((w - 24f * d) / 10f, (h * .56f) / 10f).coerceAtLeast(8f * d)
            val size = cell * 10f
            boardRect = RectF((w - size) / 2f, topInfo, (w + size) / 2f, topInfo + size)
            val trayTop = boardRect.bottom + 25f * d
            val trayH = max(54f * d, h - trayTop - 65f * d)
            for (i in 0..2) trayRects[i] = RectF(10f * d + i * (w - 20f * d) / 3f, trayTop, 10f * d + (i + 1) * (w - 20f * d) / 3f - 7f * d, trayTop + trayH)
            homeRect.set(w * .18f, h - 43f * d, w * .47f, h - 9f * d)
            restartRect.set(w * .53f, h - 43f * d, w * .82f, h - 9f * d)
            continueRect.set(w * .2f, h - 82f * d, w * .8f, h - 48f * d)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas); canvas.drawColor(Color.BLACK); layout()
        val w = width.toFloat(); val h = height.toFloat()
        paint.color = Color.LTGRAY; paint.textAlign = Paint.Align.CENTER; paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        paint.textSize = min(w, h) * .065f
        canvas.drawText("方块拼图", if (w > h) w * .78f else w / 2f, if (w > h) 28f * d else 35f * d, paint)
        paint.textSize = 13f * d; paint.color = Color.GRAY
        val status = when (mode) { "level" -> "第$currentLevel/50关  消除 $clearedLines/${levelTarget()} 行"; "timed" -> "限时 ${remainingSeconds()}秒"; else -> "经典无尽模式" }
        canvas.drawText("$status  SCORE $score  BEST $best", if (w > h) w * .78f else w / 2f, if (w > h) 46f * d else 57f * d, paint)

        paint.color = Color.rgb(25,25,25); canvas.drawRoundRect(boardRect, 7f*d, 7f*d, paint)
        for (r in 0..9) for (c in 0..9) {
            val x = boardRect.left + c * cell; val y = boardRect.top + r * cell
            val rect = RectF(x + gap/2, y + gap/2, x + cell - gap/2, y + cell - gap/2)
            paint.color = if (board[r][c]) Color.rgb(205,205,205) else Color.rgb(48,48,48)
            canvas.drawRoundRect(rect, 3f*d, 3f*d, paint)
            if (board[r][c]) { paint.color = Color.rgb(235,235,235); paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f*d; canvas.drawRoundRect(rect,3f*d,3f*d,paint); paint.style=Paint.Style.FILL }
        }

        for (i in 0..2) {
            val box = trayRects[i]
            paint.color = if (selected == i) Color.rgb(65,65,65) else Color.rgb(18,18,18)
            canvas.drawRoundRect(box, 8f*d, 8f*d, paint)
            paint.color = if (selected == i) Color.LTGRAY else Color.DKGRAY
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.2f*d; canvas.drawRoundRect(box,8f*d,8f*d,paint); paint.style=Paint.Style.FILL
            val piece = pieces[i] ?: continue
            if (dragging && selected == i) continue
            drawPiece(canvas, piece, box, false)
        }

        if (dragging && selected >= 0) {
            val p = pieces[selected]
            if (p != null) {
                val (rows, cols) = dims(p)
                val unit = min(cell * .78f, 27f*d)
                val left = dragX - cols*unit/2f; val top = dragY - rows*unit/2f
                p.cells.forEach { (r,c) -> val rect=RectF(left+c*unit+1f*d,top+r*unit+1f*d,left+(c+1)*unit-1f*d,top+(r+1)*unit-1f*d); paint.color=Color.LTGRAY; canvas.drawRoundRect(rect,4f*d,4f*d,paint) }
            }
        }
        drawButton(canvas, homeRect, "返回")
        drawButton(canvas, restartRect, "重开")
        if (levelComplete) drawButton(canvas, continueRect, if (currentLevel >= 50) "完成50关" else "下一关")
        if (mode == "timed" && !gameOver && remainingSeconds() <= 0) { timeExpired = true; gameOver = true }
        if (mode == "timed" && !gameOver) postInvalidateDelayed(250)
        if (gameOver || levelComplete) {
            paint.color = 0x99000000.toInt(); canvas.drawRect(0f,0f,w,h,paint)
            paint.color = Color.WHITE; paint.textSize = 25f*d; paint.textAlign=Paint.Align.CENTER
            canvas.drawText(if (levelComplete) if (currentLevel >= 50) "恭喜通关50关！" else "本关完成！" else if (timeExpired) "时间到！" else "游戏结束",w/2f,h/2f-10f*d,paint)
            paint.textSize=15f*d; canvas.drawText(if (levelComplete) "目标完成：${levelTarget()}行" else "得分  $score",w/2f,h/2f+20f*d,paint)
        }
    }

    private fun drawPiece(canvas: Canvas, piece: Piece, box: RectF, ghost: Boolean) {
        val (rows, cols) = dims(piece)
        val unit = min(min(box.width()/(cols+1.2f), box.height()/(rows+1.2f)), 27f*d)
        val totalW=cols*unit; val totalH=rows*unit
        val left=box.centerX()-totalW/2f; val top=box.centerY()-totalH/2f
        piece.cells.forEach { (r,c) ->
            val rect=RectF(left+c*unit+1f*d,top+r*unit+1f*d,left+(c+1)*unit-1f*d,top+(r+1)*unit-1f*d)
            paint.color=if(ghost) Color.GRAY else Color.LTGRAY; canvas.drawRoundRect(rect,4f*d,4f*d,paint)
        }
    }

    private fun drawButton(canvas: Canvas, rect: RectF, label: String) {
        paint.color=Color.rgb(24,24,24);canvas.drawRoundRect(rect,7f*d,7f*d,paint)
        paint.color=Color.LTGRAY;paint.style=Paint.Style.STROKE;paint.strokeWidth=1.2f*d;canvas.drawRoundRect(rect,7f*d,7f*d,paint);paint.style=Paint.Style.FILL
        paint.textAlign=Paint.Align.CENTER;paint.textSize=14f*d;paint.color=Color.LTGRAY
        canvas.drawText(label,rect.centerX(),rect.centerY()+5f*d,paint)
    }

    private fun boardCell(x: Float, y: Float): Pair<Int,Int>? {
        if (!boardRect.contains(x,y)) return null
        val c=floor((x-boardRect.left)/cell).toInt();val r=floor((y-boardRect.top)/cell).toInt()
        return if(r in 0..9&&c in 0..9) r to c else null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when(event.action) {
            MotionEvent.ACTION_DOWN -> {
                downX=event.x;downY=event.y;dragX=event.x;dragY=event.y;dragging=false
                if (homeRect.contains(event.x,event.y)||restartRect.contains(event.x,event.y)||continueRect.contains(event.x,event.y)) return true
                for(i in 0..2) if(trayRects[i].contains(event.x,event.y)&&pieces[i]!=null) { selected=i;dragging=true;invalidate();return true }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if(selected>=0&&pieces[selected]!=null) { dragging=true;dragX=event.x;dragY=event.y;invalidate() }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if(homeRect.contains(downX,downY)){onHome();return true}
                if(restartRect.contains(downX,downY)){newGame();return true}
                if(continueRect.contains(downX,downY) && levelComplete) {
                    if (currentLevel < 50) { currentLevel++; prefs.edit().putInt("unlocked_level", currentLevel).apply(); newGame() } else onHome()
                    return true
                }
                if(mode == "timed" && remainingSeconds() <= 0) { timeExpired = true; gameOver = true; invalidate() }
                if(gameOver || levelComplete)return true
                if(selected>=0&&pieces[selected]!=null) {
                    val cellPos=boardCell(event.x,event.y)
                    if(cellPos!=null) {
                        val p=pieces[selected]!!
                        val (rows,cols)=dims(p)
                        val offsetC=cols/2;val offsetR=rows/2
                        val row=(cellPos.first-offsetR).coerceIn(0,9)
                        val col=(cellPos.second-offsetC).coerceIn(0,9)
                        if(fits(p,row,col)) place(selected,row,col)
                    } else if(!trayRects[selected].contains(event.x,event.y)) { selected=-1 }
                } else {
                    trayRects.forEachIndexed { i,r -> if(r.contains(event.x,event.y)&&pieces[i]!=null) selected=i }
                    val pos=boardCell(event.x,event.y)
                    if(pos!=null&&selected>=0) {
                        val p=pieces[selected]!!;val (rows,cols)=dims(p)
                        val row=(pos.first-rows/2).coerceIn(0,9);val col=(pos.second-cols/2).coerceIn(0,9)
                        if(fits(p,row,col)) place(selected,row,col)
                    }
                }
                dragging=false;invalidate();return true
            }
        }
        return true
    }
}
