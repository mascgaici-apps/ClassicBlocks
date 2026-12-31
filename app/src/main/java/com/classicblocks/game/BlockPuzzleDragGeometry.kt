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

    /**
     * Snap the landing preview to a nearby legal board origin.
     * The previous legal cell is held until the finger crosses a small dead-band,
     * preventing preview flicker while still switching cleanly to the next cell.
     */
    fun snapToLegalOrigin(
        centerX: Float, centerY: Float,
        boardLeft: Float, boardTop: Float, cell: Float,
        rows: Int, cols: Int,
        previous: Pair<Int, Int>?,
        fits: (Int, Int) -> Boolean
    ): Pair<Int, Int>? {
        val margin = cell * 2.4f
        if (centerX < boardLeft - margin || centerX > boardLeft + cell * 10f + margin ||
            centerY < boardTop - margin || centerY > boardTop + cell * 10f + margin) return null

        val maxRow = 10 - rows
        val maxCol = 10 - cols
        val desiredRow = (centerY - boardTop) / cell - 0.5f - rows / 2f
        val desiredCol = (centerX - boardLeft) / cell - 0.5f - cols / 2f

        // Keep the current legal preview briefly as the finger crosses a grid line.
        if (previous != null && previous.first in 0..maxRow && previous.second in 0..maxCol &&
            fits(previous.first, previous.second) &&
            kotlin.math.abs(desiredRow - previous.first) <= 0.62f &&
            kotlin.math.abs(desiredCol - previous.second) <= 0.62f) return previous

        val row = kotlin.math.floor(desiredRow + 0.5f).toInt().coerceIn(0, maxRow)
        val col = kotlin.math.floor(desiredCol + 0.5f).toInt().coerceIn(0, maxCol)
        if (fits(row, col)) return row to col

        // If the directly targeted cell is occupied, attract to the closest
        // legal placement within a little over one cell; farther placements stay hidden.
        var best: Pair<Int, Int>? = null
        var bestDistance = 1.21f * 1.21f
        for (r in maxOf(0, row - 2)..minOf(maxRow, row + 2)) {
            for (c in maxOf(0, col - 2)..minOf(maxCol, col + 2)) {
                if (!fits(r, c)) continue
                val dr = r - desiredRow
                val dc = c - desiredCol
                val distance = dr * dr + dc * dc
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = r to c
                }
            }
        }
        return best
    }
}
