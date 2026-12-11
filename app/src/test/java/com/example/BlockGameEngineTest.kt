package com.example

import com.example.game.BlockCatalog
import com.example.game.BlockColor
import com.example.game.BlockGameEngine
import com.example.game.BlockPiece
import com.example.game.CellOffset
import com.example.game.SavedGameSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockGameEngineTest {

    @Test
    fun placePiece_clearsFullRowAndColumnSimultaneously() {
        val mutableBoard = BlockGameEngine.createEmptyBoard().map { it.toMutableList() }.toMutableList()
        for (c in 0 until BlockGameEngine.BOARD_SIZE) {
            if (c != 4) mutableBoard[2][c] = BlockColor.CYAN
        }
        for (r in 0 until BlockGameEngine.BOARD_SIZE) {
            if (r != 2) mutableBoard[r][4] = BlockColor.AMBER
        }
        val board = mutableBoard.map { it.toList() }
        val dotPiece = BlockPiece("test_dot", "dot_1", listOf(CellOffset(0, 0)), BlockColor.CORAL)

        val result = BlockGameEngine.placePiece(board, dotPiece, 2, 4, currentStreak = 1)
        assertNotNull(result)
        result!!

        assertEquals(setOf(2), result.clearedRows)
        assertEquals(setOf(4), result.clearedCols)
        assertEquals(2, result.linesClearedCount)
        assertEquals(2, result.newStreak)
        // 10 (1 cell) + 300 (2 lines) + 50 (streak 1) = 360
        assertEquals(360, result.pointsEarned)
        for (c in 0 until BlockGameEngine.BOARD_SIZE) {
            assertNull(result.boardAfterClear[2][c])
        }
        for (r in 0 until BlockGameEngine.BOARD_SIZE) {
            assertNull(result.boardAfterClear[r][4])
        }
    }

    @Test
    fun hasAnyValidMove_detectsGameOverWhenTrayCannotFit() {
        val board = List(BlockGameEngine.BOARD_SIZE) { List(BlockGameEngine.BOARD_SIZE) { BlockColor.SKY } }
        val bigSquare = BlockCatalog.createPiece("square_2x2", BlockColor.AMBER)!!
        assertFalse(BlockGameEngine.hasAnyValidMove(board, listOf(bigSquare, null, null)))
    }

    @Test
    fun hasAnyValidMove_returnsTrueWhenSpaceExists() {
        val mutableBoard = List(BlockGameEngine.BOARD_SIZE) { MutableList<BlockColor?>(BlockGameEngine.BOARD_SIZE) { BlockColor.SKY } }
        mutableBoard[5][5] = null
        val dot = BlockCatalog.createPiece("dot_1", BlockColor.CYAN)!!
        assertTrue(BlockGameEngine.hasAnyValidMove(mutableBoard.map { it.toList() }, listOf(dot, null, null)))
    }

    @Test
    fun serializeAndDeserializeSnapshot_preservesBoardTrayAndScore() {
        val mutableBoard = BlockGameEngine.createEmptyBoard().map { it.toMutableList() }
        mutableBoard[0][0] = BlockColor.EMERALD
        mutableBoard[9][9] = BlockColor.VIOLET
        val tray = listOf(
            BlockCatalog.createPiece("bar_h3", BlockColor.CYAN, "p1"),
            null,
            BlockCatalog.createPiece("square_2x2", BlockColor.AMBER, "p3")
        )
        val snapshot = SavedGameSnapshot(
            board = mutableBoard.map { it.toList() },
            tray = tray,
            score = 1450,
            linesCleared = 7,
            currentStreak = 2,
            maxCombo = 3,
            blocksPlaced = 19
        )

        val json = BlockGameEngine.serializeSnapshot(snapshot)
        val restored = BlockGameEngine.deserializeSnapshot(json)

        assertNotNull(restored)
        restored!!
        assertEquals(1450, restored.score)
        assertEquals(7, restored.linesCleared)
        assertEquals(2, restored.currentStreak)
        assertEquals(3, restored.maxCombo)
        assertEquals(19, restored.blocksPlaced)
        assertEquals(BlockColor.EMERALD, restored.board[0][0])
        assertEquals(BlockColor.VIOLET, restored.board[9][9])
        assertEquals("bar_h3", restored.tray[0]?.shapeKey)
        assertNull(restored.tray[1])
        assertEquals("square_2x2", restored.tray[2]?.shapeKey)
    }
}
