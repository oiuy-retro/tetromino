package com.oiuy.tetromino.ui

import androidx.compose.ui.graphics.Color
import com.oiuy.tetromino.game.PieceType
import org.junit.Assert.*
import org.junit.Test

class VoxelTexturesTest {
    private fun r(p: Int) = p shr 16 and 0xFF
    private fun g(p: Int) = p shr 8 and 0xFF
    private fun b(p: Int) = p and 0xFF

    @Test fun everyPieceGetsItsOwnBlock() {
        val materials = PieceType.PLAYABLE.map { VoxelMaterial.forColor(Color(it.argb)) }
        assertEquals(PieceType.PLAYABLE.size, materials.toSet().size)
        assertEquals(VoxelMaterial.GRASS, VoxelMaterial.forColor(Color(PieceType.S.argb)))
        assertEquals(VoxelMaterial.DIAMOND_ORE, VoxelMaterial.forColor(Color(PieceType.I.argb)))
        assertEquals(VoxelMaterial.TNT, VoxelMaterial.forColor(Color(PieceType.Z.argb)))
        assertEquals(VoxelMaterial.PLANKS, VoxelMaterial.forColor(Color(PieceType.L.argb)))
        assertEquals(VoxelMaterial.COBBLESTONE, VoxelMaterial.forColor(Color(0xFF6A6A74)))
    }

    @Test fun texturesAreSixteenPixelsSquareOpaqueNoisyAndStable() {
        for (m in VoxelMaterial.entries) {
            val px = VoxelTextures.pixels(m)
            assertEquals(16 * 16, px.size)
            assertTrue("$m opaque", px.all { (it ushr 24) == 0xFF })
            assertTrue("$m has a dithered palette", px.toSet().size >= 5)
            assertArrayEquals("$m same every time", px, VoxelTextures.pixels(m))
        }
    }

    @Test fun grassHangsOverDirtWithAJaggedEdge() {
        val px = VoxelTextures.pixels(VoxelMaterial.GRASS)
        fun green(p: Int) = g(p) > r(p) + 20
        for (x in 0 until 16) {
            val depth = VoxelTextures.grassDepth(x)
            assertTrue((0 until depth).all { green(px[it * 16 + x]) })
            assertTrue((depth until 16).none { green(px[it * 16 + x]) })
        }
        assertTrue("edge is jagged", (0 until 16).map { VoxelTextures.grassDepth(it) }.toSet().size >= 2)
    }

    @Test fun tntHasALightBandWithDarkLetters() {
        val px = VoxelTextures.pixels(VoxelMaterial.TNT)
        val band = (6..9).flatMap { y -> (0 until 16).map { px[y * 16 + it] } }
        assertTrue(band.count { r(it) > 200 && g(it) > 200 } > 20)
        assertTrue(band.count { r(it) < 60 } >= 15)
        assertTrue((0 until 16).all { r(px[2 * 16 + it]) > g(px[2 * 16 + it]) + 60 })
    }

    @Test fun diamondOreIsCyanSpecksInGreyStone() {
        val px = VoxelTextures.pixels(VoxelMaterial.DIAMOND_ORE)
        val cyan = px.count { b(it) > r(it) + 60 && g(it) > r(it) + 60 }
        val grey = px.count { kotlin.math.abs(r(it) - b(it)) < 6 && kotlin.math.abs(r(it) - g(it)) < 6 }
        assertTrue(cyan in 20..80)
        assertTrue(grey > 160)
    }
}
