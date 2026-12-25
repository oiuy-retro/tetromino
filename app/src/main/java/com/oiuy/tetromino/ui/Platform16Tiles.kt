package com.oiuy.tetromino.ui

/**
 * 16 by 16 pixel-art blocks in the chunky style of 1990s 16-bit platformers: a crisp 1-pixel
 * dark border around every tile, warm 4-shade ramps, bright top-left pixel glints, and a
 * distinct original block motif for each piece. Built once and cached in [TileTextures].
 */
internal object Platform16Tiles {
    const val SIZE = 16
    private val OUTLINE = Px.rgb(0x141018)

    fun pixels(slot: Int): IntArray = when (slot) {
        0 -> redBoltedPlate()
        1 -> amberBricks()
        2 -> goldenShineBlock()
        3 -> emeraldMossBlock()
        4 -> cyanIceBlock()
        5 -> cobaltFortressBlock()
        6 -> amethystRibbedBlock()
        else -> greySpentBlock()
    }

    private fun canvas(): IntArray = IntArray(SIZE * SIZE) { OUTLINE }

    private fun IntArray.set(x: Int, y: Int, col: Int) {
        if (x in 0 until SIZE && y in 0 until SIZE) this[y * SIZE + x] = col
    }

    private fun IntArray.fillRect(x0: Int, y0: Int, x1: Int, y1: Int, col: Int) {
        for (y in y0..y1) for (x in x0..x1) set(x, y, col)
    }

    /** Standard 1-pixel outer border + 1-pixel bevel inside (1..14). */
    private fun IntArray.bevelFrame(hi: Int, mid: Int, sh: Int, deep: Int) {
        fillRect(1, 1, 14, 14, mid)
        // Top and left highlight
        for (i in 1..14) { set(i, 1, hi); set(1, i, hi) }
        // Bottom and right shadow
        for (i in 1..14) { set(i, 14, deep); set(14, i, deep) }
        for (i in 2..13) { set(i, 13, sh); set(13, i, sh) }
        // Crisp corner pixel glint
        set(1, 1, Px.mix(hi, Px.rgb(0xFFFFFF), 0.55f))
    }

    /** Four small 2x2 pixel rivets inset from the corners. */
    private fun IntArray.cornerRivets(light: Int, dark: Int) {
        val pts = arrayOf(3 to 3, 11 to 3, 3 to 11, 11 to 11)
        for ((rx, ry) in pts) {
            set(rx, ry, light)
            set(rx + 1, ry, dark)
            set(rx, ry + 1, dark)
            set(rx + 1, ry + 1, OUTLINE)
        }
    }

    // 0 (Z, red): bolted crimson metal plate with recessed inner square.
    private fun redBoltedPlate(): IntArray {
        val out = canvas()
        val hi = Px.rgb(0xFF7B7B)
        val mid = Px.rgb(0xDF2838)
        val sh = Px.rgb(0xA61424)
        val deep = Px.rgb(0x6E0A16)
        out.bevelFrame(hi, mid, sh, deep)
        // Recessed inner frame
        for (i in 5..10) {
            out.set(i, 5, deep); out.set(5, i, deep)
            out.set(i, 10, hi); out.set(10, i, hi)
        }
        out.fillRect(6, 6, 9, 9, sh)
        out.set(6, 6, mid); out.set(7, 6, mid); out.set(6, 7, mid)
        out.cornerRivets(Px.rgb(0xFFB8B8), deep)
        return out
    }

    // 1 (L, orange): staggered warm masonry bricks.
    private fun amberBricks(): IntArray {
        val out = canvas()
        val hi = Px.rgb(0xFFC46B)
        val mid = Px.rgb(0xE87618)
        val sh = Px.rgb(0xB34B0A)
        val mortar = Px.rgb(0x4A1D06)
        out.fillRect(1, 1, 14, 14, mortar)
        // 3 brick courses inside 1..14: y=1..4, 6..9, 11..14
        val courses = arrayOf(1..4, 6..9, 11..14)
        val splits = arrayOf(intArrayOf(7), intArrayOf(4, 11), intArrayOf(8))
        for ((rowIdx, yr) in courses.withIndex()) {
            val cuts = splits[rowIdx]
            var xStart = 1
            val ends = cuts + 15
            for (cut in ends) {
                val xEnd = cut - 1
                if (xEnd >= xStart) {
                    out.fillRect(xStart, yr.first, xEnd, yr.last, mid)
                    for (x in xStart..xEnd) {
                        out.set(x, yr.first, hi)
                        out.set(x, yr.last, sh)
                    }
                    for (y in yr) {
                        out.set(xStart, y, hi)
                        out.set(xEnd, y, sh)
                    }
                    out.set(xStart, yr.first, Px.rgb(0xFFE6A8))
                }
                xStart = cut + 1
            }
        }
        return out
    }

    // 2 (O, yellow): golden beveled prize block with corner studs and diagonal shine.
    private fun goldenShineBlock(): IntArray {
        val out = canvas()
        val gleam = Px.rgb(0xFFFBE0)
        val hi = Px.rgb(0xFFF066)
        val mid = Px.rgb(0xF5B818)
        val sh = Px.rgb(0xC27B08)
        val deep = Px.rgb(0x7A4604)
        out.bevelFrame(hi, mid, sh, deep)
        // Inner golden panel
        out.fillRect(3, 3, 12, 12, mid)
        for (i in 3..12) { out.set(i, 3, hi); out.set(3, i, hi); out.set(i, 12, sh); out.set(12, i, sh) }
        // Diagonal pixel shine band across the center
        for (k in 0..5) {
            out.set(4 + k, 9 - k, hi)
            out.set(5 + k, 9 - k, gleam)
            out.set(6 + k, 9 - k, hi)
        }
        out.cornerRivets(gleam, deep)
        return out
    }

    // 3 (S, green): lush emerald rounded stone/moss block.
    private fun emeraldMossBlock(): IntArray {
        val out = canvas()
        val gleam = Px.rgb(0xC8FF9E)
        val hi = Px.rgb(0x6EEB52)
        val mid = Px.rgb(0x28B83C)
        val sh = Px.rgb(0x167D28)
        val deep = Px.rgb(0x0B4A18)
        out.bevelFrame(hi, mid, sh, deep)
        // Rounded inner cushion with stepped highlight
        out.fillRect(3, 3, 12, 12, mid)
        for (i in 4..11) { out.set(i, 3, hi); out.set(3, i, hi); out.set(i, 12, sh); out.set(12, i, sh) }
        out.set(4, 4, gleam); out.set(5, 4, gleam); out.set(4, 5, gleam)
        // Textured mossy pixel accents
        val darkSpots = arrayOf(6 to 9, 9 to 7, 10 to 10, 7 to 11, 11 to 6)
        for ((x, y) in darkSpots) out.set(x, y, sh)
        val lightSpots = arrayOf(6 to 6, 8 to 5, 5 to 8)
        for ((x, y) in lightSpots) out.set(x, y, hi)
        return out
    }

    // 4 (I, cyan): crisp icy crystal block with diagonal glass sheen.
    private fun cyanIceBlock(): IntArray {
        val out = canvas()
        val gleam = Px.rgb(0xECFFFF)
        val hi = Px.rgb(0x78F8FF)
        val mid = Px.rgb(0x1CCCE8)
        val sh = Px.rgb(0x0D8BB0)
        val deep = Px.rgb(0x084F70)
        out.bevelFrame(hi, mid, sh, deep)
        // Diagonal ice-glass reflections
        for (k in 0..8) {
            out.set(3 + k, 11 - k, hi)
            if (k in 1..6) out.set(4 + k, 11 - k, gleam)
        }
        for (k in 0..4) {
            out.set(3 + k, 6 - k, gleam)
        }
        // Corner sparkles
        out.set(3, 3, gleam); out.set(12, 12, hi)
        return out
    }

    // 5 (J, blue): chiseled cobalt fortress block with thick raised frame.
    private fun cobaltFortressBlock(): IntArray {
        val out = canvas()
        val hi = Px.rgb(0x82AAFF)
        val mid = Px.rgb(0x2D64F0)
        val sh = Px.rgb(0x193DB0)
        val deep = Px.rgb(0x0D206B)
        out.bevelFrame(hi, mid, sh, deep)
        // Thick chiseled inner recess (4..11)
        out.fillRect(4, 4, 11, 11, sh)
        for (i in 4..11) {
            out.set(i, 4, deep); out.set(4, i, deep)
            out.set(i, 11, hi); out.set(11, i, hi)
        }
        out.fillRect(5, 5, 10, 10, mid)
        out.set(5, 5, hi); out.set(6, 5, hi); out.set(5, 6, hi)
        out.set(10, 10, deep); out.set(9, 10, sh); out.set(10, 9, sh)
        // Corner bevel notches
        out.set(2, 2, hi); out.set(13, 2, sh); out.set(2, 13, sh); out.set(13, 13, deep)
        return out
    }

    // 6 (T, purple): amethyst ribbed bounce block with 3 horizontal rounded bars.
    private fun amethystRibbedBlock(): IntArray {
        val out = canvas()
        val gleam = Px.rgb(0xF0C8FF)
        val hi = Px.rgb(0xCC78FF)
        val mid = Px.rgb(0x9438E6)
        val sh = Px.rgb(0x631AA8)
        val deep = Px.rgb(0x3B0C6E)
        out.fillRect(1, 1, 14, 14, deep)
        // Three rounded horizontal ribs: y=1..4, 6..9, 11..14
        val ribs = arrayOf(1, 6, 11)
        for (y0 in ribs) {
            for (x in 1..14) {
                out.set(x, y0, hi)
                out.set(x, y0 + 1, mid)
                out.set(x, y0 + 2, mid)
                out.set(x, y0 + 3, sh)
            }
            // Bright gleam near left of each rib, dark cap on right
            out.set(2, y0, gleam); out.set(3, y0, gleam); out.set(4, y0, gleam)
            out.set(1, y0 + 1, hi); out.set(1, y0 + 2, hi)
            out.set(14, y0, sh); out.set(14, y0 + 1, sh); out.set(14, y0 + 2, deep); out.set(14, y0 + 3, deep)
        }
        return out
    }

    // Grey (-1): spent slate-grey stone/metal block with 4 rivets.
    private fun greySpentBlock(): IntArray {
        val out = canvas()
        val hi = Px.rgb(0xA6AAB4)
        val mid = Px.rgb(0x747882)
        val sh = Px.rgb(0x50545E)
        val deep = Px.rgb(0x32353D)
        out.bevelFrame(hi, mid, sh, deep)
        out.cornerRivets(Px.rgb(0xC2C6D0), deep)
        return out
    }
}
