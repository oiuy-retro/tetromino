package com.oiuy.tetromino.ui

import com.oiuy.tetromino.game.Game

/** Axis-aligned rectangle in pixels, top-left origin (Compose coordinates). */
data class LayoutRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height

    fun overlaps(other: LayoutRect, epsilon: Float = 0.5f): Boolean =
        x + epsilon < other.right && right - epsilon > other.x &&
            y + epsilon < other.bottom && bottom - epsilon > other.y

    fun isInside(outer: LayoutRect, epsilon: Float = 0.5f): Boolean =
        x >= outer.x - epsilon && y >= outer.y - epsilon &&
            right <= outer.right + epsilon && bottom <= outer.bottom + epsilon
}

/**
 * Positions for the play area (the space below the score bar, after system insets).
 * All values are in pixels.
 */
data class GameLayout(
    val cell: Float,
    val previewCount: Int,
    val group: LayoutRect,
    val field: LayoutRect,
    val nextCircle: LayoutRect,
    val nextLabel: LayoutRect,
    val previews: List<LayoutRect>,
    val holdCircle: LayoutRect,
    val holdLabel: LayoutRect,
    val divider: LayoutRect?,
    /** Pixel size for NEXT/HOLD labels, clamped so font scale cannot overflow the label box. */
    val labelTextPx: Float,
) {
    fun allRects(): List<LayoutRect> = buildList {
        add(field)
        add(nextCircle)
        addAll(previews)
        add(holdCircle)
        divider?.let { add(it) }
    }
}

/**
 * Responsive game-board layout.
 *
 * The field is [Game.WIDTH] by [Game.VISIBLE_HEIGHT] cells. Next previews pack from the
 * left of a top row; hold sits at the far right of that row in a circle the same size as
 * the primary next piece, separated by a gap and a thin divider. The whole group is
 * centered in the available area.
 *
 * cell = min(availW / widthInCells, availH / heightInCells), so the same math works for
 * any size or aspect ratio. Nothing is hardcoded in dp.
 */
object GameLayoutMath {
    const val COLS = Game.WIDTH
    const val ROWS = Game.VISIBLE_HEIGHT
    const val FULL_PREVIEWS = 5
    const val COMPACT_PREVIEWS = 3
    const val MIN_CIRCLE_PX = 40f

    /** Next/hold diameter as a fraction of the other; smaller previews are 0.72 of that. */
    private const val SMALL_TO_NEXT = 0.72f
    private const val ITEM_GAP_CELLS = 0.15f
    private const val HOLD_GAP_CELLS = 0.40f
    private const val DIVIDER_CELLS = 0.08f
    private const val LABEL_CELLS = 0.45f
    private const val STRIP_FIELD_GAP_CELLS = 0.25f
    private const val PAD_CELLS = 0.20f

    fun compute(availW: Float, availH: Float): GameLayout {
        require(availW > 0f && availH > 0f) { "available size must be positive" }
        val full = layout(availW, availH, FULL_PREVIEWS)
        if (full.nextCircle.width >= MIN_CIRCLE_PX) return full
        val compact = layout(availW, availH, COMPACT_PREVIEWS)
        return if (compact.nextCircle.width >= full.nextCircle.width) compact else full
    }

    private data class Strip(
        val nextDia: Float,
        val smallDia: Float,
        val itemGap: Float,
        val holdGap: Float,
        val label: Float,
        val stripGap: Float,
        val pad: Float,
        val dividerW: Float,
    ) {
        val stripHeight: Float get() = label + nextDia + stripGap
        val widthCells: Float get() = COLS + 2 * pad
        val heightCells: Float get() = ROWS + stripHeight + 2 * pad
    }

    private fun strip(n: Int): Strip {
        val smallers = n - 1
        // 2 * nextDia + smallers * (smallDia + itemGap) + holdGap = COLS
        val coeff = 2f + SMALL_TO_NEXT * smallers
        val constant = smallers * ITEM_GAP_CELLS + HOLD_GAP_CELLS
        val nextDia = ((COLS - constant) / coeff).coerceAtLeast(0.8f)
        return Strip(
            nextDia = nextDia,
            smallDia = SMALL_TO_NEXT * nextDia,
            itemGap = ITEM_GAP_CELLS,
            holdGap = HOLD_GAP_CELLS,
            label = LABEL_CELLS,
            stripGap = STRIP_FIELD_GAP_CELLS,
            pad = PAD_CELLS,
            dividerW = DIVIDER_CELLS,
        )
    }

    private fun layout(availW: Float, availH: Float, n: Int): GameLayout {
        val s = strip(n)
        val cell = minOf(availW / s.widthCells, availH / s.heightCells).coerceAtLeast(1f)
        val groupW = s.widthCells * cell
        val groupH = s.heightCells * cell
        val gx = (availW - groupW) / 2f
        val gy = (availH - groupH) / 2f
        val pad = s.pad * cell
        val innerX = gx + pad
        val innerY = gy + pad
        val innerW = COLS * cell

        val labelH = s.label * cell
        val dn = s.nextDia * cell
        val ds = s.smallDia * cell
        val itemGap = s.itemGap * cell
        val labelTextPx = (cell * 0.32f).coerceIn(8f, 18f)

        val nextLabel = LayoutRect(innerX, innerY, dn, labelH)
        val nextCircle = LayoutRect(innerX, innerY + labelH, dn, dn)

        val previewY = innerY + labelH + (dn - ds) / 2f
        var x = innerX + dn + itemGap
        val previews = List(n - 1) {
            LayoutRect(x, previewY, ds, ds).also { x += ds + itemGap }
        }

        val holdX = innerX + innerW - dn
        val holdLabel = LayoutRect(holdX, innerY, dn, labelH)
        val holdCircle = LayoutRect(holdX, innerY + labelH, dn, dn)

        val leftRight = previews.lastOrNull()?.right ?: nextCircle.right
        val mid = (leftRight + holdX) / 2f
        val divW = (s.dividerW * cell).coerceAtLeast(1f)
        val divider = if (holdX - leftRight > divW * 3f) {
            LayoutRect(mid - divW / 2f, nextCircle.y, divW, dn)
        } else {
            null
        }

        val fieldY = innerY + labelH + dn + s.stripGap * cell
        val field = LayoutRect(innerX, fieldY, innerW, ROWS * cell)
        val group = LayoutRect(gx, gy, groupW, groupH)
        return GameLayout(
            cell = cell,
            previewCount = n,
            group = group,
            field = field,
            nextCircle = nextCircle,
            nextLabel = nextLabel,
            previews = previews,
            holdCircle = holdCircle,
            holdLabel = holdLabel,
            divider = divider,
            labelTextPx = labelTextPx,
        )
    }
}
