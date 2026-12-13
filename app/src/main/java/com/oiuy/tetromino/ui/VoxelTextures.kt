package com.oiuy.tetromino.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * The materials of the voxel style, one per piece colour. These are made here from simple
 * rules (noise, lines and spots on an 8 by 8 grid), not taken from any game.
 */
enum class VoxelMaterial { BRICK, PLANKS, GOLD, GRASS, ORE, ICE, CRYSTAL, STONE;

    companion object {
        /** Material for a piece colour: red brick, orange planks, yellow gold, green grass, cyan ore, blue ice, purple crystal, grey stone. */
        fun forColor(c: Color): VoxelMaterial = when (hueBin(c)) {
            0 -> BRICK
            1 -> PLANKS
            2 -> GOLD
            3 -> GRASS
            4 -> ORE
            5 -> ICE
            6 -> CRYSTAL
            else -> STONE
        }
    }
}

object VoxelTextures {
    const val SIZE = 8

    /** A fixed pseudo-random value in 0..1 for a pixel, so each texture is the same every frame. */
    private fun noise(x: Int, y: Int, salt: Int): Float {
        var h = x * 374761393 + y * 668265263 + salt * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f
    }

    private val Dirt = Color(0xFF7A5232)
    private val Stone = Color(0xFF8A8A8A)
    private val Mortar = Color(0xFFC9BFB2)

    /** The texture's pixels, row by row from the top, as opaque ARGB. */
    fun pixels(material: VoxelMaterial, color: Color): IntArray {
        val base = color.copy(alpha = 1f)
        val out = IntArray(SIZE * SIZE)
        val m = material.ordinal
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val n = noise(x, y, m)
            val c: Color = when (material) {
                VoxelMaterial.BRICK -> {
                    val mortarRow = y == 3 || y == 7
                    val mortarCol = (y < 3 && x == 3) || (y in 4..6 && x == 7)
                    if (mortarRow || mortarCol) lerp(Mortar, Color.Black, 0.15f * n)
                    else lerp(lerp(base, Color.Black, 0.2f), Color.Black, 0.25f * n)
                }
                VoxelMaterial.PLANKS -> {
                    val seam = y % 2 == 1
                    val joint = (y / 2 % 2 == 0 && x == 5) || (y / 2 % 2 == 1 && x == 2)
                    val wood = lerp(base, Color(0xFF8B5A2B), 0.45f)
                    when {
                        seam -> lerp(wood, Color.Black, 0.4f)
                        joint -> lerp(wood, Color.Black, 0.3f)
                        else -> lerp(wood, if (noise(x / 3, y, m) > 0.5f) Color.White else Color.Black, 0.12f * n)
                    }
                }
                VoxelMaterial.GOLD -> {
                    val sparkle = (x == 2 && y == 2) || (x == 5 && y == 4) || (x == 3 && y == 6)
                    when {
                        sparkle -> Color.White
                        y == 0 || x == 0 -> lerp(base, Color.White, 0.45f)
                        y == SIZE - 1 || x == SIZE - 1 -> lerp(base, Color(0xFF8A5A00), 0.55f)
                        else -> lerp(lerp(base, Color(0xFFFFC21A), 0.3f), Color.White, 0.18f * n)
                    }
                }
                VoxelMaterial.GRASS -> {
                    val grassDepth = if (noise(x, 0, m + 11) > 0.5f) 3 else 2
                    if (y < grassDepth) lerp(lerp(base, Color(0xFF3FA33A), 0.5f), Color.Black, 0.25f * n)
                    else if (n > 0.82f) lerp(Dirt, Color.White, 0.2f)
                    else lerp(Dirt, Color.Black, 0.3f * n)
                }
                VoxelMaterial.ORE -> {
                    val spot = OreSpots.any { it.first == x && it.second == y }
                    if (spot) {
                        if (noise(x, y, m + 5) > 0.5f) lerp(base, Color.White, 0.35f) else base
                    } else lerp(Stone, Color.Black, 0.35f * n)
                }
                VoxelMaterial.ICE -> {
                    val crack = (x + y == 6) || (x - y == 3 && y < 4)
                    val ice = lerp(base, Color.White, 0.55f)
                    if (crack) Color.White else lerp(ice, base, 0.25f * n)
                }
                VoxelMaterial.CRYSTAL -> {
                    val facet = (x + y) % 4
                    val shard = lerp(base, Color(0xFF2A0A40), 0.35f)
                    when {
                        n > 0.9f -> Color.White
                        facet == 0 -> lerp(shard, Color.White, 0.45f)
                        facet == 1 -> lerp(shard, Color.White, 0.2f)
                        else -> lerp(shard, Color.Black, 0.2f * n)
                    }
                }
                VoxelMaterial.STONE -> {
                    val crack = (y == 2 && x < 5) || (x == 4 && y in 2..5) || (y == 5 && x >= 4)
                    if (crack) lerp(Stone, Color.Black, 0.5f) else lerp(lerp(base, Stone, 0.6f), Color.Black, 0.3f * n)
                }
            }
            // A little shade along the bottom and right so blocks stay easy to tell apart.
            val shaded = if (y == SIZE - 1 || x == SIZE - 1) lerp(c, Color.Black, 0.2f) else c
            out[y * SIZE + x] = shaded.copy(alpha = 1f).toArgb()
        }
        return out
    }

    /** Ore pieces dotted through the stone. */
    private val OreSpots = listOf(
        1 to 1, 2 to 1, 1 to 2,
        5 to 2, 6 to 2, 5 to 3,
        2 to 5, 3 to 5, 3 to 6,
        6 to 6,
    )

    private val cache = HashMap<Long, ImageBitmap>()

    /** The texture as an image, made once for each material and colour. */
    fun image(material: VoxelMaterial, color: Color): ImageBitmap {
        val key = (material.ordinal.toLong() shl 32) or (color.copy(alpha = 1f).toArgb().toLong() and 0xFFFFFFFFL)
        return cache.getOrPut(key) {
            Bitmap.createBitmap(pixels(material, color), SIZE, SIZE, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    }
}

/** Draw a voxel block: its material texture scaled up with hard pixel edges. */
internal fun DrawScope.drawVoxel(topLeft: Offset, cell: Float, color: Color) {
    val img = VoxelTextures.image(VoxelMaterial.forColor(color), color)
    val x0 = (topLeft.x + 1f).roundToInt()
    val y0 = (topLeft.y + 1f).roundToInt()
    val x1 = (topLeft.x + cell - 1f).roundToInt()
    val y1 = (topLeft.y + cell - 1f).roundToInt()
    drawImage(
        img,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(VoxelTextures.SIZE, VoxelTextures.SIZE),
        dstOffset = IntOffset(x0, y0),
        dstSize = IntSize((x1 - x0).coerceAtLeast(1), (y1 - y0).coerceAtLeast(1)),
        alpha = color.alpha,
        filterQuality = FilterQuality.None,
    )
}
