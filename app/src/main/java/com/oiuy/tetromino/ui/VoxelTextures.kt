package com.oiuy.tetromino.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * The materials of the block-world style, one per piece: TNT for Z, oak planks for L, a gold
 * block for O, a grass block for S, diamond ore for I, a lapis block for J, obsidian for T and
 * cobblestone for the grey (unusable) held piece. The textures are drawn here from rules and
 * hand-made pixel maps in the style of that blocky game, not copied from it.
 */
enum class VoxelMaterial {
    TNT, PLANKS, GOLD, GRASS, DIAMOND_ORE, LAPIS, OBSIDIAN, COBBLESTONE;

    companion object {
        /** Material for a piece colour (see [pieceSlot]). */
        fun forColor(c: Color): VoxelMaterial = forSlot(pieceSlot(c))

        fun forSlot(slot: Int): VoxelMaterial = when (slot) {
            0 -> TNT
            1 -> PLANKS
            2 -> GOLD
            3 -> GRASS
            4 -> DIAMOND_ORE
            5 -> LAPIS
            6 -> OBSIDIAN
            else -> COBBLESTONE
        }
    }
}

/** 16 by 16 pixel textures with hard pixel edges and a dithered, noisy palette. */
object VoxelTextures {
    const val SIZE = 16

    private fun n(x: Int, y: Int, salt: Int) = Px.noise(x, y, salt)
    private fun c(hex: Int) = Px.rgb(hex)

    /** The texture's pixels, row by row from the top, as opaque ARGB. */
    fun pixels(material: VoxelMaterial): IntArray = when (material) {
        VoxelMaterial.GRASS -> grass()
        VoxelMaterial.PLANKS -> planks()
        VoxelMaterial.GOLD -> gold()
        VoxelMaterial.TNT -> tnt()
        VoxelMaterial.DIAMOND_ORE -> diamondOre()
        VoxelMaterial.LAPIS -> lapis()
        VoxelMaterial.OBSIDIAN -> obsidian()
        VoxelMaterial.COBBLESTONE -> cobblestone()
    }

    /** How many rows of grass hang down in column [x] of the grass block (3 to 6). */
    fun grassDepth(x: Int): Int {
        val base = 3 + (n(x, 0, 91) * 2.99f).toInt().coerceAtMost(1) + if (n(x, 5, 94) > 0.6f) 1 else 0
        val drip = if (n(x, 1, 92) > 0.7f) 1 else 0
        return (base + drip).coerceIn(3, 6)
    }

    private fun grass(): IntArray {
        val g = intArrayOf(c(0x3B7322), c(0x4E8F2C), c(0x62A835), c(0x79BF44))
        val d = intArrayOf(c(0x4F3621), c(0x67462C), c(0x7E5A3A), c(0x96714E))
        val out = IntArray(SIZE * SIZE)
        for (x in 0 until SIZE) {
            val depth = grassDepth(x)
            for (y in 0 until SIZE) {
                val v = n(x, y, 31)
                out[y * SIZE + x] = if (y < depth) {
                    if (y == depth - 1) (if (v < 0.5f) g[0] else g[1])
                    else Px.pick(v, g, floatArrayOf(0.15f, 0.5f, 0.85f))
                } else {
                    val clump = n(x / 2, y / 2, 33)
                    if (clump > 0.88f) d[3] else Px.pick(v, d, floatArrayOf(0.14f, 0.5f, 0.86f))
                }
            }
        }
        return out
    }

    private fun planks(): IntArray {
        val seam = c(0x5E4527)
        val p = intArrayOf(c(0x94723F), c(0xA8844D), c(0xB8935A), c(0xC6A266))
        val joints = intArrayOf(11, 3, 13, 6)
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val board = y / 4
            val row = y % 4
            val v = 0.6f * n(x / 3 + board * 5, y, 3) + 0.4f * n(x, y, 5)
            out[y * SIZE + x] = when {
                row == 3 -> seam
                x == joints[board] -> Px.mix(seam, p[0], 0.45f)
                row == 0 && v > 0.45f -> p[3]
                else -> Px.pick(v, p, floatArrayOf(0.22f, 0.62f, 0.9f))
            }
        }
        return out
    }

    private fun gold(): IntArray {
        val y0 = c(0xB57D0C); val y1 = c(0xE0A916); val y2 = c(0xF5CC33); val y3 = c(0xFCE45A)
        val shine = c(0xFFF7B8); val spark = c(0xFFFFF0)
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val v = n(x, y, 41)
            out[y * SIZE + x] = when {
                x == 0 || y == 0 -> shine
                x == SIZE - 1 || y == SIZE - 1 -> y0
                x == 1 || y == 1 -> y3
                x == SIZE - 2 || y == SIZE - 2 -> y1
                (x + y == 8 && x in 3..5) || (x + y == 19 && x in 9..12) || (x + y == 13 && x in 10..11) -> shine
                x == 4 && y == 4 -> spark
                v < 0.16f -> y1
                v > 0.84f -> y3
                else -> y2
            }
        }
        return out
    }

    private val TntLetters = listOf(
        "###.#..#.###",
        ".#..##.#..#.",
        ".#..#.##..#.",
        ".#..#..#..#.",
    )

    private fun tnt(): IntArray {
        val r = intArrayOf(c(0x7E160E), c(0xA82318), c(0xCF3626), c(0xE65A44))
        val paper = c(0xE9E3D7); val paperDark = c(0xC2BAAA); val ink = c(0x261E1A)
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val v = n(x, y, 51)
            out[y * SIZE + x] = when {
                y in 5..10 -> {
                    val ly = y - 6; val lx = x - 2
                    when {
                        ly in 0..3 && lx in 0..11 && TntLetters[ly][lx] == '#' -> ink
                        y == 5 || y == 10 -> paperDark
                        v > 0.85f -> Px.mix(paper, paperDark, 0.5f)
                        else -> paper
                    }
                }
                y == 0 || y == SIZE - 1 -> r[0]
                else -> {
                    val stick = intArrayOf(r[1], r[3], r[2], r[1])[x % 4]
                    if (v > 0.88f) Px.mix(stick, r[3], 0.5f) else if (v < 0.1f) Px.mix(stick, r[0], 0.5f) else stick
                }
            }
        }
        return out
    }

    private fun stone(x: Int, y: Int, salt: Int): Int {
        val s = intArrayOf(c(0x5C5C5C), c(0x6D6D6D), c(0x7D7D7D), c(0x8C8C8C), c(0x9A9A9A))
        val v = 0.55f * n(x / 2, y / 2, salt) + 0.45f * n(x, y, salt + 1)
        return Px.pick(v, s, floatArrayOf(0.14f, 0.38f, 0.66f, 0.88f))
    }

    private val DiamondMap = listOf(
        "................",
        "................",
        "..ab.........ab.",
        ".acbd.......acd.",
        "..bd.........d..",
        "................",
        ".......ab.......",
        "......acbd......",
        ".......bd.......",
        "................",
        "..ab.........ab.",
        ".acd........acbd",
        "..d..........bd.",
        "......ab........",
        ".....acd........",
        "......d.........",
    )

    private fun diamondOre(): IntArray {
        val ore = Px.map(DiamondMap, mapOf('a' to c(0xD6FFF9), 'c' to c(0x5BEFE5), 'b' to c(0x22BEC4), 'd' to c(0x117B83)))
        return IntArray(SIZE * SIZE) { i -> if (ore[i] != 0) ore[i] else stone(i % SIZE, i / SIZE, 61) }
    }

    private fun lapis(): IntArray {
        val l = intArrayOf(c(0x12317C), c(0x1B45A3), c(0x2458C4), c(0x3A73DA), c(0x6E9FF0))
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val v = 0.5f * n(x / 2, y / 2, 71) + 0.5f * n(x, y, 72)
            out[y * SIZE + x] = when {
                x == 0 || y == 0 -> l[3]
                x == SIZE - 1 || y == SIZE - 1 -> l[0]
                else -> Px.pick(v, l, floatArrayOf(0.15f, 0.42f, 0.72f, 0.93f))
            }
        }
        return out
    }

    private fun obsidian(): IntArray {
        val o = intArrayOf(c(0x1A1030), c(0x2A1A4A), c(0x3A2463), c(0x52357F), c(0x8462C2))
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val blot = 0.6f * n(x / 2, y / 2, 81) + 0.4f * n(x, y, 83)
            val v = n(x, y, 82)
            out[y * SIZE + x] = when {
                v > 0.94f -> o[4]
                blot > 0.68f -> if (v > 0.5f) o[3] else o[2]
                blot < 0.28f -> o[0]
                else -> if (v < 0.4f) o[1] else o[2]
            }
        }
        return out
    }

    private val CobbleSeeds = listOf(
        2f to 2f, 8.5f to 1f, 14f to 4f, 5f to 7f, 11f to 8.5f, 1f to 11f, 7f to 13f, 13.5f to 13.5f,
    )

    private fun cobbleCell(x: Float, y: Float): Pair<Int, Float> {
        var best = 0; var d1 = 1e9f; var d2 = 1e9f
        for ((i, s) in CobbleSeeds.withIndex()) {
            for (ox in -1..1) for (oy in -1..1) {
                val d = Px.dist(x, y, s.first + ox * SIZE, s.second + oy * SIZE)
                if (d < d1) { d2 = d1; d1 = d; best = i } else if (d < d2) d2 = d
            }
        }
        return best to (d2 - d1)
    }

    private fun cobblestone(): IntArray {
        val mortar = intArrayOf(c(0x3A3A3A), c(0x474747))
        val tones = intArrayOf(c(0x7A7A7A), c(0x8C8C8C), c(0x6E6E6E), c(0x999999))
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val (stone, gap) = cobbleCell(x + 0.5f, y + 0.5f)
            val v = n(x, y, 91)
            out[y * SIZE + x] = if (gap < 1.3f) {
                if (v < 0.5f) mortar[0] else mortar[1]
            } else {
                val base = tones[stone % tones.size]
                val upLeft = cobbleCell(x - 0.5f, y - 0.5f).first != stone
                val downRight = cobbleCell(x + 1.5f, y + 1.5f).first != stone
                when {
                    upLeft -> Px.mix(base, c(0xFFFFFF), 0.18f)
                    downRight -> Px.mix(base, c(0x000000), 0.22f)
                    v > 0.85f -> Px.mix(base, c(0xFFFFFF), 0.1f)
                    v < 0.15f -> Px.mix(base, c(0x000000), 0.12f)
                    else -> base
                }
            }
        }
        return out
    }
}

/** Draw a block-world block: its material texture scaled up with hard pixel edges. */
internal fun DrawScope.drawVoxel(topLeft: Offset, cell: Float, color: Color) {
    val m = VoxelMaterial.forColor(color)
    val img = TileTextures.get(TileStyle.VOXEL, m.ordinal, 0, VoxelTextures.SIZE) { VoxelTextures.pixels(m) }
    drawTexture(img, topLeft, cell, color)
}

