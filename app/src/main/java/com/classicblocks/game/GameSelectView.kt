package com.classicblocks.game

import android.animation.ValueAnimator
import android.content.Context
import android.view.animation.DecelerateInterpolator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

class GameSelectView(context: Context, private val onSelect: (String) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val options = listOf("俄罗斯方块", "五子棋", "贪食蛇", "2048", "军棋", "象棋", "方块拼图", "超级玛丽", "斗地主", "地方麻将")
    private val ids = listOf("tetris", "gomoku", "snake", "2048", "army", "xiangqi", "blockpuzzle", "platformer", "doudizhu", "mahjong")

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val rowRects = Array(options.size) { RectF() }
    private var scrollY = 0f
    private var downY = 0f
    private var downScrollY = 0f
    private var dragging = false
    private var listTop = 0f
    private var listBottom = 0f
    private var rowHeight = 0f
    private var maxScroll = 0f
    private var visualFocus = 0f
    private var focusAnimator: ValueAnimator? = null
    private var flingAnimator: ValueAnimator? = null
    private var velocityTracker: VelocityTracker? = null
    private var lastFocusTarget = -1

    private val normalText = Color.rgb(174, 174, 174)
    private val selectedText = Color.WHITE

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)

        val w = width.toFloat()
        val h = height.toFloat()
        val unit = min(w, h)

        paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.rgb(205, 205, 205)
        paint.textSize = (unit * .068f).coerceIn(23f * density, 36f * density)
        canvas.drawText("掌机游戏", w / 2f, h * .135f, paint)

        paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        paint.color = Color.GRAY
        paint.textSize = (unit * .023f).coerceIn(10f * density, 14f * density)
        canvas.drawText("CLASSIC HANDHELD COLLECTION", w / 2f, h * .185f, paint)

        listTop = h * .245f
        listBottom = h * .895f
        val viewportHeight = (listBottom - listTop).coerceAtLeast(1f)
        // Keep eight entries visible; additional games are reached by vertical swiping.
        rowHeight = viewportHeight / 8f
        // Keep the focused row near the vertical center while allowing the first and last games to be selected.
        maxScroll = ((options.size - 1) * rowHeight).coerceAtLeast(0f)
        scrollY = scrollY.coerceIn(0f, maxScroll)

        canvas.save()
        canvas.clipRect(0f, listTop, w, listBottom)
        options.indices.forEach { index ->
            // Virtual leading/trailing space lets the first and last entries reach the focus line.
            val centerY = listTop + (index + 4f) * rowHeight - scrollY
            val rect = RectF(0f, centerY - rowHeight / 2f, w, centerY + rowHeight / 2f)
            rowRects[index] = rect

            val selected = index == visualFocus.roundToInt().coerceIn(options.indices)
            paint.style = Paint.Style.FILL
            paint.typeface = android.graphics.Typeface.create(
                "sans-serif",
                if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL
            )
            paint.textAlign = Paint.Align.CENTER
            paint.color = if (selected) selectedText else normalText
            val baseSize = min(rowHeight * .39f, unit * .041f).coerceAtLeast(13f * density)
            paint.textSize = if (selected) baseSize * 1.22f else baseSize * .84f
            canvas.drawText(options[index], w / 2f, centerY + paint.textSize * .34f, paint)
        }
        canvas.restore()

        paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        paint.color = Color.GRAY
        paint.textSize = (unit * .022f).coerceIn(10f * density, 13f * density)
        canvas.drawText("上下滑动选择游戏", w / 2f, h * .955f, paint)
    }

    private fun focusedIndex(): Int {
        if (rowHeight <= 0f) return 0
        return (scrollY / rowHeight).roundToInt().coerceIn(options.indices)
    }

    private fun updateFocusAnimation() {
        val target = focusedIndex()
        if (target == lastFocusTarget) return
        lastFocusTarget = target
        focusAnimator?.cancel()
        focusAnimator = ValueAnimator.ofFloat(visualFocus, target.toFloat()).apply {
            duration = 125L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                visualFocus = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun hitIndex(x: Float, y: Float): Int {
        if (y < listTop || y >= listBottom) return -1
        if (x < 0f || x > width.toFloat()) return -1
        return options.indices.firstOrNull { rowRects[it].contains(x, y) } ?: -1
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                flingAnimator?.cancel()
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
                downY = event.y
                downScrollY = scrollY
                dragging = false
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dy = event.y - downY
                if (!dragging && abs(dy) > touchSlop) {
                    dragging = true
                }
                if (dragging) {
                    scrollY = (downScrollY - dy).coerceIn(0f, maxScroll)
                    updateFocusAnimation()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000)
                val fingerVelocityY = velocityTracker?.yVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null
                val tapped = if (!dragging) hitIndex(event.x, event.y) else -1
                if (tapped >= 0) {
                    focusAnimator?.cancel()
                    visualFocus = tapped.toFloat()
                    lastFocusTarget = tapped
                    onSelect(ids[tapped])
                } else if (dragging) {
                    // Finger-held movement remains direct; release adds only a short glide.
                    val scrollVelocity = -fingerVelocityY
                    if (abs(scrollVelocity) > 650f && rowHeight > 0f) {
                        val glide = (scrollVelocity * 0.10f).coerceIn(-rowHeight * 0.55f, rowHeight * 0.55f)
                        val target = (scrollY + glide).coerceIn(0f, maxScroll)
                        if (abs(target - scrollY) > 1f) {
                            flingAnimator?.cancel()
                            flingAnimator = ValueAnimator.ofFloat(scrollY, target).apply {
                                duration = 190L
                                interpolator = DecelerateInterpolator(1.6f)
                                addUpdateListener {
                                    scrollY = (it.animatedValue as Float).coerceIn(0f, maxScroll)
                                    updateFocusAnimation()
                                    invalidate()
                                }
                                start()
                            }
                        }
                    }
                }
                invalidate()
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.recycle()
                velocityTracker = null
                flingAnimator?.cancel()
                dragging = false
                invalidate()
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
