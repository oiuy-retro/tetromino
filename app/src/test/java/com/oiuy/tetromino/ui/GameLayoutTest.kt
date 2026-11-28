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
            // Tighter play-area cases: typical status/nav bars plus the in-app score row.
            arrayOf("1440x3120 minus chrome", 1440f, 3120f - 220f - 120f),
            arrayOf("split-screen 1440x1560", 1440f, 1560f),
            arrayOf("font-scale play area 720x900", 720f, 900f),
        )
    }

    @Test
    fun fieldHoldAndNextFitWithoutOverlap() {
        // Also run the same assertions after reserving a score-bar band, so a full-window
        // size still works when the play area is shorter than the raw display.
        assertFits(width, height)
        if (height > 160f) assertFits(width, height - 120f)
    }

    private fun assertFits(availW: Float, availH: Float) {
        val L = GameLayoutMath.compute(availW, availH)
        val bounds = LayoutRect(0f, 0f, availW, availH)
        val label = "$name ${availW}x$availH"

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

        // Centered (allow 1 px for rounding).
        assertEquals("$label: group centered horizontally", (availW - L.group.width) / 2f, L.group.x, 1f)
        assertEquals("$label: group centered vertically", (availH - L.group.height) / 2f, L.group.y, 1f)

        // Next pack on the left, hold at the far right of the field width, field below the strip.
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
            assertFalse(
                "$label: overlap between rect $i and $j",
                placed[i].overlaps(placed[j]),
            )
        }

        // Labels sit in the reserved band above the circles and do not overlap the field.
        assertTrue("$label: next label above next circle", L.nextLabel.bottom <= L.nextCircle.y + 0.5f)
        assertTrue("$label: hold label above hold circle", L.holdLabel.bottom <= L.holdCircle.y + 0.5f)
        assertFalse("$label: next label overlaps field", L.nextLabel.overlaps(L.field))
        assertFalse("$label: hold label overlaps field", L.holdLabel.overlaps(L.field))
        assertTrue("$label: label text fits in the hold label box", L.labelTextPx <= L.holdLabel.height + 0.5f)
        assertTrue("$label: label text is at least 8 px", L.labelTextPx >= 8f)

        if (availW >= 480f && availH >= 680f) {
            assertTrue("$label: next circle is reasonably visible", L.nextCircle.width >= 32f)
            assertTrue("$label: cell is reasonably visible", L.cell >= 12f)
        }
    }
}

class GameLayoutCompactTest {
    @Test
    fun veryShortPlayAreaUsesCompactQueueOrStillFits() {
        // A squat landscape or split-screen band: circles would be tiny at 5 previews.
        val L = GameLayoutMath.compute(1920f, 400f)
        assertTrue(L.group.isInside(LayoutRect(0f, 0f, 1920f, 400f)))
        assertFalse(L.nextCircle.overlaps(L.holdCircle))
        assertFalse(L.field.overlaps(L.nextCircle))
        assertFalse(L.field.overlaps(L.holdCircle))
        L.previews.forEach {
            assertFalse(it.overlaps(L.holdCircle))
            assertFalse(it.overlaps(L.field))
        }
        assertTrue("expected compact or still-usable circle, got ${L.previewCount} dia=${L.nextCircle.width}", L.nextCircle.width >= 32f)
    }

    @Test
    fun identicalSquaresStayCenteredAndSquareField() {
        val L = GameLayoutMath.compute(1000f, 1000f)
        assertEquals((1000f - L.group.width) / 2f, L.group.x, 1f)
        assertEquals((1000f - L.group.height) / 2f, L.group.y, 1f)
        assertEquals(0.5, (L.field.width / L.field.height).toDouble(), 1e-4)
    }
}
