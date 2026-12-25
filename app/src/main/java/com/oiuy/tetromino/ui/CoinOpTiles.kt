package com.oiuy.tetromino.ui

/**
 * 16 by 16 pixel-art coin-op arcade puzzle tiles from the late 1980s: a crisp 1-pixel dark
 * outline, a chunky metallic-edged stepped bevel, a recessed inner panel with classic 2 by 2
 * checker dither shading, and a sharp diagonal white highlight band. Built once and cached in
 * [TileTextures].
 */
internal object CoinOpTiles {
    const val SIZE = 16
    private val OUTLINE = Px.rgb(0x0C0E18)
    private val WHITE = Px.rgb(0xFFFFFF)

    private data class Ramp(
        val rimHi: Int,
        val rimMid: Int,
        val rimSh: Int,
        val coreHi: Int,
        val coreMid: Int,
        val coreSh: Int,
        val groove: Int,
    )

    private val Ramps = arrayOf(
        // 0 (Z, red)
        Ramp(0xFFA8BC, 0xDC143C, 0x76081E, 0xF24E6C, 0xD41034, 0x8C0A24, 0x440412),
        // 1 (L, orange)
        Ramp(0xFFDC9C, 0xFF7A10, 0x923E04, 0xFFAE4C, 0xFA740C, 0xBC4E04, 0x5A2402),
        // 2 (O, yellow)
        Ramp(0xFFFFDA, 0xFFF638, 0xB2A006, 0xFFFFAA, 0xFCF02A, 0xD8C20A, 0x726402),
        // 3 (S, green)
        Ramp(0xC6FFC4, 0x24C646, 0x0B6822, 0x70F478, 0x20BC40, 0x108228, 0x074014),
        // 4 (I, cyan)
        Ramp(0xB8FFFF, 0x18ECFA, 0x087E9C, 0x76FFFF, 0x14E2F4, 0x0AA0BE, 0x054E64),
        // 5 (J, blue)
        Ramp(0xA4BEFF, 0x244CE8, 0x0C1E78, 0x5E88FA, 0x2044DC, 0x122C9E, 0x08144E),
        // 6 (T, purple)
        Ramp(0xE8C8FF, 0x9C3CF0, 0x4A1288, 0xCA80FF, 0x9434EA, 0x6218B0, 0x300A5C),
    )

    private val GreyRamp = Ramp(0xCFD4DE, 0x848A96, 0x424650, 0xA6ACB8, 0x7A808C, 0x565B66, 0x2A2D34)

    fun pixels(slot: Int): IntArray {
        val r = if (slot in Ramps.indices) Ramps[slot] else GreyRamp
        val out = IntArray(SIZE * SIZE) { OUTLINE }

        fun set(x: Int, y: Int, col: Int) {
            if (x in 0 until SIZE && y in 0 until SIZE) out[y * SIZE + x] = col
        }

        val rimHi = Px.rgb(r.rimHi)
        val rimMid = Px.rgb(r.rimMid)
        val rimSh = Px.rgb(r.rimSh)
        val coreHi = Px.rgb(r.coreHi)
        val coreMid = Px.rgb(r.coreMid)
        val coreSh = Px.rgb(r.coreSh)
        val groove = Px.rgb(r.groove)

        // Outer metallic-edged stepped bevel (1..14)
        for (y in 1..14) for (x in 1..14) {
            val isTop = y <= 2
            val isLeft = x <= 2
            val isBot = y >= 13
            val isRight = x >= 13
            val col = when {
                (isTop && !isRight) || (isLeft && !isBot) -> if (y == 1 || x == 1) rimHi else rimMid
                isBot || isRight -> if (y == 14 || x == 14) groove else rimSh
                else -> rimMid
            }
            set(x, y, col)
        }
        // Crisp white glint at top-left bevel corner and metallic diagonal corner notches
        set(1, 1, WHITE); set(2, 1, rimHi); set(1, 2, rimHi)
        set(14, 1, rimMid); set(1, 14, rimMid)
        set(14, 14, OUTLINE)

        // 1-pixel recessed dark groove framing the inner core (3..12)
        for (i in 3..12) {
            set(i, 3, groove); set(3, i, groove)
            set(i, 12, rimHi); set(12, i, rimHi)
        }
        set(12, 3, rimMid); set(3, 12, rimMid)

        // Recessed inner panel (4..11) with classic 2x2 checker-dithered gradient
        for (y in 4..11) for (x in 4..11) {
            val diag = (x - 4) + (y - 4) // 0..14
            val checker = ((x + y) and 1) == 0
            val col = when {
                diag <= 3 -> coreHi
                diag <= 6 -> if (checker) coreHi else coreMid
                diag <= 9 -> coreMid
                diag <= 12 -> if (checker) coreMid else coreSh
                else -> coreSh
            }
            set(x, y, col)
        }

        // Sharp diagonal white highlight band across the upper-left of the core
        for (k in 0..4) {
            val hx = 4 + k
            val hy = 8 - k
            set(hx, hy, WHITE)
        }
        // Secondary small glint in the bottom-right of the core
        set(10, 10, coreMid)
        set(9, 10, coreMid)

        return out
    }
}
