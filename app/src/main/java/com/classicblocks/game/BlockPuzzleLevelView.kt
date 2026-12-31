package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Fifty-stage block puzzle: place three pieces, clear marked rows/columns and collect symbols. */
class BlockPuzzleLevelView(context: Context, private val onHome: () -> Unit) : View(context) {
    private data class Piece(val cells: List<Pair<Int, Int>>)
    private val prefs = context.getSharedPreferences("classicblocks_block_puzzle", Context.MODE_PRIVATE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val board = Array(10) { BooleanArray(10) }
    private val marks = Array(10) { IntArray(10) }
    private val tray = Array(3) { RectF() }
    private val home = RectF()
    private val restart = RectF()
    private val next = RectF()
    private var pieces: MutableList<Piece?> = MutableList(3) { Piece(listOf(0 to 0)) }
    private var level = prefs.getInt("unlocked_level", 1).coerceIn(1, 50)
    private val allSymbolTypes = (1..5).toList()
    private val goalTypes = mutableListOf<Int>()
    private val goalTargets = linkedMapOf<Int, Int>()
    private val collectedByType = linkedMapOf<Int, Int>()
    private var markRandom: Random = Random(0)
    private var score = 0
    private var placementsSinceClear = 0
    private var selected = -1
    private var dragging = false
    private var dragX = 0f
    private var dragY = 0f
    private var dragAnchorX = 0.5f
    private var dragAnchorY = 1f
    private var preview: Pair<Int, Int>? = null
    private var clearingRows = IntArray(0)
    private var clearingCols = IntArray(0)
    private var lineClearActive = false
    private var lineClearPhase = 0
    private var pendingPieceIndex = -1
    private val lineClearAnimator = object : Runnable {
        override fun run() {
            if (!lineClearActive) return
            lineClearPhase++
            if (lineClearPhase >= 4) completeLineClear()
            else { invalidate(); postDelayed(this, 85L) }
        }
    }
    private var cell = 0f
    private val boardRect = RectF()
    private val d = resources.displayMetrics.density
    // The stage mode uses a broad mix of approachable pieces. Early levels
    // already include L/corner/T/zig-zag forms; later levels add a few larger
    // shapes, while the board layout and collection target carry most of the
    // difficulty rather than making every piece awkward.
    private val simpleShapes = listOf(
        listOf(0 to 0),
        listOf(0 to 0, 0 to 1),
        listOf(0 to 0, 0 to 1, 0 to 2),
        listOf(0 to 0, 1 to 0, 1 to 1), // small L
        listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), // square
        listOf(0 to 0, 1 to 0, 2 to 0),
        listOf(0 to 0, 0 to 1, 0 to 2, 1 to 0), // corner
        listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2), // T
        listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1), // zig-zag
        listOf(0 to 1, 1 to 1, 1 to 0, 2 to 0),
        listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3),
        listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0),
        (0..1).flatMap { r -> (0..2).map { c -> r to c } },
        (0..2).flatMap { r -> (0..1).map { c -> r to c } },
        (0..2).flatMap { r -> (0..2).map { c -> r to c } }
    )
    private val normalShapes = simpleShapes + listOf(
        listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2),
        listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1, 2 to 1),
        listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2, 2 to 1),
        listOf(0 to 0, 0 to 1, 0 to 2, 0 to 3, 1 to 0),
        listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 3 to 1)
    )
    private val hardOnlyShapes = listOf(
        listOf(0 to 1, 1 to 0, 1 to 1, 2 to 1, 2 to 2),
        listOf(0 to 0, 0 to 1, 1 to 1, 2 to 1, 2 to 2, 2 to 3),
        listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1, 2 to 1, 3 to 1),
        listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1, 2 to 2, 3 to 2)
    )

    init { isClickable = true; loadLevel() }

    private fun shapesForLevel(): List<List<Pair<Int, Int>>> {
        val base = if (level <= 10) simpleShapes else normalShapes
        // Only introduce a small number of genuinely awkward pieces in the
        // later stages; the challenge should mainly come from the board and goals.
        return if (level >= 26) base + hardOnlyShapes else base
    }

    private fun loadLevel() {
        placementsSinceClear = 0
        // Restart always reconstructs this level from its deterministic seed:
        // original preset board, original goals and original three starting pieces.
        // Clear every run-local value, but preserve the current level and unlock progress.
        removeCallbacks(lineClearAnimator)
        score = 0
        clearingRows = IntArray(0)
        clearingCols = IntArray(0)
        lineClearActive = false
        lineClearPhase = 0
        pendingPieceIndex = -1
        selected = -1
        dragging = false
        preview = null
        for (r in 0..9) { board[r].fill(false); marks[r].fill(0) }
        // Each level has 1-3 separate symbol goals; counts scale with difficulty.
        val random = Random(level * 7919)
        markRandom = random
        goalTypes.clear(); goalTargets.clear(); collectedByType.clear()
        val availableTypes = allSymbolTypes.shuffled(random)
        val goalCount = when { level <= 5 -> 1; level <= 15 -> 2; else -> random.nextInt(2, 4) }
        val countRange = when {
            level <= 5 -> 20..55
            level <= 15 -> 30..100
            level <= 30 -> 45..150
            else -> 60..200
        }
        availableTypes.take(goalCount).forEach { type ->
            goalTypes.add(type)
            goalTargets[type] = random.nextInt(countRange.first, countRange.last + 1)
            collectedByType[type] = 0
        }
        val density = when { level <= 10 -> 4; level <= 25 -> 5; else -> 6 }
        for (r in 5..9) {
            for (c in 0..9) {
                val keep = (c + r + level) % 10 < density
                if (keep) {
                    board[r][c] = true
                    if (random.nextInt(100) < 58) marks[r][c] = allSymbolTypes.random(random)
                }
            }
        }
        // A few upper obstacles make later stages more demanding without filling the board.
        if (level >= 6) repeat((level / 6).coerceAtMost(5)) {
            val r = random.nextInt(1, 5); val c = random.nextInt(10)
            board[r][c] = true
            if (random.nextInt(100) < 58) marks[r][c] = allSymbolTypes.random(random)
        }
        pieces = MutableList(3) { nextStagePiece(random) }
        selected = -1; dragging = false; preview = null
        invalidate()
    }

    // Stage pieces remain random; only their maximum size responds to board pressure.
    private fun nextStagePiece(random: Random = Random.Default): Piece {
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
        val candidates = shapesForLevel().filter { it.size <= maxCells }
        return Piece((candidates.ifEmpty { simpleShapes.filter { it.size <= 3 } }).random(random))
    }

    private fun dims(p: Piece) = (p.cells.maxOf { it.first } + 1) to (p.cells.maxOf { it.second } + 1)
    private fun fits(p: Piece, row: Int, col: Int) = p.cells.all { (r,c) ->
        row + r in 0..9 && col + c in 0..9 && !board[row+r][col+c]
    }
    private fun anyMove() = pieces.filterNotNull().any { p ->
        (0..9).any { r -> (0..9).any { c -> fits(p,r,c) } }
    }
    private fun place(index: Int, row: Int, col: Int) {
        val p = pieces.getOrNull(index) ?: return
        if (lineClearActive || !fits(p,row,col)) return
        p.cells.forEach { (r,c) ->
            board[row+r][col+c] = true
            // New blocks can carry this level's target symbols too.
            marks[row+r][col+c] = if (markRandom.nextInt(100) < 62) allSymbolTypes.random(markRandom) else 0
        }
        val rows = (0..9).filter { r -> (0..9).all { c -> board[r][c] } }
        val cols = (0..9).filter { c -> (0..9).all { r -> board[r][c] } }
        if (rows.isNotEmpty() || cols.isNotEmpty()) {
            clearingRows=rows.toIntArray(); clearingCols=cols.toIntArray()
            pendingPieceIndex=index; lineClearActive=true; lineClearPhase=0
            invalidate(); postDelayed(lineClearAnimator,85L)
        } else finishPlacement(index,0,emptyMap())
    }

    private fun completeLineClear() {
        val gainedByType = linkedMapOf<Int, Int>()
        clearingRows.forEach { r -> for (c in 0..9) {
            val type = marks[r][c]
            if (type > 0) gainedByType[type] = (gainedByType[type] ?: 0) + 1
        } }
        clearingCols.forEach { c -> for (r in 0..9) if (r !in clearingRows) {
            val type = marks[r][c]
            if (type > 0) gainedByType[type] = (gainedByType[type] ?: 0) + 1
        } }
        clearingRows.forEach { r -> for(c in 0..9){board[r][c]=false;marks[r][c]=0} }
        clearingCols.forEach { c -> for(r in 0..9){board[r][c]=false;marks[r][c]=0} }
        val index=pendingPieceIndex
        val lineCount=clearingRows.size+clearingCols.size
        clearingRows=IntArray(0);clearingCols=IntArray(0);pendingPieceIndex=-1
        lineClearActive=false;lineClearPhase=0
        finishPlacement(index,lineCount,gainedByType)
    }

    private fun goalsComplete() = goalTargets.all { (type, amount) -> (collectedByType[type] ?: 0) >= amount }

    private fun finishPlacement(index:Int,lineCount:Int,gainedByType:Map<Int,Int>) {
        val p=pieces.getOrNull(index) ?: return
        gainedByType.forEach { (type, amount) ->
            if (type in goalTargets) collectedByType[type] = (collectedByType[type] ?: 0) + amount
        }
        val gained = gainedByType.values.sum()
        score+=p.cells.size+lineCount*10+gained*5
        placementsSinceClear = if (lineCount > 0) 0 else placementsSinceClear + 1
        pieces[index]=null;selected=-1;dragging=false;preview=null
        if(goalsComplete()) prefs.edit().putInt("unlocked_level",max(prefs.getInt("unlocked_level",1),(level+1).coerceAtMost(50))).apply()
        else if(pieces.all{it==null}) pieces=MutableList(3){nextStagePiece()}
        invalidate()
    }

    private fun layout() {
        val w = width.toFloat(); val h = height.toFloat()
        val cover = w / h.coerceAtLeast(1f) in .78f..1.45f
        // Reserve a dedicated, unobstructed header for the level objective.
        val maxBoardHeight = if (cover) h * .52f else h * .52f
        cell = min((w - 12f*d)/10f, maxBoardHeight/10f).coerceAtLeast(5f*d)
        val size = cell*10f
        val top = if (cover) max(h*.20f, 94f*d) else h*.19f
        boardRect.set((w-size)/2f,top,(w+size)/2f,top+size)
        val trayTop = boardRect.bottom + 12f*d
        val trayBottom = h - 78f*d
        val trayH = max(42f*d,trayBottom-trayTop)
        for (i in 0..2) tray[i].set(8f*d+i*(w-16f*d)/3f,trayTop,8f*d+(i+1)*(w-16f*d)/3f-4f*d,trayTop+trayH)
        home.set(w*.16f,h-48f*d,w*.46f,h-10f*d)
        restart.set(w*.54f,h-48f*d,w*.84f,h-10f*d)
        next.set(w*.20f,h*.78f,w*.80f,h*.84f)
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c); c.drawColor(Color.BLACK); layout()
        val w=width.toFloat(); val h=height.toFloat()
        paint.color=Color.LTGRAY;paint.textAlign=Paint.Align.CENTER
        paint.typeface=android.graphics.Typeface.create("monospace",android.graphics.Typeface.BOLD)
        paint.textSize=min(w,h)*.062f
        c.drawText("方块闯关",w/2f,32f*d,paint)
        paint.typeface=Paint().typeface;paint.textSize=12f*d;paint.color=Color.GRAY
        c.drawText("第 $level / 50 关",w/2f,53f*d,paint)
        paint.textSize=10f*d;paint.color=Color.LTGRAY
        c.drawText("本关目标：消除整行或整列，收集指定图案",w/2f,70f*d,paint)
        paint.textSize = if (goalTypes.size >= 3) 9f*d else 10.5f*d
        paint.color=Color.rgb(190,190,190)
        val goalLine = goalTypes.joinToString("   ") { type ->
            "${goalLabel(type)} ${collectedByType[type] ?: 0}/${goalTargets[type] ?: 0}"
        }
        c.drawText(goalLine,w/2f,86f*d,paint)
        paint.color=Color.rgb(25,25,25);c.drawRoundRect(boardRect,6f*d,6f*d,paint)
        for(r in 0..9) for(col in 0..9) {
            val x=boardRect.left+col*cell;val y=boardRect.top+r*cell
            val rect=RectF(x+1f*d,y+1f*d,x+cell-1f*d,y+cell-1f*d)
            if(board[r][col]) {
                drawBlock(c,rect)
                if(marks[r][col]>0) drawGoalGlyph(c,rect,marks[r][col])
            } else { paint.color=Color.rgb(43,43,43);c.drawRoundRect(rect,2f*d,2f*d,paint) }
        }
        if(lineClearActive && lineClearPhase%2==0) {
            paint.color=Color.WHITE;paint.alpha=235
            clearingRows.forEach { r -> val y=boardRect.top+r*cell;c.drawRect(boardRect.left,y,boardRect.right,y+cell,paint) }
            clearingCols.forEach { col -> val x=boardRect.left+col*cell;c.drawRect(x,boardRect.top,x+cell,boardRect.bottom,paint) }
            paint.alpha=255
        }
        if(lineClearActive) postInvalidateDelayed(85L)
        for(i in 0..2) pieces[i]?.let { if(!(dragging&&selected==i)) drawPiece(c,it,tray[i]) }
        if(dragging&&selected>=0) {
            val p=pieces[selected]
            val origin=preview
            if(p!=null&&origin!=null) p.cells.forEach { (r,col) ->
                drawBlock(c,RectF(boardRect.left+(origin.second+col)*cell+2f*d,boardRect.top+(origin.first+r)*cell+2f*d,
                    boardRect.left+(origin.second+col+1)*cell-2f*d,boardRect.top+(origin.first+r+1)*cell-2f*d))
            }
            if(p!=null) {
                val (rows,cols)=dims(p);val unit=cell*.96f
                val (left,top)=BlockPuzzleDragGeometry.floatingOrigin(
                    dragX,dragY,rows,cols,unit,dragAnchorX,dragAnchorY
                )
                p.cells.forEach { (r,col)->drawBlock(c,RectF(left+col*unit,top+r*unit,left+(col+1)*unit,top+(r+1)*unit)) }
            }
        }
        drawButton(c,home,"返回");drawButton(c,restart,"重开")
        val won=goalsComplete()
        val lost=!won&&!anyMove()
        if(won||lost) {
            paint.color=0xBB000000.toInt();c.drawRect(0f,0f,w,h,paint)
            paint.color=Color.LTGRAY;paint.textAlign=Paint.Align.CENTER;paint.textSize=25f*d
            c.drawText(if(won)"本关完成！" else "挑战失败",w/2f,h*.48f,paint)
            paint.textSize=14f*d;c.drawText(if(won)"所有图案目标均已完成" else "棋盘已放不下新的方块",w/2f,h*.52f,paint)
            if(won) drawButton(c,next,if(level>=50)"完成全部关卡" else "下一关")
            else drawButton(c,restart,"重新挑战")
        }
    }

    // Same recessed LCD block treatment as classic mode.
    private fun drawBlock(c:Canvas,r:RectF) {
        val size=min(r.width(),r.height()).coerceAtLeast(1f)
        val inset=max(0.8f,size*.075f)
        val outer=RectF(r.left+inset,r.top+inset,r.right-inset,r.bottom-inset)
        val radius=max(1f,size*.08f)
        paint.color=Color.rgb(175,175,175);paint.style=Paint.Style.FILL;c.drawRoundRect(outer,radius,radius,paint)
        val channelInset=max(1f,size*.16f)
        val channel=RectF(outer.left+channelInset,outer.top+channelInset,outer.right-channelInset,outer.bottom-channelInset)
        paint.color=Color.rgb(88,88,88);c.drawRoundRect(channel,radius*.55f,radius*.55f,paint)
        val centerInset=max(1f,size*.23f)
        val center=RectF(outer.left+centerInset,outer.top+centerInset,outer.right-centerInset,outer.bottom-centerInset)
        paint.color=Color.BLACK;c.drawRoundRect(center,radius*.35f,radius*.35f,paint)
        paint.color=Color.rgb(175,175,175);paint.style=Paint.Style.STROKE;paint.strokeWidth=max(.45f,size*.018f)
        val detail=RectF(center.left+size*.035f,center.top+size*.035f,center.right-size*.035f,center.bottom-size*.035f)
        if(detail.width()>1f&&detail.height()>1f)c.drawRoundRect(detail,radius*.22f,radius*.22f,paint)
        paint.style=Paint.Style.FILL
    }
    private fun drawGoalGlyph(c:Canvas, rect:RectF, type:Int) {
        val cx=rect.centerX();val cy=rect.centerY();val radius=min(rect.width(),rect.height())*.24f
        val path=Path()
        when(type) {
            1 -> { path.moveTo(cx,cy-radius);path.lineTo(cx+radius,cy);path.lineTo(cx,cy+radius);path.lineTo(cx-radius,cy);path.close() }
            2 -> { path.moveTo(cx,cy+radius*.88f);path.cubicTo(cx-radius*1.55f,cy-radius*.10f,cx-radius*.95f,cy-radius*1.35f,cx,cy-radius*.48f);path.cubicTo(cx+radius*.95f,cy-radius*1.35f,cx+radius*1.55f,cy-radius*.10f,cx,cy+radius*.88f);path.close() }
            3 -> { for(i in 0 until 8){val angle=(-Math.PI/2.0+i*Math.PI/4.0).toFloat();val rr=if(i%2==0)radius else radius*.28f;val x=cx+kotlin.math.cos(angle)*rr;val y=cy+kotlin.math.sin(angle)*rr;if(i==0)path.moveTo(x,y)else path.lineTo(x,y)};path.close() }
            4 -> { for(i in 0 until 10){val angle=(-Math.PI/2.0+i*Math.PI/5.0).toFloat();val rr=if(i%2==0)radius else radius*.43f;val x=cx+kotlin.math.cos(angle)*rr;val y=cy+kotlin.math.sin(angle)*rr;if(i==0)path.moveTo(x,y)else path.lineTo(x,y)};path.close() }
            else -> { path.moveTo(cx,cy-radius);path.lineTo(cx+radius*.9f,cy+radius*.72f);path.lineTo(cx-radius*.9f,cy+radius*.72f);path.close() }
        }
        paint.color=Color.LTGRAY;paint.style=Paint.Style.STROKE;paint.strokeWidth=max(1f*d,cell*.045f);paint.strokeJoin=Paint.Join.ROUND
        c.drawPath(path,paint);paint.style=Paint.Style.FILL
    }

    private fun goalLabel(type:Int) = when(type) { 1 -> "◇"; 2 -> "♥"; 3 -> "✦"; 4 -> "★"; else -> "△" }

    private fun drawPiece(c:Canvas,p:Piece,box:RectF) {
        val (rows,cols)=dims(p);val unit=min(min(box.width()/(cols+1f),box.height()/(rows+1f)),18f*d)
        val left=box.centerX()-cols*unit/2f;val top=box.centerY()-rows*unit/2f
        p.cells.forEach{(r,col)->drawBlock(c,RectF(left+col*unit,top+r*unit,left+(col+1)*unit,top+(r+1)*unit))}
    }
    private fun drawButton(c:Canvas,r:RectF,label:String) {
        paint.color=Color.rgb(24,24,24);c.drawRoundRect(r,7f*d,7f*d,paint)
        paint.color=Color.LTGRAY;paint.style=Paint.Style.STROKE;paint.strokeWidth=1f*d;c.drawRoundRect(r,7f*d,7f*d,paint);paint.style=Paint.Style.FILL
        paint.textAlign=Paint.Align.CENTER;paint.textSize=13f*d;c.drawText(label,r.centerX(),r.centerY()+4f*d,paint)
    }
    private fun origin(p:Piece,row:Int,col:Int):Pair<Int,Int> {
        val (rows,cols)=dims(p);return (row-rows/2).coerceIn(0,10-rows) to (col-cols/2).coerceIn(0,10-cols)
    }
    private fun updatePreview(x:Float,y:Float) {
        val p=pieces.getOrNull(selected)
        if(p==null){preview=null;return}
        val (rows,cols)=dims(p)
        val dragUnit=cell*.96f
        val (centerX,centerY)=BlockPuzzleDragGeometry.previewCenter(
            x,y,rows,cols,dragUnit,dragAnchorX,dragAnchorY
        )
        preview=BlockPuzzleDragGeometry.snapToLegalOrigin(
            centerX,centerY,boardRect.left,boardRect.top,cell,rows,cols,preview
        ){row,col->fits(p,row,col)}
    }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN->{
                if(home.contains(e.x,e.y)){onHome();return true}
                if(restart.contains(e.x,e.y)){loadLevel();return true}
                if(goalsComplete()&&next.contains(e.x,e.y)){if(level<50){level++;loadLevel()}else onHome();return true}
                if(lineClearActive||goalsComplete()||!anyMove())return true
                dragX=e.x;dragY=e.y;selected=-1;dragAnchorX=.5f;dragAnchorY=1f
                for(i in 0..2) if(tray[i].contains(e.x,e.y)&&pieces[i]!=null){
                    selected=i
                    val piece=pieces[i]!!
                    val (rows,cols)=dims(piece)
                    // Shared grab geometry: identical to classic and timed mode.
                    val anchor=BlockPuzzleDragGeometry.grabAnchor(piece.cells)
                    dragAnchorX=anchor.first
                    dragAnchorY=anchor.second
                    dragging=true;updatePreview(e.x,e.y);invalidate();return true
                }
                return true
            }
            MotionEvent.ACTION_MOVE->{if(dragging){dragX=e.x;dragY=e.y;updatePreview(e.x,e.y);postInvalidateOnAnimation()};return true}
            MotionEvent.ACTION_UP->{
                if(dragging&&selected>=0){updatePreview(e.x,e.y);val at=preview;if(at!=null)place(selected,at.first,at.second)}
                dragging=false;selected=-1;preview=null;invalidate();return true
            }
            MotionEvent.ACTION_CANCEL->{dragging=false;selected=-1;preview=null;invalidate();return true}
        }
        return true
    }
}
