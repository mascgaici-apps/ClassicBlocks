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
    private val gray = Color.rgb(175, 175, 175)
    private val midGray = Color.rgb(88, 88, 88)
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
    private var selectRect = RectF()
    private var downRect = RectF()
    private var leftRect = RectF()
    private var rotateRect = RectF()
    private var rightRect = RectF()
    private var upRect = RectF()
    private var speedRect = RectF()
    private var menuRect = RectF()
    private var settingsOpen = false
    private var settingsPanelRect = RectF()
    private var settingsCloseRect = RectF()
    private var settingsRestartRect = RectF()
    private var sideToggleRect = RectF()
    private var layoutModeRect = RectF()
    private var controlEditDoneRect = RectF()
    private var controlDragRects = Array(16) { RectF() }
    private val controlCentersX = FloatArray(16)
    private val controlCentersY = FloatArray(16)
    private var draggingControl = -1
    private var resizingControl = -1
    private var pinchStartDistance = 0f
    private var pinchStartScale = 1f
    private var dragOffsetX = 0f
    private var dragOffsetY = 0f
    private var customControlEdit = false
    private var difficultyRects = Array(3) { RectF() }
    private var controlsOnLeft = false
    private var activeLayoutProfile = ""

    // Cover and inner screens have independent geometry preferences.
    private fun layoutProfile(): String {
        val ratio = width.toFloat() / height.coerceAtLeast(1)
        return if (ratio in 0.78f..1.22f) "cover" else "inner"
    }
    private fun layoutPrefKey(key: String) = layoutProfile() + "_" + key
    private fun layoutPrefs() = context.getSharedPreferences("game", Context.MODE_PRIVATE)
    private var difficulty = context.getSharedPreferences("game", Context.MODE_PRIVATE).getInt("difficulty", 1).coerceIn(0, 2)
    private var boardTouchActive = false
    private var boardTouchMoved = false
    private var boardTouchHitsPiece = false
    private var boardTouchRotated = false
    private var boardDragRect = RectF()
    private var downHeld = false
    private var heldHorizontal = 0
    // Cells stacked above the visible top edge are retained for hidden left-side stacking.
    private val hiddenCells = mutableMapOf<Pair<Int, Int>, Int>()
    private var horizontalPressedAt = 0L
    private var horizontalRepeatedAt = 0L
    // Brief grounded grace period: allow a final lateral adjustment before locking.
    private var groundedSince = 0L
    private var lockDelayResets = 0
    private val lockDelayMs = 165L
    private val maxLockDelayResets = 8
    private var draggingSpeed = false
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var lastMoveAt = 0L
    private var tickerAttached = false
    private var clearingRows = IntArray(0)
    private var lineClearActive = false
    private var lineClearFlashOn = false
    private var lineClearPhase = 0

    private val lineClearAnimator = object : Runnable {
        override fun run() {
            if (!lineClearActive) return
            lineClearPhase++
            if (lineClearPhase >= 4) {
                completeLineClear()
            } else {
                lineClearFlashOn = lineClearPhase % 2 == 0
                invalidate()
                handler.postDelayed(this, 85L)
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (running && !lifecyclePaused && !gameOver && !lineClearActive) {
                val baseInterval = (1200L - (speed - 1) * 100L).coerceAtLeast(300L)
                val factor = doubleArrayOf(1.35, 1.0, 0.72)[difficulty]
                val interval = (baseInterval * factor).toLong().coerceAtLeast(180L)
                val now = System.currentTimeMillis()
                if (heldHorizontal != 0 && !lifecyclePaused && !gameOver) {
                    val heldFor = now - horizontalPressedAt
                    if (heldFor >= 190L && now - horizontalRepeatedAt >= 78L) {
                        if (moveSideways(heldHorizontal)) invalidate()
                        horizontalRepeatedAt = now
                    }
                }
                val threshold = if (downHeld) 55L else interval
                if (now - lastDrop >= threshold) {
                    if (move(0, 1)) {
                        groundedSince = 0L
                        lockDelayResets = 0
                    } else {
                        if (groundedSince == 0L) groundedSince = now
                        if (now - groundedSince >= lockDelayMs) {
                            lockPiece()
                            groundedSince = 0L
                            lockDelayResets = 0
                        }
                    }
                    lastDrop = now
                    invalidate()
                }
                // Keep the held direction active across a lock and the next spawn.
                // It is intentionally not cleared by lockPiece()/finishLockedPiece().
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
        heldHorizontal = 0
        draggingSpeed = false
        super.onDetachedFromWindow()
    }

    private fun valid(p: Piece, dx: Int = 0, dy: Int = 0, cells: Array<IntArray> = p.cells): Boolean =
        cells.all { c ->
            val x = p.x + c[0] + dx
            val y = p.y + c[1] + dy
            x in 0 until cols && y < rows &&
                (if (y < 0) hiddenCells[ x to y ] == null else board[y][x] == 0)
        }

    private fun move(dx: Int, dy: Int): Boolean {
        if (!valid(current, dx, dy)) return false
        current.x += dx
        current.y += dy
        return true
    }

    private fun moveSideways(dx: Int): Boolean {
        if (!move(dx, 0)) return false
        // A successful adjustment while grounded briefly renews the lock window,
        // with a cap so a player cannot stall a piece forever against a ledge.
        if (!valid(current, 0, 1) && groundedSince != 0L && lockDelayResets < maxLockDelayResets) {
            groundedSince = System.currentTimeMillis()
            lockDelayResets++
        }
        return true
    }

    private fun rotate() {
        if (current.type == 3) return

        // Rotate the piece, then try a small set of kick offsets. Besides the
        // usual horizontal wall-kicks, downward kicks let a vertical piece pass
        // through a narrow upper channel and rotate once a wider cavity opens
        // below it. Every candidate is checked against the settled board.
        val rotated = current.cells.map { intArrayOf(1 - it[1], it[0]) }.toTypedArray()
        val minX = rotated.minOf { it[0] }
        val minY = rotated.minOf { it[1] }
        rotated.forEach { it[0] -= minX; it[1] -= minY }

        val kicks = buildList {
            add(0 to 0)
            add(-1 to 0)
            add(1 to 0)
            add(-2 to 0)
            add(2 to 0)
            // Search progressively lower positions before trying wider
            // diagonal adjustments. This is the important cavity-entry case.
            for (down in 1..4) add(0 to down)
            for (down in 1..3) {
                add(-1 to down)
                add(1 to down)
            }
            add(-2 to 1)
            add(2 to 1)
            add(0 to -1)
            add(-1 to -1)
            add(1 to -1)
        }

        for ((kickX, kickY) in kicks) {
            if (valid(current, kickX, kickY, rotated)) {
                current.x += kickX
                current.y += kickY
                current.cells = rotated
                return
            }
        }
    }

    private fun lockPiece() {
        current.cells.forEach { c ->
            val x = current.x + c[0]
            val y = current.y + c[1]
            // Keep cells above the visible top edge as hidden stack data.
            // The left/right walls remain solid; only the top has a hidden extension.
            if (x in 0 until cols) {
                if (y in 0 until rows) board[y][x] = current.type + 1
                else if (y < 0) hiddenCells[x to y] = current.type + 1
            }
        }
        val fullRows = (0 until rows).filter { row -> board[row].all { it != 0 } }
        if (fullRows.isNotEmpty()) {
            startLineClear(fullRows)
        } else {
            finishLockedPiece(0)
        }
    }

    private fun startLineClear(fullRows: List<Int>) {
        handler.removeCallbacks(lineClearAnimator)
        clearingRows = fullRows.toIntArray()
        lineClearActive = true
        lineClearFlashOn = true
        lineClearPhase = 0
        invalidate()
        handler.postDelayed(lineClearAnimator, 85L)
    }

    private fun completeLineClear() {
        val removed = clearingRows.toSet()
        val remaining = (0 until rows).filter { it !in removed }.map { board[it].copyOf() }
        for (row in 0 until rows) board[row] = IntArray(cols)
        val firstRow = rows - remaining.size
        remaining.forEachIndexed { index, data -> board[firstRow + index] = data }
        val cleared = clearingRows.size
        // Rows above the visible field move down together with the visible stack.
        val shiftedHidden = hiddenCells.entries.map { (pos, value) -> (pos.first to (pos.second + cleared)) to value }
        hiddenCells.clear()
        shiftedHidden.forEach { (pos, value) ->
            if (pos.second < 0) hiddenCells[pos] = value
            else if (pos.second < rows && board[pos.second][pos.first] == 0) board[pos.second][pos.first] = value
        }
        clearingRows = IntArray(0)
        lineClearActive = false
        lineClearFlashOn = false
        finishLockedPiece(cleared)
        invalidate()
    }

    // When LEFT is still held as a piece locks, the next piece joins the
    // left-side stack from above the visible field instead of falling from center.
    // Starting above the highest hidden cell gives the piece room to descend even
    // after the stack has grown beyond the top border.
    private fun spawnNextPiece(type: Int): Piece {
        val next = Piece(type, shapes[type].map { it.copyOf() }.toTypedArray())
        if (heldHorizontal == -1) {
            next.x = 0
            val highestHiddenY = hiddenCells.keys.minOfOrNull { it.second } ?: 0
            next.y = minOf(-4, highestHiddenY - 4)
        }
        return next
    }

    private fun finishLockedPiece(cleared: Int) {
        if (cleared > 0) {
            score += intArrayOf(0, 100, 300, 500, 800)[cleared.coerceAtMost(4)]
            lines += cleared
        }
        if (score > high) {
            high = score
            context.getSharedPreferences("game", Context.MODE_PRIVATE).edit().putInt("high", high).apply()
        }
        current = spawnNextPiece(nextType)
        groundedSince = 0L
        lockDelayResets = 0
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
        hiddenCells.clear()
        groundedSince = 0L
        lockDelayResets = 0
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
        heldHorizontal = 0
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

    private fun openSettings() {
        running = false
        settingsOpen = true
        downHeld = false
        heldHorizontal = 0
        invalidate()
    }

    private fun drawSettingsPanel(canvas: Canvas, w: Float, h: Float) {
        val pw = w * .92f
        val ph = h * .58f
        settingsPanelRect = RectF((w-pw)/2f, (h-ph)/2f, (w+pw)/2f, (h+ph)/2f)
        paint.color = black
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(settingsPanelRect, 12f, 12f, paint)
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawRoundRect(settingsPanelRect, 12f, 12f, paint)
        val ts = (minOf(w,h)*.068f).coerceIn(20f,30f)
        text(canvas, "游戏设置", settingsPanelRect.centerX(), settingsPanelRect.top+ph*.14f, ts, Paint.Align.CENTER)
        val gap = pw*.035f
        val iw = (pw-gap*4f)/3f
        val iy = settingsPanelRect.top+ph*.24f
        val names = arrayOf("简单","普通","困难")
        for(i in 0..2){
            val r=RectF(settingsPanelRect.left+gap+i*(iw+gap),iy,settingsPanelRect.left+gap+i*(iw+gap)+iw,iy+ph*.16f)
            difficultyRects[i]=r
            paint.color=if(difficulty==i) gray else black
            paint.style=Paint.Style.FILL
            canvas.drawRoundRect(r,6f,6f,paint)
            paint.color=gray
            paint.style=Paint.Style.STROKE
            canvas.drawRoundRect(r,6f,6f,paint)
            text(canvas,names[i],r.centerX(),r.centerY()+ts*.2f,ts*.82f,Paint.Align.CENTER)
        }
        text(canvas,"速度 $speed / 10",settingsPanelRect.centerX(),settingsPanelRect.top+ph*.55f,ts*.88f,Paint.Align.CENTER)
        speedRect=RectF(settingsPanelRect.left+pw*.14f,settingsPanelRect.top+ph*.61f,settingsPanelRect.right-pw*.14f,settingsPanelRect.top+ph*.68f)
        drawSpeedSlider(canvas,speedRect,ts*.8f)
        val by=settingsPanelRect.top+ph*.77f
        val bh=ph*.17f
        val bw=pw*.225f
        val bg=pw*.025f
        sideToggleRect=RectF(settingsPanelRect.left+pw*.025f,by,settingsPanelRect.left+pw*.025f+bw,by+bh)
        layoutModeRect=RectF(sideToggleRect.right+bg,by,sideToggleRect.right+bg+bw,by+bh)
        settingsRestartRect=RectF(layoutModeRect.right+bg,by,layoutModeRect.right+bg+bw,by+bh)
        settingsCloseRect=RectF(settingsPanelRect.right-pw*.025f-bw,by,settingsPanelRect.right-pw*.025f,by+bh)
        button(canvas,sideToggleRect,if (controlsOnLeft) "按键左侧" else "按键右侧",ts*.66f)
        button(canvas,layoutModeRect,"自由摆放",ts*.66f)
        button(canvas,settingsRestartRect,"恢复默认",ts*.66f)
        button(canvas,settingsCloseRect,"关闭",ts*.66f)
    }

    private fun controlCenter(index: Int, w: Float, h: Float, defaultX: Float, defaultY: Float): Pair<Float, Float> {
        val prefs = layoutPrefs()
        val legacyX = if (layoutProfile() == "inner") prefs.getFloat("control_x_$index", Float.NaN) else Float.NaN
        val savedX = prefs.getFloat(layoutPrefKey("control_x_$index"), legacyX)
        val x = if (index == 13 && savedX.isNaN()) prefs.getFloat(layoutPrefKey("cover_board_x"), defaultX) else if (savedX.isNaN()) defaultX else savedX
        val legacyY = if (layoutProfile() == "inner") prefs.getFloat("control_y_$index", defaultY) else defaultY
        val y = prefs.getFloat(layoutPrefKey("control_y_$index"), legacyY)
        val result=Pair(w*x,h*y)
        controlCentersX[index]=result.first
        controlCentersY[index]=result.second
        return result
    }

    private fun controlScale(index: Int): Float =
        layoutPrefs().getFloat(layoutPrefKey("control_scale_$index"),
            if (layoutProfile() == "inner") layoutPrefs().getFloat("control_scale_$index",1f) else 1f).coerceIn(.55f, 2.2f)

    private fun saveControlScale(index: Int, scale: Float) {
        layoutPrefs().edit()
            .putFloat(layoutPrefKey("control_scale_$index"), scale.coerceIn(.55f, 2.2f)).apply()
    }

    private fun saveControlCenter(index: Int, x: Float, y: Float) {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val prefs = context.getSharedPreferences("game", Context.MODE_PRIVATE)
        prefs.edit().putFloat(layoutPrefKey("control_x_$index"),(x/w).coerceIn(.05f,.95f))
            .putFloat(layoutPrefKey("control_y_$index"),(y/h).coerceIn(.06f,.94f)).apply()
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
        val profile = if (coverLayout) "cover" else "inner"
        if (activeLayoutProfile != profile) {
            activeLayoutProfile = profile
            controlsOnLeft = layoutPrefs().getBoolean(profile + "_controls_left",
                if (profile == "inner") layoutPrefs().getBoolean("controls_left",false) else false)
        }
        if (coverLayout) drawCoverLayout(canvas, w, h) else drawHandheldLayout(canvas, w, h)
        if (settingsOpen) drawSettingsPanel(canvas, w, h)
    }

    // Near-square cover screens use a dedicated center-board / side-controls layout.
    private fun drawCoverLayout(canvas: Canvas, w: Float, h: Float) {
        val unit = minOf(w, h)
        val titleSize = (unit * .045f).coerceIn(14f, 23f)
        text(canvas, "经典方块", w / 2f, h * .055f, titleSize, Paint.Align.CENTER)
        val statSize = (unit * .027f).coerceIn(9f, 14f)
        val statsCenter = controlCenter(15,w,h,.5f,.105f)
        val statsScale = controlScale(15)
        canvas.save()
        canvas.translate(statsCenter.first,statsCenter.second)
        canvas.scale(statsScale,statsScale)
        text(canvas, "分数  $score", -w*.25f, statSize*.35f, statSize, Paint.Align.CENTER)
        text(canvas, "最高  $high", 0f, statSize*.35f, statSize, Paint.Align.CENTER)
        text(canvas, "消行  $lines", w*.25f, statSize*.35f, statSize, Paint.Align.CENTER)
        canvas.restore()
        controlDragRects[15] = RectF(statsCenter.first-w*.43f*statsScale,statsCenter.second-statSize*statsScale,
            statsCenter.first+w*.43f*statsScale,statsCenter.second+statSize*statsScale)

        val boardScale = controlScale(13).coerceAtMost(1.2f)
        val boardAreaW = w * .39f * boardScale
        val boardAreaH = h * .70f * boardScale
        cell = minOf(boardAreaW / cols, boardAreaH / rows)
        boardWidth = cell * cols
        boardHeight = cell * rows
        val boardCenter = controlCenter(13,w,h,.5f,.495f)
        val boardCenterX = boardCenter.first.coerceIn(boardWidth / 2f + w * .02f, w - boardWidth / 2f - w * .02f)
        boardLeft = boardCenterX - boardWidth / 2f
        boardTop = (boardCenter.second-boardHeight/2f).coerceIn(h*.04f,maxOf(h*.04f,h*.94f-boardHeight))
        boardDragRect = RectF(boardLeft, boardTop, boardLeft + boardWidth, boardTop + boardHeight)
        controlDragRects[13] = RectF(boardDragRect)

        drawBoard(canvas)

        // The cover layout has a dedicated NEXT preview opposite the control cluster.
        val previewCenter = controlCenter(14,w,h,if (controlsOnLeft) .82f else .18f,.31f)
        val previewScale = controlScale(14)
        val previewCenterX = previewCenter.first
        val previewWidth = w * .17f * previewScale
        val previewHeight = h * .22f * previewScale
        val previewRect = RectF(previewCenterX-previewWidth/2f, previewCenter.second-previewHeight/2f,
            previewCenterX+previewWidth/2f, previewCenter.second+previewHeight/2f)
        controlDragRects[14] = RectF(previewRect)
        paint.color = Color.rgb(18,18,18)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(previewRect, 7f, 7f, paint)
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        canvas.drawRoundRect(previewRect, 7f, 7f, paint)
        paint.style = Paint.Style.FILL
        val previewTextSize = (unit * .032f).coerceIn(11f,17f)
        text(canvas,"NEXT",previewCenterX,previewRect.top+previewTextSize*1.25f,previewTextSize,Paint.Align.CENTER)
        val previewCell = minOf(previewWidth/4.8f, previewHeight/5.8f)
        val nextMinX = shapes[nextType].minOf { it[0] }
        val nextMaxX = shapes[nextType].maxOf { it[0] }
        val nextMinY = shapes[nextType].minOf { it[1] }
        val nextMaxY = shapes[nextType].maxOf { it[1] }
        val nextShapeW = (nextMaxX-nextMinX+1)*previewCell
        val nextShapeH = (nextMaxY-nextMinY+1)*previewCell
        val nextStartX = previewCenterX-nextShapeW/2f
        val nextStartY = previewRect.top+previewTextSize*1.8f+
            (previewHeight-previewTextSize*2f-nextShapeH)/2f
        shapes[nextType].forEach { block ->
            drawMini(canvas,nextStartX+(block[0]-nextMinX)*previewCell,
                nextStartY+(block[1]-nextMinY)*previewCell,previewCell*.9f)
        }

        // Cover-screen controls live together on one configurable side.
        val sideButtonW = w * .205f
        val sideButtonH = (h * .073f).coerceIn(31f, 54f)
        val sideX = if (controlsOnLeft) w * .025f else w * .77f
        val centerY = boardTop + boardHeight * .48f
        val gap = h * .012f
        val labels = listOf("◀", "▶", "▲", "▼", "A", "B", "START", "MENU")
        val rects = Array(8) { i ->
            val top = centerY - (sideButtonH * 4f + gap * 3.5f) + i * (sideButtonH + gap)
            val defaultCenterX = sideX + sideButtonW/2f
            val defaultCenterY = top + sideButtonH/2f
            val center = controlCenter(5+i,w,h,defaultCenterX/w,defaultCenterY/h)
            val diameter = sideButtonH * controlScale(5+i)
            RectF(center.first-diameter/2f,center.second-diameter/2f,
                center.first+diameter/2f,center.second+diameter/2f)
        }
        for(i in 0..7) controlDragRects[5+i]=RectF(rects[i])
        leftRect = rects[0]
        rightRect = rects[1]
        upRect = rects[2]
        downRect = rects[3]
        rotateRect = rects[4]
        pauseRect = rects[5]
        restartRect = rects[6]
        menuRect = rects[7]
        val buttonSize = (unit * .031f).coerceIn(11f, 18f)
        labels.forEachIndexed { i, label ->
            val display = when (label) {
                "START" -> if (gameOver) "重开" else if (running) "暂停" else "继续"
                "MENU" -> "设置"
                "A" -> "旋转"
                "B" -> "落下"
                else -> label
            }
            drawRoundKey(canvas, rects[i], display, rects[i].width() * .48f)
        }
        if (customControlEdit) {
            paint.color=gray
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=2f
            for(i in 0..7) canvas.drawRoundRect(controlDragRects[5+i],8f,8f,paint)
            canvas.drawRoundRect(boardDragRect,4f,4f,paint)
            canvas.drawRoundRect(controlDragRects[14],8f,8f,paint)
            canvas.drawRoundRect(controlDragRects[15],8f,8f,paint)
            paint.style=Paint.Style.FILL
            controlEditDoneRect=RectF(w*.76f,h*.025f,w*.95f,h*.085f)
            button(canvas,controlEditDoneRect,"完成",titleSize*.55f)
            text(canvas,"拖动移动；双指捏合缩放按键",w*.5f,h*.12f,titleSize*.42f,Paint.Align.CENTER)
        }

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

    // Tall inner screens use a compact monochrome handheld-console layout.
    // Tall inner display: dedicated retro handheld front panel.
    private fun drawHandheldLayout(canvas: Canvas, w: Float, h: Float) {
        val unit = minOf(w, h)
        val titleSize = (unit * .052f).coerceIn(16f, 29f)
        val shell = RectF(w * .025f, h * .018f, w * .975f, h * .985f)

        paint.color = black
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(shell, unit * .055f, unit * .055f, paint)
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (unit * .006f).coerceIn(1.2f, 2.4f)
        canvas.drawRoundRect(shell, unit * .055f, unit * .055f, paint)
        text(canvas, "CLASSIC BLOCKS", w / 2f, h * .072f, titleSize * .72f, Paint.Align.CENTER)

        // Dark monochrome LCD panel: remove the bright outer field around the playfield.
        val lcd = RectF(w * .075f, h * .105f, w * .925f, h * .645f)
        paint.color = Color.rgb(18, 18, 18)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(lcd, unit * .018f, unit * .018f, paint)
        paint.color = black
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (unit * .008f).coerceIn(1.5f, 3f)
        canvas.drawRoundRect(lcd, unit * .018f, unit * .018f, paint)

        // Playfield and readout share the same monochrome LCD surface.
        val boardScale = controlScale(13).coerceAtMost(1.2f)
        val boardCenter = controlCenter(13,w,h,.327f,.3675f)
        val boardAreaWidth = w * .445f * boardScale
        val boardAreaHeight = h * .465f * boardScale
        cell = minOf(boardAreaWidth / cols, boardAreaHeight / rows)
        boardWidth = cell * cols
        boardHeight = cell * rows
        boardLeft = boardCenter.first-boardWidth/2f
        boardTop = boardCenter.second-boardHeight/2f
        drawBoard(canvas)
        boardDragRect = RectF(boardLeft,boardTop,boardLeft+boardWidth,boardTop+boardHeight)
        controlDragRects[13] = RectF(boardDragRect)

        val sideSize = (unit * .033f).coerceIn(10f, 17f)
        val previewCenter = controlCenter(14,w,h,.69f,.23f)
        val previewScale = controlScale(14)
        val previewW = w*.19f*previewScale
        val previewH = h*.18f*previewScale
        val previewRect = RectF(previewCenter.first-previewW/2f,previewCenter.second-previewH/2f,
            previewCenter.first+previewW/2f,previewCenter.second+previewH/2f)
        paint.color=Color.rgb(18,18,18); paint.style=Paint.Style.FILL
        canvas.drawRoundRect(previewRect,unit*.012f,unit*.012f,paint)
        paint.color=gray; paint.style=Paint.Style.STROKE; paint.strokeWidth=1.2f
        canvas.drawRoundRect(previewRect,unit*.012f,unit*.012f,paint); paint.style=Paint.Style.FILL
        lcdText(canvas,"NEXT",previewRect.left+sideSize*.35f,previewRect.top+sideSize*1.15f,sideSize*previewScale)
        val miniCell = cell * .68f * previewScale
        val minX = shapes[nextType].minOf { it[0] }
        val minY = shapes[nextType].minOf { it[1] }
        val maxX = shapes[nextType].maxOf { it[0] }
        shapes[nextType].forEach {
            drawMini(canvas, previewCenter.first-(maxX-minX+1)*miniCell/2f+(it[0]-minX)*miniCell,
                previewCenter.second+(it[1]-minY)*miniCell,miniCell*.86f)
        }
        controlDragRects[14]=RectF(previewRect)

        val statsCenter=controlCenter(15,w,h,.69f,.46f)
        val statsScale=controlScale(15)
        val statsRect=RectF(statsCenter.first-w*.105f*statsScale,statsCenter.second-h*.13f*statsScale,
            statsCenter.first+w*.105f*statsScale,statsCenter.second+h*.13f*statsScale)
        canvas.save()
        canvas.translate(statsCenter.first,statsCenter.second)
        canvas.scale(statsScale,statsScale)
        val statsY=-h*.105f
        lcdText(canvas,"SCORE",0f,statsY,sideSize*.9f)
        lcdText(canvas,score.toString(),0f,statsY+sideSize*1.35f,sideSize*1.15f)
        lcdText(canvas,"HI-SCORE",0f,statsY+sideSize*2.9f,sideSize*.82f)
        lcdText(canvas,high.toString(),0f,statsY+sideSize*4.2f,sideSize*1.05f)
        lcdText(canvas,"LINES",0f,statsY+sideSize*5.7f,sideSize*.9f)
        lcdText(canvas,lines.toString(),0f,statsY+sideSize*7.0f,sideSize*1.05f)
        lcdText(canvas,"SPEED  $speed",0f,h*.13f,sideSize*.85f)
        canvas.restore()
        controlDragRects[15]=statsRect

        // Large, separated physical controls: cross-shaped D-pad + two round keys.
        val keyBase = (w * .17f).coerceIn(70f, 205f)
        val key = keyBase * controlScale(0)
        val dX = controlCenter(0, w, h, .275f, .785f).first
        val dY = controlCenter(0, w, h, .275f, .785f).second
        val arm = key * .78f
        val stem = key * .72f
        upRect = RectF(dX - stem / 2f, dY - arm * 1.55f, dX + stem / 2f, dY - stem * .40f)
        downRect = RectF(dX - stem / 2f, dY + stem * .40f, dX + stem / 2f, dY + arm * 1.55f)
        leftRect = RectF(dX - arm * 1.55f, dY - stem / 2f, dX - stem * .40f, dY + stem / 2f)
        rightRect = RectF(dX + stem * .40f, dY - stem / 2f, dX + arm * 1.55f, dY + stem / 2f)
        drawDpad(canvas, dX, dY, key)
        controlDragRects[0] = RectF(dX-arm*1.65f,dY-arm*1.65f,dX+arm*1.65f,dY+arm*1.65f)

        // A and B are independent hardware keys with separate centers and scales.
        // Keep a visible gap between them so their touch targets never merge.
        val actionR = (keyBase * .48f).coerceIn(34f, 82f)
        val aCenter = controlCenter(1, w, h, .68f, .785f)
        val bCenter = controlCenter(2, w, h, .88f, .785f)
        val actionRA = actionR * controlScale(1)
        val actionRB = actionR * controlScale(2)
        val aX = aCenter.first
        val bX = bCenter.first
        val actionYA = aCenter.second
        val actionYB = bCenter.second
        rotateRect = RectF(aX - actionRA, actionYA - actionRA, aX + actionRA, actionYA + actionRA)
        pauseRect = RectF(bX - actionRB, actionYB - actionRB, bX + actionRB, actionYB + actionRB)
        drawRoundKey(canvas, rotateRect, "A", actionRA)
        drawRoundKey(canvas, pauseRect, "B", actionRB)
        controlDragRects[1] = RectF(aX-actionRA*1.2f,actionYA-actionRA*1.2f,aX+actionRA*1.2f,actionYA+actionRA*1.2f)
        controlDragRects[2] = RectF(bX-actionRB*1.2f,actionYB-actionRB*1.2f,bX+actionRB*1.2f,actionYB+actionRB*1.2f)
        text(canvas, "旋转", rotateRect.centerX(), rotateRect.bottom + key * .38f,
            key * .19f, Paint.Align.CENTER)
        text(canvas, "快速落下", pauseRect.centerX(), pauseRect.bottom + key * .38f,
            key * .19f, Paint.Align.CENTER)

        // SELECT and START are separate small hardware buttons, never combined.
        val smallW = keyBase * .82f
        val smallH = keyBase * .34f
        val menuCenter = controlCenter(3, w, h, .37f, .895f)
        val startCenter = controlCenter(4, w, h, .63f, .895f)
        val menuW=smallW*controlScale(3); val menuH=smallH*controlScale(3)
        val startW=smallW*controlScale(4); val startH=smallH*controlScale(4)
        selectRect = RectF(menuCenter.first-menuW/2f,menuCenter.second-menuH/2f,
            menuCenter.first+menuW/2f,menuCenter.second+menuH/2f)
        restartRect = RectF(startCenter.first-startW/2f,startCenter.second-startH/2f,
            startCenter.first+startW/2f,startCenter.second+startH/2f)
        controlDragRects[3] = RectF(selectRect)
        controlDragRects[4] = RectF(restartRect)
        drawSmallKey(canvas, selectRect, "MENU")
        menuRect = selectRect
        drawSmallKey(canvas, restartRect, "START")
        if (customControlEdit) {
            paint.color = gray
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            controlDragRects.forEach { canvas.drawRoundRect(it, 10f, 10f, paint) }
            paint.style = Paint.Style.FILL
            controlEditDoneRect = RectF(w*.76f,h*.025f,w*.95f,h*.085f)
            button(canvas,controlEditDoneRect,"完成",titleSize*.55f)
            text(canvas,"拖动移动；双指捏合缩放",w*.5f,h*.105f,titleSize*.52f,Paint.Align.CENTER)
        }

        // Speed is a tactile-style slider at the bottom edge.
        lcdText(canvas, "速度", w * .16f, h * .963f, key * .20f)
        speedRect = RectF(w * .27f, h * .953f, w * .78f, h * .972f)
        drawSpeedSlider(canvas, speedRect, key * .20f)
        lcdText(canvas, "$speed", w * .86f, h * .963f, key * .20f)

        if (!running || lifecyclePaused || gameOver) {
            paint.color = black
            paint.style = Paint.Style.FILL
            val overlay = RectF(boardLeft + 3, boardTop + boardHeight * .40f,
                boardLeft + boardWidth - 3, boardTop + boardHeight * .60f)
            canvas.drawRect(overlay, paint)
            paint.color = gray
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            canvas.drawRect(overlay, paint)
            paint.style = Paint.Style.FILL
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = titleSize * .72f
            paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
            canvas.drawText(if (gameOver) "GAME OVER" else "PAUSED",
                overlay.centerX(), overlay.centerY(), paint)
        }
    }

    private fun lcdText(canvas: Canvas, value: String, x: Float, y: Float, size: Float,
                        align: Paint.Align = Paint.Align.LEFT) {
        paint.color = gray
        paint.style = Paint.Style.FILL
        paint.textAlign = align
        paint.textSize = size
        paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        canvas.drawText(value, x, y, paint)
    }

    private fun drawDpad(canvas: Canvas, cx: Float, cy: Float, key: Float) {
        val stem = key * .72f
        val arm = key * .78f
        val r = key * .10f
        paint.color = black
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(cx - stem / 2f, cy - arm * 1.55f, cx + stem / 2f, cy + arm * 1.55f), r, r, paint)
        canvas.drawRoundRect(RectF(cx - arm * 1.55f, cy - stem / 2f, cx + arm * 1.55f, cy + stem / 2f), r, r, paint)
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = key * .035f
        canvas.drawRoundRect(RectF(cx - stem / 2f + 3, cy - arm * 1.55f + 3, cx + stem / 2f - 3, cy + arm * 1.55f - 3), r, r, paint)
        canvas.drawRoundRect(RectF(cx - arm * 1.55f + 3, cy - stem / 2f + 3, cx + arm * 1.55f - 3, cy + stem / 2f - 3), r, r, paint)
        lcdGlyph(canvas, "▲", cx, cy - arm * .88f, key * .27f)
        lcdGlyph(canvas, "▼", cx, cy + arm * 1.20f, key * .27f)
        lcdGlyph(canvas, "◀", cx - arm * 1.20f, cy + key * .10f, key * .27f)
        lcdGlyph(canvas, "▶", cx + arm * 1.20f, cy + key * .10f, key * .27f)
    }

    private fun lcdGlyph(canvas: Canvas, glyph: String, x: Float, y: Float, size: Float) {
        paint.color = gray
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText(glyph, x, y, paint)
    }

    private fun drawRoundKey(canvas: Canvas, rect: RectF, label: String, radius: Float) {
        paint.color = black
        paint.style = Paint.Style.FILL
        canvas.drawCircle(rect.centerX(), rect.centerY(), radius, paint)
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        canvas.drawCircle(rect.centerX(), rect.centerY(), radius * .88f, paint)
        paint.color = gray
        paint.style = Paint.Style.FILL
        canvas.drawCircle(rect.centerX(), rect.centerY(), radius * .76f, paint)
        paint.color = black
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawCircle(rect.centerX(), rect.centerY(), radius * .76f, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = radius * .82f
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText(label, rect.centerX(), rect.centerY() + radius * .28f, paint)
    }

    private fun drawSmallKey(canvas: Canvas, rect: RectF, label: String) {
        paint.color = black
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint)
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = rect.height() * .38f
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText(label, rect.centerX(), rect.centerY() + rect.height() * .13f, paint)
    }

    private fun drawBoard(canvas: Canvas) {
        // Retro LCD playfield: black glass, thin light-gray grid lines.
        paint.color = black
        paint.style = Paint.Style.FILL
        canvas.drawRect(boardLeft, boardTop, boardLeft + boardWidth, boardTop + boardHeight, paint)

        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(.65f, cell * .025f)
        canvas.drawRect(boardLeft, boardTop, boardLeft + boardWidth, boardTop + boardHeight, paint)
        paint.strokeWidth = maxOf(.45f, cell * .014f)
        for (c in 1 until cols) {
            val x = boardLeft + c * cell
            canvas.drawLine(x, boardTop, x, boardTop + boardHeight, paint)
        }
        for (r in 1 until rows) {
            val y = boardTop + r * cell
            canvas.drawLine(boardLeft, y, boardLeft + boardWidth, y, paint)
        }
        paint.style = Paint.Style.FILL
        for (r in 0 until rows) for (c in 0 until cols) if (board[r][c] != 0) drawBlock(canvas, c, r)
        current.cells.forEach { drawBlock(canvas, current.x + it[0], current.y + it[1]) }
        if (lineClearActive && lineClearFlashOn) {
            paint.color = Color.WHITE
            paint.style = Paint.Style.FILL
            clearingRows.forEach { row ->
                val top = boardTop + row * cell
                canvas.drawRect(boardLeft, top, boardLeft + boardWidth, top + cell, paint)
            }
        }
    }

    private fun drawSpeedSlider(canvas: Canvas, rect: RectF, buttonSize: Float) {
        paint.color = black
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
        val inset = maxOf(.8f, cell * .075f)
        val outer = RectF(l + inset, t + inset, l + cell - inset, t + cell - inset)
        val radius = maxOf(1f, cell * .08f)

        // Hollow, embossed LCD pixel: pale rim, dark-gray channel, black recessed center.
        paint.color = gray
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(outer, radius, radius, paint)

        val channelInset = maxOf(1f, cell * .16f)
        val channel = RectF(outer.left + channelInset, outer.top + channelInset,
            outer.right - channelInset, outer.bottom - channelInset)
        paint.color = midGray
        canvas.drawRoundRect(channel, radius * .55f, radius * .55f, paint)

        val centerInset = maxOf(1f, cell * .23f)
        val center = RectF(outer.left + centerInset, outer.top + centerInset,
            outer.right - centerInset, outer.bottom - centerInset)
        paint.color = black
        canvas.drawRoundRect(center, radius * .35f, radius * .35f, paint)

        // Fine inner highlight creates the classic double-line LCD relief.
        paint.color = gray
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(.45f, cell * .018f)
        val detail = RectF(center.left + cell * .035f, center.top + cell * .035f,
            center.right - cell * .035f, center.bottom - cell * .035f)
        if (detail.width() > 1f && detail.height() > 1f) {
            canvas.drawRoundRect(detail, radius * .22f, radius * .22f, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawMini(canvas: Canvas, x: Float, y: Float, size: Float) {
        val inset = maxOf(.5f, size * .08f)
        val outer = RectF(x + inset, y + inset, x + size - inset, y + size - inset)
        paint.color = gray
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(outer, size * .09f, size * .09f, paint)
        val innerInset = size * .25f
        paint.color = midGray
        canvas.drawRoundRect(RectF(outer.left + innerInset, outer.top + innerInset,
            outer.right - innerInset, outer.bottom - innerInset), size * .04f, size * .04f, paint)
        paint.color = black
        val centerInset = size * .32f
        canvas.drawRect(outer.left + centerInset, outer.top + centerInset,
            outer.right - centerInset, outer.bottom - centerInset, paint)
    }

    private fun hit(rect: RectF, x: Float, y: Float): Boolean {
        val extra = 14f * resources.displayMetrics.density
        return x >= rect.left - extra && x <= rect.right + extra &&
            y >= rect.top - extra && y <= rect.bottom + extra
    }

    private fun hardDrop() {
        while (move(0, 1)) { /* drop to the landing position */ }
        groundedSince = 0L
        lockDelayResets = 0
        lockPiece()
        lastDrop = System.currentTimeMillis()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x
                touchStartY = event.y
                lastMoveAt = 0L
                if (lineClearActive && !settingsOpen && !customControlEdit) return true
                if (settingsOpen) {
                    when {
                        speedRect.contains(event.x,event.y) -> { draggingSpeed=true; setSpeedFromTouch(event.x) }
                        difficultyRects.any { it.contains(event.x,event.y) } -> {
                            difficulty=difficultyRects.indexOfFirst { it.contains(event.x,event.y) }
                            context.getSharedPreferences("game",Context.MODE_PRIVATE).edit().putInt("difficulty",difficulty).apply()
                            invalidate()
                        }
                        sideToggleRect.contains(event.x,event.y) -> {
                            controlsOnLeft=!controlsOnLeft
                            val editor=layoutPrefs().edit().putBoolean(layoutPrefKey("controls_left"),controlsOnLeft)
                            for(i in 5..12){ editor.remove(layoutPrefKey("control_x_$i")); editor.remove(layoutPrefKey("control_y_$i")) }
                            editor.apply()
                            invalidate()
                        }
                        layoutModeRect.contains(event.x,event.y) -> {
                            settingsOpen=false
                            customControlEdit=true
                            invalidate()
                        }
                        settingsRestartRect.contains(event.x,event.y) -> {
                            val editor=layoutPrefs().edit()
                            for(i in 0..15){
                                editor.remove(layoutPrefKey("control_x_$i")); editor.remove(layoutPrefKey("control_y_$i"))
                                editor.remove(layoutPrefKey("control_scale_$i"))
                            }
                            editor.apply()
                            invalidate()
                        }
                        settingsCloseRect.contains(event.x,event.y) -> { settingsOpen=false; invalidate() }
                        else -> { settingsOpen=false; invalidate() }
                    }
                } else if (customControlEdit) {
                    if (controlEditDoneRect.contains(event.x,event.y)) {
                        customControlEdit=false
                        invalidate()
                    } else {
                        val coverMode=(width.toFloat()/height.coerceAtLeast(1)) in .78f..1.22f
                        draggingControl=if(coverMode) {
                            when {
                                controlDragRects[15].contains(event.x,event.y) -> 15
                                controlDragRects[14].contains(event.x,event.y) -> 14
                                boardDragRect.contains(event.x,event.y) -> 13
                                else -> (5..12).firstOrNull { controlDragRects[it].contains(event.x,event.y) } ?: -1
                            }
                        } else {
                            when {
                                controlDragRects[15].contains(event.x,event.y) -> 15
                                controlDragRects[14].contains(event.x,event.y) -> 14
                                controlDragRects[13].contains(event.x,event.y) -> 13
                                else -> (0..4).firstOrNull { controlDragRects[it].contains(event.x,event.y) } ?: -1
                            }
                        }
                        if(draggingControl==13){
                            dragOffsetX=event.x-boardDragRect.centerX()
                            dragOffsetY=event.y-boardDragRect.centerY()
                        } else if(draggingControl>=0){
                            dragOffsetX=event.x-controlCentersX[draggingControl]
                            dragOffsetY=event.y-controlCentersY[draggingControl]
                        }
                    }
                } else if (boardLeft<=event.x && event.x<=boardLeft+boardWidth && boardTop<=event.y && event.y<=boardTop+boardHeight) {
                    boardTouchActive=true
                    boardTouchMoved=false
                    boardTouchRotated=false
                    val touchedCol=((event.x-boardLeft)/cell).toInt()
                    val touchedRow=((event.y-boardTop)/cell).toInt()
                    boardTouchHitsPiece=current.cells.any {
                        current.x+it[0]==touchedCol && current.y+it[1]==touchedRow
                    }
                } else if (speedRect.contains(event.x, event.y)) {
                    draggingSpeed = true
                    setSpeedFromTouch(event.x)
                } else if (hit(leftRect, event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) {
                        heldHorizontal = -1
                        horizontalPressedAt = System.currentTimeMillis()
                        horizontalRepeatedAt = horizontalPressedAt
                        if (moveSideways(-1)) invalidate()
                    }
                } else if (hit(rightRect, event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) {
                        heldHorizontal = 1
                        horizontalPressedAt = System.currentTimeMillis()
                        horizontalRepeatedAt = horizontalPressedAt
                        if (moveSideways(1)) invalidate()
                    }
                } else if (rotateRect.contains(event.x, event.y) || upRect.contains(event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) { rotate(); invalidate() }
                } else if (hit(downRect, event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) {
                        downHeld = true
                        if (!move(0, 1)) lockPiece()
                        invalidate()
                    }
                } else if (hit(pauseRect, event.x, event.y)) {
                    if (running && !lifecyclePaused && !gameOver) {
                        hardDrop()
                        invalidate()
                    }
                } else if (hit(restartRect, event.x, event.y)) {
                    if (gameOver) restart() else if (!lifecyclePaused) {
                        running = !running
                        lastDrop = System.currentTimeMillis()
                        invalidate()
                    }
                } else if (hit(menuRect, event.x, event.y) || hit(selectRect, event.x, event.y)) {
                    openSettings()
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (customControlEdit && draggingControl in 0..15 && event.pointerCount >= 2) {
                    val dx = event.getX(0)-event.getX(1)
                    val dy = event.getY(0)-event.getY(1)
                    pinchStartDistance = kotlin.math.sqrt(dx*dx+dy*dy).coerceAtLeast(1f)
                    pinchStartScale = controlScale(draggingControl)
                    resizingControl = draggingControl
                    draggingControl = -1
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (customControlEdit && resizingControl in 0..15 && event.pointerCount >= 2) {
                    val dx=event.getX(0)-event.getX(1)
                    val dy=event.getY(0)-event.getY(1)
                    val distance=kotlin.math.sqrt(dx*dx+dy*dy).coerceAtLeast(1f)
                    saveControlScale(resizingControl,pinchStartScale*distance/pinchStartDistance)
                    invalidate()
                    return true
                }
                if (customControlEdit && draggingControl>=0) {
                    saveControlCenter(draggingControl,event.x-dragOffsetX,event.y-dragOffsetY)
                    invalidate()
                    return true
                }
                if (draggingSpeed) {
                    setSpeedFromTouch(event.x)
                    return true
                }
                if (boardTouchActive) {
                    if (!running || lifecyclePaused || gameOver) return true
                    val dx=event.x-touchStartX
                    val dy=event.y-touchStartY
                    if (abs(dx)>cell*.70f) {
                        move(if(dx>0) 1 else -1,0)
                        touchStartX=event.x
                        boardTouchMoved=true
                        invalidate()
                    }
                    if (dy < -cell*.80f && !boardTouchRotated) {
                        rotate()
                        boardTouchRotated=true
                        boardTouchMoved=true
                        touchStartY=event.y
                        invalidate()
                    }
                    return true
                }
                if (downHeld || heldHorizontal != 0) return true
                if (!running || lifecyclePaused || gameOver) return true
                val dx = event.x - touchStartX
                val dy = event.y - touchStartY
                val now = System.currentTimeMillis()
                if (abs(dx) > cell * .75f && now - lastMoveAt > 90L) {
                    moveSideways(if (dx > 0) 1 else -1)
                    touchStartX = event.x
                    lastMoveAt = now
                    invalidate()
                } else if (dy > cell * .85f && now - lastMoveAt > 90L) {
                    if (!move(0, 1) && groundedSince == 0L) groundedSince = now
                    touchStartY = event.y
                    lastMoveAt = now
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                if (event.actionMasked == MotionEvent.ACTION_POINTER_UP && resizingControl >= 0) {
                    resizingControl = -1
                    return true
                }
                draggingControl=-1
                resizingControl=-1
                if (boardTouchActive) {
                    if (event.actionMasked==MotionEvent.ACTION_UP && !boardTouchMoved &&
                        running && !lifecyclePaused && !gameOver) {
                        val bottomZone = event.y >= boardTop + boardHeight * .82f
                        if (bottomZone) hardDrop()
                        else if (boardTouchHitsPiece) rotate()
                        invalidate()
                    }
                    boardTouchActive=false
                    boardTouchHitsPiece=false
                }
                if (downHeld) {
                    downHeld = false
                    lastDrop = System.currentTimeMillis()
                }
                heldHorizontal = 0
                draggingSpeed = false
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
