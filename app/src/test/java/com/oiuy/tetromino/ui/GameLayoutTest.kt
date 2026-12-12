package com.oiuy.tetromino.ui

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class GameLayoutTest(
    private val name: String,
    private val width: Float,
    private val height: Float,
) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0} ({1}x{2})")
        fun sizes() = listOf<Array<Any>>(
            arrayOf("720x1280", 720f, 1280f),
            arrayOf("1080x2340", 1080f, 2340f),
            arrayOf("1440x3120", 1440f, 3120f),
            arrayOf("1080x1920", 1080f, 1920f),
            arrayOf("foldable 1768x2208", 1768f, 2208f),
            arrayOf("tablet 1600x2560", 1600f, 2560f),
            arrayOf("landscape 1920x1080", 1920f, 1080f),
            arrayOf("landscape 2340x1080", 2340f, 1080f),
            arrayOf("small 480x800", 480f, 800f),
            arrayOf("1440x3120 minus chrome", 1440f, 3120f - 220f - 120f),
            arrayOf("split-screen 1440x1560", 1440f, 1560f),
            arrayOf("font-scale play area 720x900", 720f, 900f),
        )
    }

    @Test
    fun fieldHoldAndNextFitWithoutOverlapOrClipping() {
        assertFits(width, height)
        if (height > 160f) assertFits(width, height - 120f)
    }

    private fun assertFits(availW: Float, availH: Float) {
        val L = GameLayoutMath.compute(availW, availH)
        val bounds = LayoutRect(0f, 0f, availW, availH)
        val label = "$name ${availW}x$availH"
        val m = L.marginPx

        assertTrue("$label: cell > 0", L.cell > 0f)
        assertEquals("$label: field width is 10 cells", 10f, L.field.width / L.cell, 0.01f)
        assertEquals("$label: field height is 20 cells", 20f, L.field.height / L.cell, 0.01f)
        assertEquals("$label: field aspect 1:2", 0.5, (L.field.width / L.field.height).toDouble(), 1e-4)

        assertTrue("$label: preview count is 5 or 3", L.previewCount == 5 || L.previewCount == 3)
        assertEquals("$label: smaller preview count", L.previewCount - 1, L.previews.size)

        assertTrue("$label: group fits in available area", L.group.isInside(bounds))
        assertTrue("$label: field inside group", L.field.isInside(L.group))
        assertTrue("$label: next circle inside group", L.nextCircle.isInside(L.group))
        assertTrue("$label: hold circle inside group", L.holdCircle.isInside(L.group))
        L.previews.forEachIndexed { i, r ->
            assertTrue("$label: preview $i inside group", r.isInside(L.group))
        }
        L.divider?.let { assertTrue("$label: divider inside group", it.isInside(L.group)) }
        assertTrue("$label: next label inside group", L.nextLabel.isInside(L.group))
        assertTrue("$label: hold label inside group", L.holdLabel.isInside(L.group))

        assertEquals("$label: group centered horizontally", (availW - L.group.width) / 2f, L.group.x, 1f)
        // Scaled down and centered in the full-size footprint: only a small band above the next/hold row.
        val ref = GameLayoutMath.unscaled(availW, availH)
        assertEquals("$label: cell is FIELD_SCALE of full size", ref.cell * GameLayoutMath.FIELD_SCALE, L.cell, 0.6f + ref.cell * 0.02f)
        assertEquals("$label: group centered in full-size footprint", (ref.group.height - L.group.height) / 2f, L.group.y, 1f)
        assertTrue("$label: group top band is small", L.group.y <= ref.group.height * 0.08f)
        assertTrue("$label: top margin is only a few pixels", L.nextLabel.y <= L.group.y + m + 1f)

        assertTrue("$label: next is left of hold", L.nextCircle.right < L.holdCircle.x)
        assertEquals("$label: hold flush with field right", L.field.right, L.holdCircle.right, 0.51f)
        assertEquals("$label: next flush with field left", L.field.x, L.nextCircle.x, 0.51f)
        assertEquals("$label: next and hold circles same size", L.nextCircle.width, L.holdCircle.width, 0.01f)
        assertEquals("$label: next and hold circles same height", L.nextCircle.height, L.holdCircle.height, 0.01f)
        assertTrue("$label: field is below next circle", L.field.y >= L.nextCircle.bottom - 0.5f)
        assertTrue("$label: field is below hold circle", L.field.y >= L.holdCircle.bottom - 0.5f)

        var prev = L.nextCircle
        for ((i, r) in L.previews.withIndex()) {
            assertTrue("$label: preview $i is right of the previous piece", r.x >= prev.right - 0.5f)
            assertTrue("$label: preview $i is left of hold", r.right <= L.holdCircle.x + 0.5f)
            prev = r
        }

        val placed = L.allRects()
        for (i in placed.indices) for (j in i + 1 until placed.size) {
            assertFalse("$label: overlap between rect $i and $j", placed[i].overlaps(placed[j]))
        }

        // Labels are fully above the circles (no clip / overlap) and the text fits the box.
        assertTrue("$label: next label above next circle", L.nextLabel.bottom <= L.nextCircle.y - 1f)
        assertTrue("$label: hold label above hold circle", L.holdLabel.bottom <= L.holdCircle.y - 1f)
        assertFalse("$label: next label overlaps field", L.nextLabel.overlaps(L.field))
        assertFalse("$label: hold label overlaps field", L.holdLabel.overlaps(L.field))
        assertFalse("$label: next label overlaps next circle", L.nextLabel.overlaps(L.nextCircle))
        assertFalse("$label: hold label overlaps hold circle", L.holdLabel.overlaps(L.holdCircle))
        assertTrue(
            "$label: label line box is taller than the font (${L.holdLabel.height} vs ${L.labelTextPx})",
            L.holdLabel.height >= L.labelTextPx * 1.2f - 0.5f,
        )
        assertTrue(
            "$label: HOLD fits in the label width (${L.holdLabel.width} vs ${L.labelTextPx})",
            L.holdLabel.width >= L.labelTextPx * 3.2f - 0.5f,
        )
        assertTrue("$label: label text is at least 8 px", L.labelTextPx >= 8f)

        if (availW >= 480f && availH >= 680f) {
            assertTrue("$label: next circle is reasonably visible", L.nextCircle.width >= 32f)
            assertTrue("$label: cell is reasonably visible", L.cell >= 12f)
        }
    }
}

class GameLayoutHudAndMarginTest {
    @Test
    fun generousHeightUsesOnlyASmallSideMargin() {
        val margin = 8f
        val L = GameLayoutMath.compute(1440f, 5000f, margin)
        assertEquals((1440f - 2f * margin) * GameLayoutMath.FIELD_SCALE, L.field.width, 1.5f)
        assertEquals(L.field.x, 1440f - L.field.right, 1f)
        assertTrue("small band above the group", L.group.y < 0.08f * L.group.height)
        assertTrue("leftover space is below the field", L.group.bottom < 5000f - 100f)
    }

    @Test
    fun hudTextIsMuchLargerAndStillFitsSmallScreens() {
        val wide = GameLayoutMath.typography(1440f)
        // Previous caps were 28 / 16 / 18; values should be roughly 2-3x, labels clearly readable.
        assertTrue("value px ${wide.valuePx}", wide.valuePx in 56f..84f)
        assertTrue("caption px ${wide.captionPx}", wide.captionPx in 26f..40f)
        assertTrue("clear px ${wide.clearPx}", wide.clearPx in 36f..56f)
        assertTrue("preview label ${wide.previewLabelPx}", wide.previewLabelPx in 24f..36f)
        assertTrue("hud is compact relative to a 1440x3120 screen", wide.hudHeightPx < 220f)

        val small = GameLayoutMath.typography(480f)
        assertTrue("small value still readable ${small.valuePx}", small.valuePx >= 28f)
        assertTrue("small caption readable ${small.captionPx}", small.captionPx >= 13f)
        assertTrue("small clear readable ${small.clearPx}", small.clearPx >= 18f)
        // Score + clear must leave room for a 20-row field on a 480x800 play area.
        val playH = 800f - small.hudHeightPx
        assertTrue("hud leaves play area on 480x800 (${small.hudHeightPx})", playH > 520f)
        val board = GameLayoutMath.compute(480f, playH)
        assertTrue("small screen field still fits", board.group.isInside(LayoutRect(0f, 0f, 480f, playH)))
        assertFalse(board.nextLabel.overlaps(board.nextCircle))
        assertFalse(board.holdLabel.overlaps(board.holdCircle))
        assertTrue(board.cell >= 12f)
    }

    @Test
    fun veryShortPlayAreaUsesCompactQueueOrStillFits() {
        val L = GameLayoutMath.compute(1920f, 400f)
        assertTrue(L.group.isInside(LayoutRect(0f, 0f, 1920f, 400f)))
        assertFalse(L.nextCircle.overlaps(L.holdCircle))
        assertFalse(L.field.overlaps(L.nextCircle))
        assertFalse(L.field.overlaps(L.holdCircle))
        assertFalse(L.nextLabel.overlaps(L.nextCircle))
        assertFalse(L.holdLabel.overlaps(L.holdCircle))
        L.previews.forEach {
            assertFalse(it.overlaps(L.holdCircle))
            assertFalse(it.overlaps(L.field))
        }
        assertTrue("expected usable circle, got ${L.previewCount} dia=${L.nextCircle.width}", L.nextCircle.width >= 32f)
    }

    @Test
    fun squareWindowIsCenteredHorizontallyAndNearTheTop() {
        val L = GameLayoutMath.compute(1000f, 1000f)
        val ref = GameLayoutMath.unscaled(1000f, 1000f)
        assertEquals((1000f - L.group.width) / 2f, L.group.x, 1f)
        assertEquals((ref.group.height - L.group.height) / 2f, L.group.y, 1f)
        assertEquals(0.5, (L.field.width / L.field.height).toDouble(), 1e-4)
    }
}
