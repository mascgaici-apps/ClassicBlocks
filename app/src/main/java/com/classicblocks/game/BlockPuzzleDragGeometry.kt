package com.classicblocks.game

/**
 * One source of truth for block-puzzle thumb-avoidance geometry.
 * Stage, classic and timed modes share the same grab, floating and preview math.
 */
internal object BlockPuzzleDragGeometry {
    /** Grip near the center of the lowest occupied block, with stage-mode clearance. */
    fun grabAnchor(cells: List<Pair<Int, Int>>): Pair<Float, Float> {
        val rows = cells.maxOf { it.first } + 1
        val cols = cells.maxOf { it.second } + 1
        val lowestRow = cells.maxOf { it.first }
        val bottomCells = cells.filter { it.first == lowestRow }
        val gripCell = bottomCells.minBy { kotlin.math.abs(it.second + 0.5f - cols / 2f) }
        return (gripCell.second + 0.5f) / cols.toFloat() to
            (gripCell.first + 4f) / rows.toFloat()
    }

    /** Position of the enlarged floating piece relative to the finger. */
    fun floatingOrigin(fingerX: Float, fingerY: Float, rows: Int, cols: Int,
        unit: Float, anchorX: Float, anchorY: Float): Pair<Float, Float> =
        (fingerX - cols * unit * anchorX) to (fingerY - rows * unit * anchorY)

    /** Finger-relative center used to calculate the landing preview. */
    fun previewCenter(fingerX: Float, fingerY: Float, rows: Int, cols: Int,
        unit: Float, anchorX: Float, anchorY: Float): Pair<Float, Float> =
        (fingerX + (0.5f - anchorX) * cols * unit) to
            (fingerY + (0.5f - anchorY) * rows * unit)
}
