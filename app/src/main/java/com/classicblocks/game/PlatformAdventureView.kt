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
import kotlin.math.max
import kotlin.math.min

class PlatformAdventureView(context: Context, private val onExit: () -> Unit) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handler = Handler(Looper.getMainLooper())
    private val worldWidth = 3000f
    private var level = 1
    private val maxLevel = 5
    private var controlSizeFactor = 1f
    private val sizeMinusRect = RectF()
    private val sizePlusRect = RectF()
    private val floorY = 390f
    private val heroW = 28f
    private val heroH = 38f
    private var heroX = 48f
    private var heroY = floorY - heroH
    private var vx = 0f
    private var vy = 0f
    private var grounded = true
    private var facing = 1
    private var leftHeld = false
    private var rightHeld = false
    private var jumpHeld = false
    private var jumpBuffer = 0f
    private var coyoteTime = 0f
    private var editControls = false
    private var draggingControl = -1
    private var dragDx = 0f
    private var dragDy = 0f
    private val settingsRect = RectF()
    private var cameraX = 0f
    private var coins = 0
    private var lives = 3
    private var gameOver = false
    private var won = false
    private var paused = false
    private var lastFrame = System.nanoTime()
    private var scale = 1f
    private var gameBottom = 0f
    private val leftRect = RectF()
    private val rightRect = RectF()
    private val jumpRect = RectF()
    private val pauseRect = RectF()
    private val platforms = mutableListOf(
        RectF(260f, 300f, 410f, 320f), RectF(520f, 260f, 650f, 280f),
        RectF(820f, 305f, 1010f, 325f), RectF(1160f, 250f, 1320f, 270f),
        RectF(1510f, 300f, 1690f, 320f), RectF(1900f, 250f, 2070f, 270f),
        RectF(2290f, 300f, 2470f, 320f)
    )
    private val blocks = mutableListOf(
        RectF(180f, 300f, 220f, 340f), RectF(440f, 255f, 480f, 295f),
        RectF(700f, 285f, 740f, 325f), RectF(1080f, 245f, 1120f, 285f),
        RectF(1390f, 290f, 1430f, 330f), RectF(1780f, 250f, 1820f, 290f),
        RectF(2160f, 285f, 2200f, 325f)
    )
    private val coinSpots = mutableListOf(
        200f to 270f, 330f to 250f, 560f to 220f, 600f to 220f,
        870f to 265f, 930f to 265f, 1200f to 210f, 1260f to 210f,
        1550f to 260f, 1610f to 260f, 1940f to 210f, 2000f to 210f,
        2340f to 260f, 2400f to 260f, 2650f to 340f
    )
    private val collected = BooleanArray(coinSpots.size)
    private data class Enemy(var x: Float, var y: Float, var dir: Int = -1, var alive: Boolean = true)
    private val enemies = mutableListOf(
        Enemy(370f, floorY - 26f), Enemy(760f, floorY - 26f),
        Enemy(1080f, floorY - 26f), Enemy(1450f, floorY - 26f),
        Enemy(1840f, floorY - 26f), Enemy(2220f, floorY - 26f),
        Enemy(2580f, floorY - 26f)
    )
    private val loop = object : Runnable {
        override fun run() {
            val now = System.nanoTime()
            val dt = ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.04f)
            lastFrame = now
            if (!paused && !gameOver && !won) updateGame(dt)
            postInvalidateOnAnimation()
            handler.postDelayed(this, 16L)
        }
    }

    init {
        isFocusable = true
        handler.post(loop)
    }

    private fun updateGame(dt: Float) {
        val direction = (if (rightHeld) 1 else 0) - (if (leftHeld) 1 else 0)
        if (direction != 0) facing = direction
        vx = direction * 190f
        heroX = (heroX + vx * dt).coerceIn(0f, worldWidth - heroW)
        val oldTop = heroY
        val oldBottom = heroY + heroH
        if (grounded) coyoteTime = 0.10f else coyoteTime = (coyoteTime - dt).coerceAtLeast(0f)
        jumpBuffer = (jumpBuffer - dt).coerceAtLeast(0f)
        if (jumpBuffer > 0f && (grounded || coyoteTime > 0f)) { vy = -510f; grounded = false; coyoteTime = 0f; jumpBuffer = 0f }
        vy += 1050f * dt
        heroY += vy * dt
        grounded = false
        if (heroY + heroH >= floorY) {
            heroY = floorY - heroH
            vy = 0f
            grounded = true
        }
        for (r in platforms) {
            val horizontal = heroX + heroW > r.left && heroX < r.right
            if (horizontal && oldBottom <= r.top + 8f && heroY + heroH >= r.top && vy >= 0f) {
                heroY = r.top - heroH
                vy = 0f
                grounded = true
            }
        }
        for (r in blocks.toList()) {
            val horizontal = heroX + heroW > r.left + 2f && heroX < r.right - 2f
            if (!horizontal) continue
            if (vy < 0f && oldTop >= r.bottom - 5f && heroY <= r.bottom) { heroY = r.bottom; vy = 0f; jumpBuffer = 0f; blocks.remove(r); coins += 1 }
            else if (vy >= 0f && oldBottom <= r.top + 5f && heroY + heroH >= r.top) { heroY = r.top - heroH; vy = 0f; grounded = true }
        }
        for (i in coinSpots.indices) {
            if (!collected[i]) {
                val (cx, cy) = coinSpots[i]
                if (RectF(heroX, heroY, heroX + heroW, heroY + heroH).contains(cx, cy)) {
                    collected[i] = true
                    coins++
                }
            }
        }
        for (enemy in enemies) if (enemy.alive) {
            enemy.x += enemy.dir * (48f + (level - 1) * 9f) * dt
            if (enemy.x < 330f || enemy.x > worldWidth - 100f) enemy.dir *= -1
            val hit = RectF(heroX, heroY, heroX + heroW, heroY + heroH)
                .intersect(RectF(enemy.x, enemy.y, enemy.x + 28f, enemy.y + 26f))
            if (hit) {
                if (vy > 100f && oldBottom < enemy.y + 12f) {
                    enemy.alive = false
                    vy = -330f
                } else {
                    lives--
                    heroX = max(0f, heroX - 90f)
                    heroY = floorY - heroH
                    vy = 0f
                    if (lives <= 0) gameOver = true
                }
            }
        }
        cameraX = (heroX - (width / scale) * 0.38f).coerceIn(0f, worldWidth - width / scale)
        if (heroX >= worldWidth - 110f) won = true
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        c.drawColor(Color.BLACK)
        val w = width.toFloat()
        val h = height.toFloat()
        gameBottom = h * 0.76f
        scale = min(w / 520f, gameBottom / 430f).coerceAtLeast(0.55f)
        val visibleWorld = w / scale
        cameraX = cameraX.coerceIn(0f, max(0f, worldWidth - visibleWorld))
        c.save()
        c.scale(scale, scale)
        c.translate(-cameraX, 0f)
        drawWorld(c, visibleWorld)
        c.restore()
        drawHud(c, w, h)
        drawControls(c, w, h)
        if (paused || gameOver || won) drawOverlay(c, w, h)
    }

    private fun drawWorld(c: Canvas, visible: Float) {
        p.style = Paint.Style.FILL
        p.color = Color.rgb(28, 28, 28)
        c.drawRect(cameraX, 0f, cameraX + visible, floorY, p)
        p.color = Color.rgb(75, 75, 75)
        c.drawRect(cameraX, floorY, cameraX + visible, floorY + 16f, p)
        p.color = Color.LTGRAY
        var x = (cameraX / 40f).toInt() * 40f
        while (x < cameraX + visible + 40f) {
            c.drawRect(x, floorY + 16f, x + 2f, floorY + 20f, p)
            x += 40f
        }
        for (r in platforms) drawTile(c, r, false)
        for (r in blocks) drawTile(c, r, true)
        for (i in coinSpots.indices) if (!collected[i]) {
            val (cx, cy) = coinSpots[i]
            p.color = Color.LTGRAY
            c.drawOval(cx - 7f, cy - 10f, cx + 7f, cy + 10f, p)
            p.color = Color.DKGRAY
            c.drawRect(cx - 1f, cy - 6f, cx + 1f, cy + 6f, p)
        }
        for (e in enemies) if (e.alive) {
            p.color = Color.LTGRAY
            c.drawRoundRect(e.x, e.y, e.x + 28f, e.y + 24f, 6f, 6f, p)
            p.color = Color.BLACK
            c.drawCircle(e.x + 8f, e.y + 9f, 2.5f, p)
            c.drawCircle(e.x + 20f, e.y + 9f, 2.5f, p)
            c.drawRect(e.x + 5f, e.y + 19f, e.x + 23f, e.y + 22f, p)
        }
        drawHero(c)
        p.color = Color.LTGRAY
        p.strokeWidth = 4f
        c.drawLine(2860f, floorY, 2860f, 230f, p)
        c.drawCircle(2875f, 245f, 13f, p)
        p.color = Color.BLACK
        c.drawCircle(2879f, 245f, 3f, p)
    }

    private fun drawTile(c: Canvas, r: RectF, question: Boolean) {
        p.color = Color.LTGRAY
        c.drawRect(r, p)
        p.color = Color.DKGRAY
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        c.drawRect(r, p)
        p.style = Paint.Style.FILL
        p.color = Color.BLACK
        c.drawRect(r.left + 5f, r.top + 5f, r.right - 5f, r.bottom - 5f, p)
        p.color = Color.LTGRAY
        p.textAlign = Paint.Align.CENTER
        p.textSize = 24f
        p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(if (question) "?" else "砖", r.centerX(), r.centerY() + 8f, p)
    }

    private fun drawHero(c: Canvas) {
        p.color = Color.DKGRAY
        c.drawRect(heroX + 2f, heroY + 2f, heroX + 26f, heroY + 9f, p)
        c.drawRect(heroX + 6f, heroY - 2f, heroX + 22f, heroY + 4f, p)
        p.color = Color.LTGRAY
        c.drawRect(heroX + 5f, heroY + 9f, heroX + 23f, heroY + 20f, p)
        p.color = Color.BLACK
        val eyeX = if (facing > 0) heroX + 18f else heroX + 8f
        c.drawRect(eyeX, heroY + 12f, eyeX + 3f, heroY + 15f, p)
        p.color = Color.DKGRAY
        c.drawRect(heroX + 3f, heroY + 20f, heroX + 25f, heroY + 32f, p)
        p.color = Color.LTGRAY
        c.drawRect(heroX + 1f, heroY + 23f, heroX + 5f, heroY + 29f, p)
        c.drawRect(heroX + 23f, heroY + 23f, heroX + 27f, heroY + 29f, p)
        p.color = Color.BLACK
        c.drawRect(heroX + 3f, heroY + 31f, heroX + 13f, heroY + 38f, p)
        c.drawRect(heroX + 16f, heroY + 31f, heroX + 26f, heroY + 38f, p)
    }

    private fun drawHud(c: Canvas, w: Float, h: Float) {
        p.color = Color.LTGRAY
        p.textSize = (min(w, h) * 0.045f).coerceIn(14f, 23f)
        p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.LEFT
        c.drawText("第 $level/$maxLevel 关  金币 $coins", 14f, 28f, p)
        c.drawText("生命 $lives", w * 0.39f, 28f, p)
        p.textAlign = Paint.Align.RIGHT
        c.drawText("终点 →", w - 14f, 28f, p)
        p.textAlign = Paint.Align.LEFT
    }

    private fun drawControls(c: Canvas, w: Float, h: Float) {
        val size = (min(w * 0.23f, h * 0.20f).coerceIn(76f, 112f) * controlSizeFactor).coerceIn(56f, 150f)
        val prefs = context.getSharedPreferences("platform_controls", Context.MODE_PRIVATE)
        controlSizeFactor = prefs.getFloat("control_size_factor", controlSizeFactor).coerceIn(0.65f, 1.35f)
        val defaultY = h * 0.78f
        if (leftRect.isEmpty) {
            val lx = prefs.getFloat("left_x", 18f); val ly = prefs.getFloat("left_y", defaultY)
            val rx = prefs.getFloat("right_x", 30f + size); val ry = prefs.getFloat("right_y", defaultY)
            val jx = prefs.getFloat("jump_x", w - size - 22f); val jy = prefs.getFloat("jump_y", defaultY)
            leftRect.set(lx, ly, lx + size, ly + size); rightRect.set(rx, ry, rx + size, ry + size); jumpRect.set(jx, jy, jx + size, jy + size)
        } else {
            leftRect.right = leftRect.left + size; leftRect.bottom = leftRect.top + size
            rightRect.right = rightRect.left + size; rightRect.bottom = rightRect.top + size
            jumpRect.right = jumpRect.left + size; jumpRect.bottom = jumpRect.top + size
        }
        pauseRect.set(w - 54f, 8f, w - 8f, 42f)
        settingsRect.set(w - 110f, 8f, w - 60f, 42f)
        drawButton(c, leftRect, "←", leftHeld); drawButton(c, rightRect, "→", rightHeld); drawButton(c, jumpRect, "跳", jumpHeld)
        p.color = if (editControls) Color.LTGRAY else Color.DKGRAY
        c.drawRoundRect(settingsRect, 8f, 8f, p)
        p.color = if (editControls) Color.BLACK else Color.LTGRAY
        p.textSize = 17f; p.textAlign = Paint.Align.CENTER
        c.drawText(if (editControls) "完成" else "布局", settingsRect.centerX(), settingsRect.centerY() + 6f, p)
        p.textAlign = Paint.Align.LEFT
        if (editControls) {
            sizeMinusRect.set(w - 164f, 48f, w - 118f, 88f)
            sizePlusRect.set(w - 108f, 48f, w - 62f, 88f)
            drawButton(c, sizeMinusRect, "−", false)
            drawButton(c, sizePlusRect, "+", false)
            p.color = Color.LTGRAY; p.textSize = 14f; p.textAlign = Paint.Align.CENTER
            c.drawText("拖动按键调整位置；− / + 调整大小", w / 2f, h - 12f, p)
            p.textAlign = Paint.Align.LEFT
        }
    }

    private fun drawButton(c: Canvas, r: RectF, label: String, active: Boolean) {
        p.color = if (active) Color.LTGRAY else Color.rgb(35, 35, 35)
        c.drawRoundRect(r, 12f, 12f, p)
        p.color = if (active) Color.BLACK else Color.LTGRAY
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        c.drawRoundRect(r, 12f, 12f, p)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.textSize = 30f
        p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(label, r.centerX(), r.centerY() + 10f, p)
        p.textAlign = Paint.Align.LEFT
    }

    private fun drawOverlay(c: Canvas, w: Float, h: Float) {
        p.color = 0xCC000000.toInt()
        c.drawRect(0f, 0f, w, h, p)
        p.color = Color.LTGRAY
        p.textAlign = Paint.Align.CENTER
        p.textSize = 34f
        p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(when { won -> "关卡完成！"; gameOver -> "游戏结束"; else -> "暂停" }, w / 2f, h * 0.42f, p)
        p.textSize = 17f
        c.drawText("第 $level 关   金币：$coins", w / 2f, h * 0.49f, p)
        c.drawText(if (won && level < maxLevel) "点击进入下一关" else "点击屏幕继续 / 重新开始", w / 2f, h * 0.57f, p)
        p.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x
        val y = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (paused || gameOver || won) {
                    if (won && level < maxLevel) advanceLevel() else if (gameOver || won) resetGame() else paused = false
                    return true
                }
                val index = e.actionIndex
                val px = e.getX(index); val py = e.getY(index)
                if (settingsRect.contains(px, py)) { editControls = !editControls; leftHeld = false; rightHeld = false; jumpHeld = false; return true }
                if (pauseRect.contains(px, py)) { paused = true; leftHeld = false; rightHeld = false; jumpHeld = false; return true }
                if (editControls && sizeMinusRect.contains(px, py)) { controlSizeFactor = (controlSizeFactor - 0.1f).coerceAtLeast(0.65f); context.getSharedPreferences("platform_controls", Context.MODE_PRIVATE).edit().putFloat("control_size_factor", controlSizeFactor).apply(); leftRect.setEmpty(); invalidate(); return true }
                if (editControls && sizePlusRect.contains(px, py)) { controlSizeFactor = (controlSizeFactor + 0.1f).coerceAtMost(1.35f); context.getSharedPreferences("platform_controls", Context.MODE_PRIVATE).edit().putFloat("control_size_factor", controlSizeFactor).apply(); leftRect.setEmpty(); invalidate(); return true }
                if (editControls) {
                    draggingControl = when { leftRect.contains(px, py) -> 0; rightRect.contains(px, py) -> 1; jumpRect.contains(px, py) -> 2; else -> -1 }
                    val r = when (draggingControl) { 0 -> leftRect; 1 -> rightRect; 2 -> jumpRect; else -> null }
                    if (r != null) { dragDx = px - r.left; dragDy = py - r.top }
                    return true
                }
                updateHeldControls(e, triggerJumpAt = index)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (editControls && draggingControl >= 0) {
                    val r = when (draggingControl) { 0 -> leftRect; 1 -> rightRect; else -> jumpRect }
                    r.offsetTo((e.getX(0) - dragDx).coerceIn(0f, width - r.width()), (e.getY(0) - dragDy).coerceIn(48f, height - r.height()))
                    return true
                }
                updateHeldControls(e)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                updateHeldControls(e, skipIndex = e.actionIndex)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (editControls && draggingControl >= 0) context.getSharedPreferences("platform_controls", Context.MODE_PRIVATE).edit().putFloat("left_x", leftRect.left).putFloat("left_y", leftRect.top).putFloat("right_x", rightRect.left).putFloat("right_y", rightRect.top).putFloat("jump_x", jumpRect.left).putFloat("jump_y", jumpRect.top).apply()
                draggingControl = -1
                leftHeld = false; rightHeld = false; jumpHeld = false
                return true
            }
        }
        return true
    }

    private fun updateHeldControls(e: MotionEvent, skipIndex: Int = -1, triggerJumpAt: Int = -1) {
        val wasJumpHeld = jumpHeld
        leftHeld = false
        rightHeld = false
        jumpHeld = false
        for (i in 0 until e.pointerCount) {
            if (i == skipIndex) continue
            val px = e.getX(i)
            val py = e.getY(i)
            if (leftRect.contains(px, py)) leftHeld = true
            if (rightRect.contains(px, py)) rightHeld = true
            if (jumpRect.contains(px, py)) jumpHeld = true
        }
        // Buffer a jump on a fresh press, or when a held finger slides into the jump area.
        if (jumpHeld && (!wasJumpHeld || triggerJumpAt >= 0)) jumpBuffer = 0.16f
    }

    private fun resetGame() {
        level = 1
        heroX = 48f; heroY = floorY - heroH; vx = 0f; vy = 0f
        coins = 0; lives = 3; gameOver = false; won = false; paused = false; cameraX = 0f
        for (i in collected.indices) collected[i] = false
        loadLevelGeometry()
    }

    private fun advanceLevel() {
        if (level >= maxLevel) { resetGame(); return }
        level++
        won = false
        gameOver = false
        paused = false
        lives = (lives + 1).coerceAtMost(5)
        heroX = 48f; heroY = floorY - heroH; vx = 0f; vy = 0f
        cameraX = 0f
        loadLevelGeometry()
    }

    private fun loadLevelGeometry() {
        platforms.clear()
        val basePlatforms = listOf(
            RectF(260f, 300f, 410f, 320f), RectF(520f, 260f, 650f, 280f),
            RectF(820f, 305f, 1010f, 325f), RectF(1160f, 250f, 1320f, 270f),
            RectF(1510f, 300f, 1690f, 320f), RectF(1900f, 250f, 2070f, 270f),
            RectF(2290f, 300f, 2470f, 320f)
        )
        basePlatforms.forEach { r -> platforms.add(RectF(r.left, (r.top + ((level - 1) % 3) * 12f).coerceAtMost(340f), r.right, (r.bottom + ((level - 1) % 3) * 12f).coerceAtMost(360f))) }
        if (level >= 2) platforms.add(RectF(680f, 215f, 790f, 235f))
        if (level >= 3) platforms.add(RectF(1350f, 205f, 1480f, 225f))
        if (level >= 4) platforms.add(RectF(2080f, 205f, 2220f, 225f))
        if (level >= 5) platforms.add(RectF(2500f, 230f, 2670f, 250f))
        blocks.clear()
        val baseBlocks = listOf(
            RectF(180f, 300f, 220f, 340f), RectF(440f, 255f, 480f, 295f),
            RectF(700f, 285f, 740f, 325f), RectF(1080f, 245f, 1120f, 285f),
            RectF(1390f, 290f, 1430f, 330f), RectF(1780f, 250f, 1820f, 290f),
            RectF(2160f, 285f, 2200f, 325f)
        )
        baseBlocks.forEach { blocks.add(RectF(it)) }
        if (level >= 2) blocks.add(RectF(900f, 240f, 940f, 280f))
        if (level >= 3) blocks.add(RectF(1600f, 250f, 1640f, 290f))
        if (level >= 4) blocks.add(RectF(2380f, 245f, 2420f, 285f))
        for (i in collected.indices) collected[i] = false
        enemies.clear()
        val positions = listOf(370f,760f,1080f,1450f,1840f,2220f,2580f)
        positions.forEachIndexed { i, x -> enemies.add(Enemy(x + ((level - 1) % 2) * 35f, floorY - 26f, if ((i + level) % 2 == 0) -1 else 1)) }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(loop)
        super.onDetachedFromWindow()
    }
}
