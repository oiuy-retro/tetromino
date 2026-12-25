package com.oiuy.tetromino.ui

/**
 * 16 by 16 pixel-art blocks in the chunky style of 1990s 16-bit platformers.
 * Each tile uses the stepped, slightly rounded silhouette of that era: a 1-pixel
 * near-black outline, a creamy top-left highlight, a saturated midtone, and a
 * deep shadow along the bottom and right. Every piece has its own original motif.
 * Corners are left clear so neighbouring blocks stay separate. Built once and
 * cached in [TileTextures].
 */
internal object Platform16Tiles {
    const val SIZE = 16
    private val OUTLINE = Px.rgb(0x100C14)
    private const val CLEAR = 0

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

    private fun canvas(): IntArray = IntArray(SIZE * SIZE) { CLEAR }

    private fun IntArray.set(x: Int, y: Int, col: Int) {
        if (x in 0 until SIZE && y in 0 until SIZE) this[y * SIZE + x] = col
    }

    private fun IntArray.get(x: Int, y: Int): Int =
        if (x in 0 until SIZE && y in 0 until SIZE) this[y * SIZE + x] else CLEAR

    /** How far the stepped corner is cut in on this row. */
    private fun cut(y: Int): Int = when (y) {
        0, 1, 14, 15 -> 2
        2, 3, 12, 13 -> 1
        else -> 0
    }

    private fun inside(x: Int, y: Int): Boolean {
        if (x !in 0 until SIZE || y !in 0 until SIZE) return false
        val c = cut(y)
        return x >= c && x <= SIZE - 1 - c
    }

    private fun IntArray.isOutline(x: Int, y: Int): Boolean = get(x, y) == OUTLINE

    /** Paint the stepped silhouette and its 1-pixel outline. Interior stays clear until filled. */
    private fun IntArray.silhouette() {
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            if (!inside(x, y)) continue
            val edge = !inside(x + 1, y) || !inside(x - 1, y) || !inside(x, y + 1) || !inside(x, y - 1)
            if (edge) set(x, y, OUTLINE)
        }
    }

    private fun IntArray.unfilled(x: Int, y: Int): Boolean =
        inside(x, y) && get(x, y) == CLEAR

    /** Creamy top-left light, saturated middle, deep bottom-right shade. */
    private fun IntArray.bevel(hi: Int, mid: Int, sh: Int, deep: Int, cream: Int) {
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            if (!unfilled(x, y)) continue
            val top = y <= 3
            val left = x <= 3
            val bot = y >= 12
            val right = x >= 12
            set(
                x, y,
                when {
                    (top || left) && !(bot || right) -> hi
                    bot || right -> if (y >= 13 || x >= 13) deep else sh
                    else -> mid
                },
            )
        }
        for ((x, y) in arrayOf(3 to 2, 2 to 3, 3 to 3, 4 to 2, 2 to 4)) {
            if (inside(x, y) && !isOutline(x, y)) set(x, y, cream)
        }
    }

    /** Four small corner studs. */
    private fun IntArray.cornerStuds(light: Int, dark: Int) {
        for ((rx, ry) in arrayOf(3 to 3, 11 to 3, 3 to 11, 11 to 11)) {
            set(rx, ry, light)
            set(rx + 1, ry, dark)
            set(rx, ry + 1, dark)
            set(rx + 1, ry + 1, OUTLINE)
        }
    }

    private fun framed(hi: Int, mid: Int, sh: Int, deep: Int, cream: Int): IntArray {
        val out = canvas()
        out.silhouette()
        out.bevel(Px.rgb(hi), Px.rgb(mid), Px.rgb(sh), Px.rgb(deep), Px.rgb(cream))
        return out
    }

    // 0 (Z, red): bolted crimson plate with a small recessed centre.
    private fun redBoltedPlate(): IntArray {
        val hi = Px.rgb(0xFF8A78)
        val sh = Px.rgb(0xA01424)
        val deep = Px.rgb(0x6A0A16)
        val out = framed(0xFF8A78, 0xE02838, 0xA01424, 0x6A0A16, 0xFFE0D0)
        out.cornerStuds(Px.rgb(0xFFD0C4), Px.rgb(0x7A1018))
        for (i in 6..9) {
            out.set(i, 6, deep); out.set(6, i, deep)
            out.set(i, 9, hi); out.set(9, i, hi)
        }
        out.set(7, 7, sh); out.set(8, 7, sh); out.set(7, 8, sh); out.set(8, 8, sh)
        return out
    }

    // 1 (L, orange): staggered warm masonry.
    private fun amberBricks(): IntArray {
        val out = canvas()
        out.silhouette()
        val mortar = Px.rgb(0x5A2408)
        val hi = Px.rgb(0xFFD089)
        val mid = Px.rgb(0xF07818)
        val sh = Px.rgb(0xB84808)
        val cream = Px.rgb(0xFFE8B0)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            if (out.unfilled(x, y)) out.set(x, y, mortar)
        }
        data class Band(val y0: Int, val y1: Int, val cuts: IntArray?)
        val bands = arrayOf(
            Band(1, 4, intArrayOf(8)),
            Band(5, 5, null),
            Band(6, 9, intArrayOf(5, 11)),
            Band(10, 10, null),
            Band(11, 14, intArrayOf(8)),
        )
        for (band in bands) {
            val cuts = band.cuts ?: continue
            var xs = 1
            val ends = cuts + 15
            for (cutX in ends) {
                val x1 = cutX - 1
                if (x1 >= xs) {
                    for (y in band.y0..band.y1) for (x in xs..x1) {
                        if (!inside(x, y) || out.isOutline(x, y)) continue
                        var col = mid
                        if (y == band.y0) col = hi
                        if (y == band.y1) col = sh
                        if (x == xs && y != band.y1) col = hi
                        if (x == x1) col = sh
                        out.set(x, y, col)
                    }
                    if (inside(xs, band.y0) && !out.isOutline(xs, band.y0)) out.set(xs, band.y0, cream)
                }
                xs = cutX + 1
            }
        }
        return out
    }

    // 2 (O, yellow): golden block with corner studs and a diagonal shine.
    private fun goldenShineBlock(): IntArray {
        val out = framed(0xFFE56A, 0xF0B410, 0xC07808, 0x7A4804, 0xFFF8D0)
        out.cornerStuds(Px.rgb(0xFFF6C8), Px.rgb(0x8A5206))
        val gleam = Px.rgb(0xFFFBE0)
        val hi = Px.rgb(0xFFE56A)
        for (k in 0..5) {
            out.set(5 + k, 9 - k, hi)
            out.set(6 + k, 9 - k, gleam)
        }
        return out
    }

    // 3 (S, green): emerald block with a raised inner cushion.
    private fun emeraldMossBlock(): IntArray {
        val hi = Px.rgb(0x8CFF62)
        val mid = Px.rgb(0x22C43A)
        val sh = Px.rgb(0x128028)
        val gleam = Px.rgb(0xE4FFC8)
        val out = framed(0x8CFF62, 0x22C43A, 0x128028, 0x084816, 0xE4FFC8)
        for (y in 5..10) for (x in 5..10) out.set(x, y, mid)
        for (i in 5..10) {
            out.set(i, 5, hi); out.set(5, i, hi)
            out.set(i, 10, sh); out.set(10, i, sh)
        }
        out.set(6, 6, gleam); out.set(7, 6, gleam); out.set(6, 7, gleam)
        return out
    }

    // 4 (I, cyan): icy crystal block with diagonal glass sheen.
    private fun cyanIceBlock(): IntArray {
        val out = framed(0xB8FBFF, 0x2AD4F0, 0x0E8CB4, 0x085878, 0xF4FFFF)
        val hi = Px.rgb(0xB8FBFF)
        val gleam = Px.rgb(0xF4FFFF)
        for (k in 0..7) {
            out.set(3 + k, 11 - k, hi)
            if (k in 1..6) out.set(4 + k, 11 - k, gleam)
        }
        for (k in 0..3) out.set(4 + k, 6 - k, gleam)
        return out
    }

    // 5 (J, blue): cobalt block with a chiselled recessed panel.
    private fun cobaltFortressBlock(): IntArray {
        val hi = Px.rgb(0x8CB4FF)
        val mid = Px.rgb(0x2A62F0)
        val sh = Px.rgb(0x1838B0)
        val deep = Px.rgb(0x0C2068)
        val out = framed(0x8CB4FF, 0x2A62F0, 0x1838B0, 0x0C2068, 0xE0ECFF)
        for (y in 5..10) for (x in 5..10) out.set(x, y, sh)
        for (i in 5..10) {
            out.set(i, 5, deep); out.set(5, i, deep)
            out.set(i, 10, hi); out.set(10, i, hi)
        }
        for (y in 6..9) for (x in 6..9) out.set(x, y, mid)
        out.set(6, 6, hi); out.set(7, 6, hi)
        return out
    }

    // 6 (T, purple): amethyst block with three horizontal ribs.
    private fun amethystRibbedBlock(): IntArray {
        val out = canvas()
        out.silhouette()
        val deep = Px.rgb(0x3A0C6A)
        val hi = Px.rgb(0xD888FF)
        val mid = Px.rgb(0x9A3CE8)
        val sh = Px.rgb(0x6418A8)
        val gleam = Px.rgb(0xF6D8FF)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            if (out.unfilled(x, y)) out.set(x, y, deep)
        }
        for ((y0, y1) in arrayOf(1 to 4, 6 to 9, 11 to 14)) {
            for (y in y0..y1) for (x in 1..14) {
                if (!inside(x, y) || out.isOutline(x, y)) continue
                out.set(x, y, if (y == y0) hi else if (y == y1) sh else mid)
            }
            for (x in 2..5) {
                if (inside(x, y0) && !out.isOutline(x, y0)) out.set(x, y0, gleam)
            }
        }
        return out
    }

    // Grey: spent slate block with corner studs and a short crack.
    private fun greySpentBlock(): IntArray {
        val out = framed(0xC4C8D0, 0x8A8E98, 0x5C606A, 0x3A3D46, 0xF0F2F6)
        out.cornerStuds(Px.rgb(0xE4E6EC), Px.rgb(0x3A3D46))
        val crack = Px.rgb(0x3A3D46)
        out.set(6, 7, crack); out.set(7, 8, crack); out.set(8, 8, crack); out.set(9, 9, crack)
        return out
    }
}
