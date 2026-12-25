package com.oiuy.tetromino.ai

import com.oiuy.tetromino.game.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class AiTest {
    private fun game(seed: Int = 1) = Game(1, Random(seed))

    private fun Game.clearAll() { for (y in 0 until Game.HEIGHT) for (x in 0 until Game.WIDTH) board[y][x] = null }
    private fun Game.row(y: Int, vararg gaps: Int) { for (x in 0 until Game.WIDTH) board[y][x] = if (x in gaps) null else PieceType.Z }

    @Test fun searchFindsEveryDropAndTheTuckUnderAnOverhang() {
        val g = game()
        g.clearAll()
        // A roof over columns 0-1 at height 2, open below.
        g.board[2][0] = PieceType.Z; g.board[2][1] = PieceType.Z
        val piece = ActivePiece(PieceType.O, Rotation.SPAWN, 4, 20)
        val drops = PlacementSearch(AiBoard.of(g.board)).search(piece, allowSoftDrop = false)
        assertEquals("an O has nine straight drops", 9, drops.size)
        val all = PlacementSearch(AiBoard.of(g.board)).search(piece, allowSoftDrop = true)
        assertTrue("tucked under the roof", all.any { it.x == 0 && it.y == 1 })
        assertFalse(drops.any { it.x == 0 && it.y == 1 })
    }

    @Test fun pathReachesATuckAndEndsWithOnlyDownMoves() {
        val g = game()
        g.clearAll()
        g.board[2][0] = PieceType.Z; g.board[2][1] = PieceType.Z
        val piece = ActivePiece(PieceType.O, Rotation.SPAWN, 4, 20)
        val board = AiBoard.of(g.board)
        val target = PlacementSearch(board).search(piece, true).first { it.x == 0 && it.y == 1 }
        val path = PlacementSearch(board).path(piece, target)!!
        assertEquals(AiInput.LEFT, path.last()) // slides in sideways at the bottom
        assertTrue(path.count { it == AiInput.DOWN } > 10)
    }

    @Test fun searchFindsATSpinDouble() {
        val g = game()
        g.clearAll()
        // Classic slot: bottom row missing column 4, next row missing 3-5, roof at column 3.
        g.row(0, 4)
        g.row(1, 3, 4, 5)
        for (x in 0..3) g.board[2][x] = PieceType.Z
        val t = ActivePiece(PieceType.T, Rotation.SPAWN, 3, 20)
        val spins = PlacementSearch(AiBoard.of(g.board)).search(t, true).filter { it.tSpin == TSpin.FULL }
        val tsd = spins.firstOrNull { AiSim.lock(AiBoard.of(g.board), it).lines == 2 }
        assertNotNull("a T-spin double is found", tsd)
    }

    @Test fun expertTakesTheTSpinDouble() {
        val g = Game(1, Random(1))
        g.clearAll()
        g.row(0, 4)
        g.row(1, 3, 4, 5)
        for (x in 0..3) g.board[2][x] = PieceType.Z
        g.debugSetCurrent(ActivePiece(PieceType.T, Rotation.SPAWN, 3, 20))
        val plan = AiBrain(AiProfile.MASTER, scoreAttack = false, Random(1)).plan(g)!!
        assertFalse(plan.hold)
        assertEquals(TSpin.FULL, plan.target.tSpin)
    }

    @Test fun ambitiousLevelsTakeTheFourLineClear() {
        val g = Game(1, Random(1))
        g.clearAll()
        for (y in 0 until 4) g.row(y, 9)
        g.debugSetCurrent(ActivePiece(PieceType.I, Rotation.SPAWN, 3, 20))
        val plan = AiBrain(AiProfile.EXPERT, scoreAttack = true, Random(1)).plan(g)!!
        assertEquals(4, AiSim.lock(AiBoard.of(g.board), plan.target).lines)
    }

    @Test fun neverPlacesAPieceThatLocksOutWhenItHasAChoice() {
        val g = Game(1, Random(1))
        g.clearAll()
        for (y in 0 until 18) g.row(y, 0)
        g.debugSetCurrent(ActivePiece(PieceType.I, Rotation.SPAWN, 3, 21))
        val plan = AiBrain(AiProfile.ROOKIE, scoreAttack = false, Random(1)).plan(g)!!
        assertFalse(AiSim.lock(AiBoard.of(g.board), plan.target).lockOut)
    }

    /** Real-time play at the level's own speed, with gravity, entry delays and all. */
    private fun survives(level: AiProfile, seconds: Double, seed: Int): Game {
        val g = Game(1, Random(seed))
        val ai = AiPlayer(level, scoreAttack = false, Random(seed))
        var t = 0.0
        while (t < seconds && g.state == GameState.PLAYING) {
            ai.update(g, 1 / 60.0)
            g.tick(1 / 60.0)
            g.events.drain { }
            t += 1 / 60.0
        }
        return g
    }

    @Test fun skilledPlaysThreeMinutesInRealTime() {
        val g = survives(AiProfile.SKILLED, 180.0, 4)
        assertEquals(GameState.PLAYING, g.state)
        assertTrue("clears lines: ${g.lines}", g.lines >= 40)
    }

    @Test fun fasterLevelsPlaceMorePieces() {
        val rookie = survives(AiProfile.ROOKIE, 60.0, 5).piecesPlaced
        val casual = survives(AiProfile.CASUAL, 60.0, 5).piecesPlaced
        val master = survives(AiProfile.MASTER, 60.0, 5).piecesPlaced
        assertTrue("rookie $rookie < casual $casual", rookie < casual)
        assertTrue("casual $casual < master $master", casual < master)
        assertTrue("rookie is gentle: $rookie pieces a minute", rookie in 20..60)
    }

    @Test fun twentyLevelsGetFasterWithTheOldRookieAtTen() {
        assertEquals(20, AiLevel.entries.size)
        assertEquals(AiProfile.ROOKIE.copy(awareness = 0.5), AiLevel.LEVEL_10.profile)
        assertEquals(AiLevel.LEVEL_10, AiLevel.fromName("ROOKIE"))
        for ((a, b) in AiLevel.entries.zipWithNext()) {
            assertTrue("$b thinks faster than $a", b.profile.thinkSeconds < a.profile.thinkSeconds)
            assertTrue("$b presses faster than $a", b.profile.actionSeconds < a.profile.actionSeconds)
            assertTrue("$b slips no more than $a", b.profile.mistakeChance <= a.profile.mistakeChance)
        }
        val one = survives(AiLevel.LEVEL_1.profile, 60.0, 5).piecesPlaced
        val five = survives(AiLevel.LEVEL_5.profile, 60.0, 5).piecesPlaced
        val ten = survives(AiLevel.LEVEL_10.profile, 60.0, 5).piecesPlaced
        val fifteen = survives(AiLevel.LEVEL_15.profile, 60.0, 5).piecesPlaced
        val twenty = survives(AiLevel.LEVEL_20.profile, 60.0, 5).piecesPlaced
        println("pieces a minute: level 1 $one, 5 $five, 10 $ten, 15 $fifteen, 20 $twenty")
        assertTrue("level 1 $one < level 5 $five < level 10 $ten", one < five && five < ten)
        assertTrue("level 10 $ten < level 15 $fifteen < level 20 $twenty", ten < fifteen && fifteen < twenty)
        assertTrue("level 1 is very gentle: $one pieces a minute", one in 5..16)
    }
}
