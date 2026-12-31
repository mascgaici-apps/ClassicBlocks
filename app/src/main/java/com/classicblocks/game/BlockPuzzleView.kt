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
class BlockPuzzleView(context: Context, private val mode: String = "classic", private val difficulty: String = "normal", private val onHome: () -> Unit) : View(context) {
    private data class Piece(val cells: List<Pair<Int, Int>>)
    private val prefs = context.getSharedPreferences("classicblocks_block_puzzle", Context.MODE_PRIVATE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val board = Array(10) { BooleanArray(10) }
    private var pieces = mutableListOf<Piece?>()
    private var score = 0
    private var best = prefs.getInt("best_$mode", 0)
    private var currentLevel = prefs.getInt("unlocked_level", 1).coerceIn(1, 50)
    private var clearedLines = 0
    private var placementsSinceClear = 0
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
    // Keep the exact point grabbed inside the piece attached to the finger.
    private var dragAnchorX = 0.5f
    private var dragAnchorY = 0.5f
    private var boardRect = RectF()
    private var trayGroupRect = RectF()
    private var cell = 0f
    private val trayRects = Array(3) { RectF() }
    private var layoutProfile = "inner"
    private var editingLayout = false
    private var movingLayoutPart = ""
    private var layoutOffsetX = 0f
    private var layoutOffsetY = 0f
    private var resizingLayoutPart = ""
    private var pinchStartDistance = 0f
    private var pinchStartScale = 1f
    private val settingsRect = RectF()
    private val finishLayoutRect = RectF()
    private val resetLayoutRect = RectF()
    private val homeRect = RectF()
    private val restartRect = RectF()
    private val continueRect = RectF()
    private var preview: Pair<Int, Int>? = null
    // Two visible flashes (on/off twice), matching the Tetris line-clear cadence.
    private var clearingRows = IntArray(0)
    private var clearingCols = IntArray(0)
    private var lineClearActive = false
    private var lineClearPhase = 0
    private var clearingPieceIndex = -1
    private val lineClearAnimator = object : Runnable {
        override fun run() {
            if (!lineClearActive) return
            lineClearPhase++
            if (lineClearPhase >= 4) {
                completeLineClear()
            } else {
                invalidate()
                postDelayed(this, 85L)
            }
        }
    }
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
        listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 3 to 1),
        // Regular beginner-friendly six-cell and nine-cell pieces.
        listOf(0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2),
        listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1, 2 to 0, 2 to 1),
        (0..2).flatMap { r -> (0..2).map { c -> r to c } },
        listOf(0 to 0, 1 to 0, 2 to 0),
        listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3, 0 to 4),
        listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0)
    )

    init { isClickable = true; newGame() }

    private fun newGame() {
        for (r in 0..9) board[r].fill(false)
        score = 0; selected = -1; gameOver = false; dragging = false; levelComplete = false; timeExpired = false; clearedLines = 0
        placementsSinceClear = 0
        startedAt = SystemClock.elapsedRealtime()
        best = prefs.getInt("best_$mode", 0)
        pieces = MutableList(3) { randomPiece() }
        invalidate()
    }

    // Difficulty is based on piece geometry, never on changing the 10x10 board.
    // Beginner pieces include several recognizable small polyominoes (L, corner,
    // T and zig-zag forms), not just straight bars and solid rectangles.
    private val simpleShapeIndexes = listOf(
        0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12,
        18, 19, 20, 21, 22, 23
    )
    // Normal adds larger, more demanding five-cell combinations.
    private val normalShapeIndexes = simpleShapeIndexes + listOf(13, 14, 15, 16, 17)
    // Use the complete shape set verified in classic hard-mode play.
    // Random piece size follows board pressure; it does not search for a shape that fits a particular gap.
    private fun randomPiece(): Piece {
        val occupied = board.sumOf { row -> row.count { it } }
        val ratio = occupied / 100f
        val maxCells = when {
            ratio >= .82f -> 3
            ratio >= .70f -> 4
            ratio >= .56f -> 5
            ratio >= .42f -> 6
            placementsSinceClear >= 7 -> 4
            placementsSinceClear >= 5 -> 5
            else -> 9
        }
        val candidates = shapes.filter { it.size <= maxCells }
        return Piece((candidates.ifEmpty { shapes.filter { it.size <= 3 } }).random())
    }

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
        if (gameOver || lineClearActive || !fits(piece, row, col)) return
        piece.cells.forEach { (r, c) -> board[row + r][col + c] = true }
        val fullRows = (0..9).filter { r -> (0..9).all { c -> board[r][c] } }
        val fullCols = (0..9).filter { c -> (0..9).all { r -> board[r][c] } }
        if (fullRows.isNotEmpty() || fullCols.isNotEmpty()) {
            clearingRows = fullRows.toIntArray()
            clearingCols = fullCols.toIntArray()
            clearingPieceIndex = index
            lineClearActive = true
            lineClearPhase = 0
            invalidate()
            postDelayed(lineClearAnimator, 85L)
        } else {
            finishPlacement(index, 0)
        }
    }

    private fun completeLineClear() {
        clearingRows.forEach { r -> for (c in 0..9) board[r][c] = false }
        clearingCols.forEach { c -> for (r in 0..9) board[r][c] = false }
        val cleared = clearingRows.size + clearingCols.size
        val index = clearingPieceIndex
        clearingRows = IntArray(0)
        clearingCols = IntArray(0)
        clearingPieceIndex = -1
        lineClearActive = false
        lineClearPhase = 0
        finishPlacement(index, cleared)
        invalidate()
    }

    private fun finishPlacement(index: Int, cleared: Int) {
        val piece = pieces.getOrNull(index) ?: return
        score += piece.cells.size
        if (cleared > 0) score += cleared * 10 + max(0, cleared - 1) * 5
        clearedLines += cleared
        placementsSinceClear = if (cleared > 0) 0 else placementsSinceClear + 1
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
        val ratio = w / h.coerceAtLeast(1f)
        val cover = ratio in .78f..1.45f
        layoutProfile = if (cover) "cover" else "inner"
        if (cover) {
            // Cover screen: board above and pieces below, ideal for one-thumb dragging.
            // Slightly enlarge the cover board so the landing preview is easier to read.
            cell = (min((w - 14f*d)/10f, (h*.64f)/10f) * prefs.getFloat("cover_board_scale",1f).coerceIn(.72f,1.35f)).coerceAtLeast(6f*d)
            val defaultLeft = (w-cell*10f)/2f
            val defaultTop = h*.055f
            val boardCx = prefs.getFloat("cover_board_x",.5f)*w
            val boardCy = prefs.getFloat("cover_board_y",(defaultTop+cell*5f)/h)*h
            val bl = if(prefs.contains("cover_board_x")) boardCx-cell*5f else defaultLeft
            val bt = if(prefs.contains("cover_board_y")) boardCy-cell*5f else defaultTop
            boardRect = RectF(bl,bt,bl+cell*10f,bt+cell*10f)
            val scale = prefs.getFloat("cover_tray_scale",1f).coerceIn(.65f,1.5f)
            // Slightly smaller tray pieces leave a comfortable thumb travel zone.
            val gw=(w-24f*d)*scale; val gh=h*.16f*scale
            val gcx=prefs.getFloat("cover_tray_x",.5f)*w; val gcy=prefs.getFloat("cover_tray_y",.825f)*h
            trayGroupRect=RectF(gcx-gw/2f,gcy-gh/2f,gcx+gw/2f,gcy+gh/2f)
            for(i in 0..2){val sw=gw/3f;trayRects[i]=RectF(trayGroupRect.left+i*sw+2f*d,trayGroupRect.top,trayGroupRect.left+(i+1)*sw-2f*d,trayGroupRect.bottom)}
            settingsRect.set(w*.79f,h*.018f,w*.98f,h*.075f)
            finishLayoutRect.set(w*.57f,h*.018f,w*.77f,h*.075f)
            resetLayoutRect.set(w*.78f,h*.085f,w*.98f,h*.14f)
            homeRect.set(w*.16f,h*.925f,w*.46f,h*.975f)
            restartRect.set(w*.54f,h*.925f,w*.84f,h*.975f)
            continueRect.set(w*.2f,h*.875f,w*.8f,h*.92f)
        } else if (landscape) {
            cell = min((h - 42f * d) / 10f, (w * .63f) / 10f).coerceAtLeast(8f * d)
            val size = cell * 10f
            boardRect = RectF(18f * d, (h - size) / 2f + 8f * d, 18f * d + size, (h - size) / 2f + 8f * d + size)
            val trayX = boardRect.right + 22f * d
            val trayW = w - trayX - 14f * d
            for (i in 0..2) trayRects[i] = RectF(trayX, 42f * d + i * (h - 58f * d) / 3f, trayX + trayW, 42f * d + (i + 1) * (h - 58f * d) / 3f - 8f * d)
            trayGroupRect = RectF(trayX,42f*d,trayX+trayW,h-48f*d)
            homeRect.set(trayX, h - 42f * d, trayX + trayW * .46f, h - 8f * d)
            restartRect.set(trayX + trayW * .54f, h - 42f * d, trayX + trayW, h - 8f * d)
            continueRect.set(trayX, h - 82f * d, trayX + trayW, h - 48f * d)
        } else {
            cell = min((w - 14f * d) / 10f, (h * .46f) / 10f).coerceAtLeast(8f * d)
            val size = cell * 10f
            // Keep the playfield around the vertical center on the inner portrait display.
            val boardTop = ((h - size) / 2f - 8f * d).coerceAtLeast(70f * d)
            boardRect = RectF((w - size) / 2f, boardTop, (w + size) / 2f, boardTop + size)
            val trayTop = boardRect.bottom + 14f * d
            val trayBottom = h - 88f * d
            val trayH = max(48f * d, trayBottom - trayTop)
            for (i in 0..2) trayRects[i] = RectF(8f * d + i * (w - 16f * d) / 3f, trayTop, 8f * d + (i + 1) * (w - 16f * d) / 3f - 4f * d, trayTop + trayH)
            trayGroupRect = RectF(8f*d,trayTop,w-8f*d,trayTop+trayH)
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
        val status = when (mode) { "level" -> "第$currentLevel/50关  消除 $clearedLines/${levelTarget()} 行"; "timed" -> "限时 ${remainingSeconds()}秒"; else -> "经典模式" }
        canvas.drawText("$status  SCORE $score  BEST $best", if (w > h) w * .78f else w / 2f, if (w > h) 46f * d else 57f * d, paint)

        paint.color = Color.rgb(25,25,25); canvas.drawRoundRect(boardRect, 7f*d, 7f*d, paint)
        for (r in 0..9) for (c in 0..9) {
            val x = boardRect.left + c * cell; val y = boardRect.top + r * cell
            val rect = RectF(x, y, x + cell, y + cell)
            if (board[r][c]) drawBlockCell(canvas, rect, false)
            else { paint.color = Color.rgb(48,48,48); canvas.drawRoundRect(rect, 3f*d, 3f*d, paint) }
        }
        // Flash completed rows and columns twice before removing them.
        if (lineClearActive && lineClearPhase % 2 == 0) {
            paint.color = Color.WHITE
            paint.alpha = 235
            clearingRows.forEach { r ->
                val top = boardRect.top + r * cell
                canvas.drawRect(boardRect.left, top, boardRect.right, top + cell, paint)
            }
            clearingCols.forEach { c ->
                val left = boardRect.left + c * cell
                canvas.drawRect(left, boardRect.top, left + cell, boardRect.bottom, paint)
            }
            paint.alpha = 255
        }
        if (lineClearActive) postInvalidateDelayed(85L)
        if (layoutProfile == "cover") {
            drawButton(canvas,settingsRect,if(editingLayout) "布局中" else "布局")
            if(editingLayout){
                drawButton(canvas,finishLayoutRect,"完成"); drawButton(canvas,resetLayoutRect,"恢复默认")
                paint.color=Color.LTGRAY;paint.textAlign=Paint.Align.CENTER;paint.textSize=11f*d
                canvas.drawText("拖动棋盘或下方方块区；双指缩放",w/2f,h*.155f,paint)
                paint.style=Paint.Style.STROKE;paint.strokeWidth=2f*d;paint.color=Color.LTGRAY
                canvas.drawRoundRect(boardRect,6f*d,6f*d,paint);canvas.drawRoundRect(trayGroupRect,6f*d,6f*d,paint);paint.style=Paint.Style.FILL
            }
        }

        for (i in 0..2) {
            val box = trayRects[i]
            val piece = pieces[i] ?: continue
            if (dragging && selected == i) continue
            // Three free-floating previews: no enclosing cards or frames.
            drawPiece(canvas, piece, box, false, selected == i)
            if (selected == i && !dragging) {
                paint.color = Color.LTGRAY
                val markerY = box.bottom - 2f*d
                canvas.drawRect(box.centerX() - 9f*d, markerY, box.centerX() + 9f*d, markerY + 2f*d, paint)
            }
        }

        // Show the exact landing footprint on the board whenever the current
        // finger position maps to a legal placement. This is the same origin
        // used on release, so the preview and committed result cannot diverge.
        if (dragging && selected >= 0) {
            val p = pieces.getOrNull(selected)
            val landing = preview
            if (p != null && landing != null && fits(p, landing.first, landing.second)) {
                p.cells.forEach { (r,c) ->
                    val x = boardRect.left + (landing.second + c) * cell
                    val y = boardRect.top + (landing.first + r) * cell
                    val rect = RectF(x + gap/2, y + gap/2, x + cell - gap/2, y + cell - gap/2)
                    drawBlockCell(canvas, rect, true)
                }
            }
            // Keep the selected piece attached to the finger while the board
            // ghost communicates exactly where it will land.
            if (p != null) {
                val (rows, cols) = dims(p)
                val unit = cell * .96f
                val (left, top) = BlockPuzzleDragGeometry.floatingOrigin(
                    dragX, dragY, rows, cols, unit, dragAnchorX, dragAnchorY
                )
                p.cells.forEach { (r,c) ->
                    val rect=RectF(left+c*unit,top+r*unit,left+(c+1)*unit,top+(r+1)*unit)
                    drawBlockCell(canvas, rect, true)
                }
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

    private fun drawPiece(canvas: Canvas, piece: Piece, box: RectF, ghost: Boolean, highlighted: Boolean = false) {
        val (rows, cols) = dims(piece)
        val unit = min(min(box.width()/(cols+1.0f), box.height()/(rows+1.0f)), 20f*d)
        val totalW=cols*unit; val totalH=rows*unit
        val left=box.centerX()-totalW/2f; val top=box.centerY()-totalH/2f
        piece.cells.forEach { (r,c) ->
            val rect=RectF(left+c*unit,top+r*unit,left+(c+1)*unit,top+(r+1)*unit)
            drawBlockCell(canvas, rect, ghost, highlighted)
        }
    }

    /** Match TetrisView's recessed LCD block: pale rim, gray channel, black center. */
    /** Pixel geometry copied directly from TetrisView.drawBlock(). */
    private fun drawBlockCell(canvas: Canvas, rect: RectF, ghost: Boolean, highlighted: Boolean = false) {
        val size = min(rect.width(), rect.height()).coerceAtLeast(1f)
        // Landing ghost remains translucent so the existing board is visible beneath it.
        paint.alpha = if (ghost) 150 else 255
        val inset = max(0.8f, size * .075f)
        val outer = RectF(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
        val radius = max(1f, size * .08f)

        // Same pale-gray raised rim, dark-gray channel and black recessed center
        // as the original Tetris game. Do not add another density-scaled inset.
        paint.color = Color.rgb(175, 175, 175)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(outer, radius, radius, paint)

        val channelInset = max(1f, size * .16f)
        val channel = RectF(outer.left + channelInset, outer.top + channelInset,
            outer.right - channelInset, outer.bottom - channelInset)
        paint.color = Color.rgb(88, 88, 88)
        canvas.drawRoundRect(channel, radius * .55f, radius * .55f, paint)

        val centerInset = max(1f, size * .23f)
        val center = RectF(outer.left + centerInset, outer.top + centerInset,
            outer.right - centerInset, outer.bottom - centerInset)
        paint.color = Color.BLACK
        canvas.drawRoundRect(center, radius * .35f, radius * .35f, paint)

        paint.color = Color.rgb(175, 175, 175)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(0.45f, size * .018f)
        val detail = RectF(center.left + size * .035f, center.top + size * .035f,
            center.right - size * .035f, center.bottom - size * .035f)
        if (detail.width() > 1f && detail.height() > 1f) {
            canvas.drawRoundRect(detail, radius * .22f, radius * .22f, paint)
        }
        paint.style = Paint.Style.FILL
        paint.alpha = 255
    }

    private fun drawButton(canvas: Canvas, rect: RectF, label: String) {
        paint.color=Color.rgb(24,24,24);canvas.drawRoundRect(rect,7f*d,7f*d,paint)
        paint.color=Color.LTGRAY;paint.style=Paint.Style.STROKE;paint.strokeWidth=1.2f*d;canvas.drawRoundRect(rect,7f*d,7f*d,paint);paint.style=Paint.Style.FILL
        paint.textAlign=Paint.Align.CENTER;paint.textSize=14f*d;paint.color=Color.LTGRAY
        canvas.drawText(label,rect.centerX(),rect.centerY()+5f*d,paint)
    }

    private fun boardCell(x: Float, y: Float): Pair<Int,Int>? {
        // Start showing a legal landing ghost before the finger reaches the board.
        // A two-cell approach margin makes placement feel less exacting on the small cover display.
        val margin = cell * 2.4f
        if (x < boardRect.left - margin || x > boardRect.right + margin ||
            y < boardRect.top - margin || y > boardRect.bottom + margin) return null
        val c=floor((x-boardRect.left)/cell).toInt().coerceIn(0,9)
        val r=floor((y-boardRect.top)/cell).toInt().coerceIn(0,9)
        return r to c
    }

    // Convert the finger's target cell into a legal top-left origin. Clamp by the
    // complete piece dimensions, not by the board's last cell, so edge placements
    // that genuinely fit are never rejected just because the shape is wider/taller.
    private fun placementOrigin(piece: Piece, target: Pair<Int,Int>): Pair<Int,Int> {
        val (rows, cols) = dims(piece)
        val row = (target.first - rows/2).coerceIn(0, 10-rows)
        val col = (target.second - cols/2).coerceIn(0, 10-cols)
        return row to col
    }

    private fun updateLandingPreview(x: Float, y: Float) {
        val piece = pieces.getOrNull(selected)
        if (piece == null) { preview = null; return }
        val (rows, cols) = dims(piece)
        val dragUnit = cell * .96f
        val (centerX, centerY) = BlockPuzzleDragGeometry.previewCenter(
            x, y, rows, cols, dragUnit, dragAnchorX, dragAnchorY
        )
        preview = BlockPuzzleDragGeometry.snapToLegalOrigin(
            centerX, centerY, boardRect.left, boardRect.top, cell,
            rows, cols, preview
        ) { row, col -> fits(piece, row, col) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if(layoutProfile=="cover" && editingLayout){
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    movingLayoutPart=when{boardRect.contains(event.x,event.y)->"board";trayGroupRect.contains(event.x,event.y)->"tray";else->""}
                    val r=if(movingLayoutPart=="board")boardRect else trayGroupRect
                    layoutOffsetX=event.x-r.centerX();layoutOffsetY=event.y-r.centerY();return true
                }
                MotionEvent.ACTION_POINTER_DOWN->{
                    if(movingLayoutPart.isNotEmpty()&&event.pointerCount>=2){val dx=event.getX(0)-event.getX(1);val dy=event.getY(0)-event.getY(1);pinchStartDistance=kotlin.math.sqrt(dx*dx+dy*dy).coerceAtLeast(1f);val key=if(movingLayoutPart=="board")"cover_board_scale" else "cover_tray_scale";pinchStartScale=prefs.getFloat(key,1f);resizingLayoutPart=movingLayoutPart;movingLayoutPart=""};return true
                }
                MotionEvent.ACTION_MOVE->{
                    if(resizingLayoutPart.isNotEmpty()&&event.pointerCount>=2){val dx=event.getX(0)-event.getX(1);val dy=event.getY(0)-event.getY(1);val scale=(pinchStartScale*kotlin.math.sqrt(dx*dx+dy*dy)/pinchStartDistance).coerceIn(.65f,1.5f);val key=if(resizingLayoutPart=="board")"cover_board_scale" else "cover_tray_scale";prefs.edit().putFloat(key,scale).apply()}
                    else if(movingLayoutPart.isNotEmpty()){val x=(event.x-layoutOffsetX).coerceIn(10f*d,width-10f*d);val y=(event.y-layoutOffsetY).coerceIn(45f*d,height-25f*d);val prefix=if(movingLayoutPart=="board")"cover_board" else "cover_tray";prefs.edit().putFloat(prefix+"_x",x/width.coerceAtLeast(1)).putFloat(prefix+"_y",y/height.coerceAtLeast(1)).apply()}
                    postInvalidateOnAnimation();return true
                }
                MotionEvent.ACTION_UP->{
                    if(finishLayoutRect.contains(event.x,event.y))editingLayout=false
                    else if(resetLayoutRect.contains(event.x,event.y)){prefs.edit().remove("cover_board_x").remove("cover_board_y").remove("cover_board_scale").remove("cover_tray_x").remove("cover_tray_y").remove("cover_tray_scale").apply()}
                    else if(settingsRect.contains(event.x,event.y))editingLayout=false
                    movingLayoutPart="";resizingLayoutPart="";invalidate();return true
                }
                MotionEvent.ACTION_POINTER_UP->{resizingLayoutPart="";return true}
                MotionEvent.ACTION_CANCEL->{movingLayoutPart="";resizingLayoutPart="";invalidate();return true}
            };return true
        }
        when(event.action) {
            MotionEvent.ACTION_DOWN -> {
                if (lineClearActive) return true
                downX=event.x;downY=event.y;dragX=event.x;dragY=event.y;dragging=false;preview=null
                if (homeRect.contains(event.x,event.y)||restartRect.contains(event.x,event.y)||continueRect.contains(event.x,event.y)) return true
                for(i in 0..2) if(trayRects[i].contains(event.x,event.y)&&pieces[i]!=null) {
                    selected=i
                    val piece=pieces[i]!!
                    val box=trayRects[i]
                    val (rows,cols)=dims(piece)
                    val trayUnit=min(min(box.width()/(cols+1.0f),box.height()/(rows+1.0f)),27f*d)
                    val pieceLeft=box.centerX()-cols*trayUnit/2f
                    val pieceTop=box.centerY()-rows*trayUnit/2f
                    // Both regular modes use the exact same grab point as stage mode.
                    val anchor = BlockPuzzleDragGeometry.grabAnchor(piece.cells)
                    dragAnchorX = anchor.first
                    dragAnchorY = anchor.second
                    dragging=true
                    updateLandingPreview(event.x,event.y)
                    postInvalidateOnAnimation()
                    return true
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if(selected>=0&&pieces[selected]!=null) {
                    // Follow every motion sample; avoid waiting for a large drag threshold.
                    dragging=true
                    dragX=event.x;dragY=event.y
                    updateLandingPreview(event.x,event.y)
                    postInvalidateOnAnimation()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if(layoutProfile=="cover" && settingsRect.contains(downX,downY)){editingLayout=true;selected=-1;dragging=false;invalidate();return true}
                if(homeRect.contains(downX,downY)){onHome();return true}
                if(restartRect.contains(downX,downY)){newGame();return true}
                if(continueRect.contains(downX,downY) && levelComplete) {
                    if (currentLevel < 50) { currentLevel++; prefs.edit().putInt("unlocked_level", currentLevel).apply(); newGame() } else onHome()
                    return true
                }
                if(mode == "timed" && remainingSeconds() <= 0) { timeExpired = true; gameOver = true; invalidate() }
                if(gameOver || levelComplete)return true
                if(selected>=0&&pieces[selected]!=null) {
                    // Refresh once with ACTION_UP coordinates, then commit the
                    // exact same legal landing origin that was previewed.
                    updateLandingPreview(event.x,event.y)
                    val landing=preview
                    if(landing!=null) place(selected,landing.first,landing.second)
                    else if(!trayRects[selected].contains(event.x,event.y)) { selected=-1 }
                } else {
                    trayRects.forEachIndexed { i,r -> if(r.contains(event.x,event.y)&&pieces[i]!=null) selected=i }
                    val pos=boardCell(event.x,event.y)
                    if(pos!=null&&selected>=0) {
                        val p=pieces[selected]!!
                        val (row,col)=placementOrigin(p,pos)
                        if(fits(p,row,col)) place(selected,row,col)
                    }
                }
                dragging=false;preview=null;invalidate();return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging=false
                preview=null
                selected=-1
                invalidate()
                return true
            }
        }
        return true
    }
}
