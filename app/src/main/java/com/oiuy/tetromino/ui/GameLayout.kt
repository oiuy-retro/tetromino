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

/** Pixel typography for the HUD and NEXT/HOLD labels, derived from available width. */
data class GameTypography(
    val valuePx: Float,
    val captionPx: Float,
    val clearPx: Float,
    val previewLabelPx: Float,
    /** Tight score-row height: caption + value with little leading, plus a little padding. */
    val scoreRowHeightPx: Float,
    /** Clear-text band, only as tall as the line of text. */
    val clearBandHeightPx: Float,
) {
    val hudHeightPx: Float get() = scoreRowHeightPx + clearBandHeightPx

    /**
     * Pause button diameter for the top-right corner. Taken from the score row height so the
     * button always fits inside that row (no clipping).
     */
    val pauseButtonPx: Float get() = scoreRowHeightPx * PAUSE_BUTTON_ROW_FRACTION

    companion object {
        const val PAUSE_BUTTON_ROW_FRACTION = 0.9f
    }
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
    /** Pixel size for NEXT/HOLD labels, shrunk if needed so the word fits in the box. */
    val labelTextPx: Float,
    val typography: GameTypography,
    val marginPx: Float,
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
 * the primary next piece, separated by a gap and a thin divider. The group is centered
 * horizontally and top-aligned, with only a few pixels of margin, so leftover space
 * (if the screen is very tall) falls below the field rather than opening a gap above
 * the next/hold row.
 *
 * cell = min((availW - 2*margin) / cols, (availH - verticalChrome) / (rows + strip)),
 * so the same math works for any size or aspect ratio.
 */
object GameLayoutMath {
    const val COLS = Game.WIDTH
    const val ROWS = Game.VISIBLE_HEIGHT
    const val FULL_PREVIEWS = 5
    const val COMPACT_PREVIEWS = 3
    const val MIN_CIRCLE_PX = 40f
    /** Default inset around the group, in pixels — a few dp at typical densities. */
    const val DEFAULT_MARGIN_PX = 8f
    /** Gap between the preview strip and the field. */
    const val STRIP_FIELD_GAP_PX = 4f
    /** Extra pixels above the circle so font descent cannot touch it. */
    const val LABEL_GAP_PX = 3f
    /** Line box as a multiple of the label font size (ascent/descent, no clip). */
    const val LABEL_LINE_MULT = 1.3f
    /** "HOLD" is 4 capital letters; width budget in ems so the word fits the circle. */
    const val LABEL_WIDTH_EMS = 3.4f
    /**
     * The board group (previews, hold, field) is drawn at this fraction of the largest size
     * that fits, so the far background shows around it. The group stays centered
     * horizontally and is centered vertically inside the footprint the full-size group
     * would have used (so there is no large gap under the score row).
     */
    const val FIELD_SCALE = 0.88f

    private const val SMALL_TO_NEXT = 0.72f
    private const val ITEM_GAP_CELLS = 0.15f
    private const val HOLD_GAP_CELLS = 0.40f
    private const val DIVIDER_CELLS = 0.08f
    private const val NEXT_DIA_MIN_CELLS = 0.8f

    fun typography(availW: Float): GameTypography {
        val w = availW.coerceAtLeast(1f)
        val valuePx = (w * 0.078f).coerceIn(28f, 84f)
        val captionPx = (w * 0.042f).coerceIn(13f, 40f)
        val clearPx = (w * 0.055f).coerceIn(18f, 56f)
        val previewLabelPx = (w * 0.040f).coerceIn(13f, 36f)
        val scoreRowHeightPx = 4f + captionPx * 1.05f + valuePx * 1.1f
        val clearBandHeightPx = 2f + clearPx * 1.15f
        return GameTypography(valuePx, captionPx, clearPx, previewLabelPx, scoreRowHeightPx, clearBandHeightPx)
    }

    fun compute(availW: Float, availH: Float, marginPx: Float = DEFAULT_MARGIN_PX): GameLayout {
        require(availW > 0f && availH > 0f) { "available size must be positive" }
        val margin = marginPx.coerceAtLeast(0f)
        val typo = typography(availW)
        val full = layout(availW, availH, FULL_PREVIEWS, margin, typo, FIELD_SCALE, 0f)
        val n = if (full.nextCircle.width >= MIN_CIRCLE_PX) {
            FULL_PREVIEWS
        } else {
            val compact = layout(availW, availH, COMPACT_PREVIEWS, margin, typo, FIELD_SCALE, 0f)
            if (compact.nextCircle.width >= full.nextCircle.width) COMPACT_PREVIEWS else FULL_PREVIEWS
        }
        val scaled = if (n == FULL_PREVIEWS) full else layout(availW, availH, n, margin, typo, FIELD_SCALE, 0f)
        val reference = layout(availW, availH, n, margin, typo, 1f, 0f)
        val top = ((reference.group.height - scaled.group.height) / 2f).coerceAtLeast(0f)
        if (top <= 0f) return scaled
        return layout(availW, availH, n, margin, typo, FIELD_SCALE, top)
    }

    /** The full-size (unscaled) layout with the same preview count, for tests and comparisons. */
    fun unscaled(availW: Float, availH: Float, marginPx: Float = DEFAULT_MARGIN_PX): GameLayout {
        val margin = marginPx.coerceAtLeast(0f)
        val n = compute(availW, availH, margin).previewCount
        return layout(availW, availH, n, margin, typography(availW), 1f, 0f)
    }

    private data class StripFracs(
        val nextDia: Float,
        val smallDia: Float,
        val itemGap: Float,
        val holdGap: Float,
        val dividerW: Float,
    )

    private fun strip(n: Int): StripFracs {
        val smallers = n - 1
        val coeff = 2f + SMALL_TO_NEXT * smallers
        val constant = smallers * ITEM_GAP_CELLS + HOLD_GAP_CELLS
        val nextDia = ((COLS - constant) / coeff).coerceAtLeast(NEXT_DIA_MIN_CELLS)
        return StripFracs(
            nextDia = nextDia,
            smallDia = SMALL_TO_NEXT * nextDia,
            itemGap = ITEM_GAP_CELLS,
            holdGap = HOLD_GAP_CELLS,
            dividerW = DIVIDER_CELLS,
        )
    }

    private fun layout(
        availW: Float,
        availH: Float,
        n: Int,
        margin: Float,
        typo: GameTypography,
        scale: Float,
        top: Float,
    ): GameLayout {
        val s = strip(n)
        // A couple of iterations so the label band (which depends on circle width) and
        // the cell size (which depends on the label band) agree, and the word still fits.
        var labelPx = typo.previewLabelPx
        var labelBand = labelPx * LABEL_LINE_MULT + LABEL_GAP_PX
        var cell = 1f
        repeat(4) {
            val cellFromW = (availW - 2f * margin) / COLS
            val cellFromH = (availH - 2f * margin - labelBand - STRIP_FIELD_GAP_PX) / (ROWS + s.nextDia)
            cell = (minOf(cellFromW, cellFromH) * scale).coerceAtLeast(1f)
            val dn = s.nextDia * cell
            labelPx = minOf(typo.previewLabelPx, dn / LABEL_WIDTH_EMS).coerceAtLeast(8f)
            labelBand = labelPx * LABEL_LINE_MULT + LABEL_GAP_PX
        }

        val innerW = COLS * cell
        val dn = s.nextDia * cell
        val ds = s.smallDia * cell
        val itemGap = s.itemGap * cell
        val labelH = labelPx * LABEL_LINE_MULT
        val stripH = labelH + LABEL_GAP_PX + dn
        val innerH = stripH + STRIP_FIELD_GAP_PX + ROWS * cell
        val groupW = innerW + 2f * margin
        val groupH = innerH + 2f * margin

        val gx = (availW - groupW) / 2f
        // Top-align (plus half of what FIELD_SCALE gave up) so unused height on very tall or
        // square windows sits below the field, instead of opening a big gap under the score row.
        val gy = top
        val innerX = gx + margin
        val innerY = gy + margin

        val nextLabel = LayoutRect(innerX, innerY, dn, labelH)
        val nextCircle = LayoutRect(innerX, innerY + labelBand, dn, dn)

        val previewY = nextCircle.y + (dn - ds) / 2f
        var x = innerX + dn + itemGap
        val previews = List(n - 1) {
            LayoutRect(x, previewY, ds, ds).also { x += ds + itemGap }
        }

        val holdX = innerX + innerW - dn
        val holdLabel = LayoutRect(holdX, innerY, dn, labelH)
        val holdCircle = LayoutRect(holdX, innerY + labelBand, dn, dn)

        val leftRight = previews.lastOrNull()?.right ?: nextCircle.right
        val mid = (leftRight + holdX) / 2f
        val divW = (s.dividerW * cell).coerceAtLeast(1f)
        val divider = if (holdX - leftRight > divW * 3f) {
            LayoutRect(mid - divW / 2f, nextCircle.y, divW, dn)
        } else {
            null
        }

        val field = LayoutRect(innerX, innerY + stripH + STRIP_FIELD_GAP_PX, innerW, ROWS * cell)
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
            labelTextPx = labelPx,
            typography = typo,
            marginPx = margin,
        )
    }
}
