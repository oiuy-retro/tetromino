package com.oiuy.tetromino.ui

import androidx.compose.ui.graphics.Color
import com.oiuy.tetromino.game.PieceType
import org.junit.Assert.*
import org.junit.Test

class VoxelTexturesTest {
    @Test fun everyPieceGetsItsOwnMaterial() {
        val materials = PieceType.entries.map { VoxelMaterial.forColor(Color(it.argb)) }
        assertEquals(PieceType.entries.size, materials.toSet().size)
        assertEquals(VoxelMaterial.GRASS, VoxelMaterial.forColor(Color(PieceType.S.argb)))
        assertEquals(VoxelMaterial.ORE, VoxelMaterial.forColor(Color(PieceType.I.argb)))
        assertEquals(VoxelMaterial.STONE, VoxelMaterial.forColor(Color(0xFF808080)))
    }

    @Test fun texturesAreOpaqueTexturedAndStable() {
        for (t in PieceType.entries) {
            val c = Color(t.argb)
            val m = VoxelMaterial.forColor(c)
            val px = VoxelTextures.pixels(m, c)
            assertEquals(64, px.size)
            assertTrue("$m opaque", px.all { (it ushr 24) == 0xFF })
            assertTrue("$m has texture", px.toSet().size >= 6)
            assertArrayEquals("$m same every time", px, VoxelTextures.pixels(m, c))
        }
    }

    @Test fun grassSitsOnTopOfDirt() {
        val c = Color(PieceType.S.argb)
        val px = VoxelTextures.pixels(VoxelMaterial.GRASS, c)
        fun green(p: Int) = (p shr 8 and 0xFF) > (p shr 16 and 0xFF)
        assertTrue((0 until 7).all { green(px[it]) })
        assertTrue((7 * 8 until 7 * 8 + 7).none { green(px[it]) })
    }
}
