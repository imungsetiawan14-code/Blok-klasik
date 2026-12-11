package com.example.game

data class ClearPreview(
    val rows: Set<Int> = emptySet(),
    val cols: Set<Int> = emptySet()
) {
    val totalLines: Int get() = rows.size + cols.size
}

data class PlacementResult(
    val boardBeforeClear: List<List<BlockColor?>>,
    val boardAfterClear: List<List<BlockColor?>>,
    val clearedRows: Set<Int>,
    val clearedCols: Set<Int>,
    val clearedCells: Set<CellOffset>,
    val pointsEarned: Int,
    val linesClearedCount: Int,
    val newStreak: Int
)

data class SavedGameSnapshot(
    val board: List<List<BlockColor?>>,
    val tray: List<BlockPiece?>,
    val score: Int,
    val linesCleared: Int,
    val currentStreak: Int,
    val maxCombo: Int,
    val blocksPlaced: Int
)

object BlockGameEngine {

    const val BOARD_SIZE = 10

    fun createEmptyBoard(): List<List<BlockColor?>> =
        List(BOARD_SIZE) { List(BOARD_SIZE) { null } }

    fun canPlace(
        board: List<List<BlockColor?>>,
        piece: BlockPiece,
        anchorRow: Int,
        anchorCol: Int
    ): Boolean {
        for (cell in piece.cells) {
            val r = anchorRow + cell.row
            val c = anchorCol + cell.col
            if (r !in 0 until BOARD_SIZE || c !in 0 until BOARD_SIZE) return false
            if (board[r][c] != null) return false
        }
        return true
    }

    fun findClearableLines(
        board: List<List<BlockColor?>>,
        piece: BlockPiece,
        anchorRow: Int,
        anchorCol: Int
    ): ClearPreview {
        if (!canPlace(board, piece, anchorRow, anchorCol)) return ClearPreview()

        val temp = board.map { it.toMutableList() }
        for (cell in piece.cells) {
            temp[anchorRow + cell.row][anchorCol + cell.col] = piece.color
        }

        val fullRows = mutableSetOf<Int>()
        for (r in 0 until BOARD_SIZE) {
            if ((0 until BOARD_SIZE).all { c -> temp[r][c] != null }) {
                fullRows.add(r)
            }
        }

        val fullCols = mutableSetOf<Int>()
        for (c in 0 until BOARD_SIZE) {
            if ((0 until BOARD_SIZE).all { r -> temp[r][c] != null }) {
                fullCols.add(c)
            }
        }

        return ClearPreview(rows = fullRows, cols = fullCols)
    }

    fun placePiece(
        board: List<List<BlockColor?>>,
        piece: BlockPiece,
        anchorRow: Int,
        anchorCol: Int,
        currentStreak: Int
    ): PlacementResult? {
        if (!canPlace(board, piece, anchorRow, anchorCol)) return null

        val placedGrid = board.map { it.toMutableList() }
        for (cell in piece.cells) {
            placedGrid[anchorRow + cell.row][anchorCol + cell.col] = piece.color
        }
        val boardBeforeClear = placedGrid.map { it.toList() }

        val fullRows = (0 until BOARD_SIZE).filter { r ->
            (0 until BOARD_SIZE).all { c -> placedGrid[r][c] != null }
        }.toSet()

        val fullCols = (0 until BOARD_SIZE).filter { c ->
            (0 until BOARD_SIZE).all { r -> placedGrid[r][c] != null }
        }.toSet()

        val clearedCells = mutableSetOf<CellOffset>()
        for (r in fullRows) {
            for (c in 0 until BOARD_SIZE) {
                placedGrid[r][c] = null
                clearedCells.add(CellOffset(r, c))
            }
        }
        for (c in fullCols) {
            for (r in 0 until BOARD_SIZE) {
                placedGrid[r][c] = null
                clearedCells.add(CellOffset(r, c))
            }
        }

        val linesCleared = fullRows.size + fullCols.size
        val placementPoints = piece.cellCount * 10
        val linePoints = when (linesCleared) {
            0 -> 0
            1 -> 100
            2 -> 300
            3 -> 600
            4 -> 1000
            else -> linesCleared * 350
        }
        val streakBonus = if (linesCleared > 0 && currentStreak > 0) currentStreak * 50 else 0
        val newStreak = if (linesCleared > 0) currentStreak + 1 else 0

        return PlacementResult(
            boardBeforeClear = boardBeforeClear,
            boardAfterClear = placedGrid.map { it.toList() },
            clearedRows = fullRows,
            clearedCols = fullCols,
            clearedCells = clearedCells,
            pointsEarned = placementPoints + linePoints + streakBonus,
            linesClearedCount = linesCleared,
            newStreak = newStreak
        )
    }

    fun hasAnyValidMove(
        board: List<List<BlockColor?>>,
        tray: List<BlockPiece?>
    ): Boolean {
        val activePieces = tray.filterNotNull()
        if (activePieces.isEmpty()) return true
        for (piece in activePieces) {
            for (r in 0..BOARD_SIZE - piece.rows) {
                for (c in 0..BOARD_SIZE - piece.cols) {
                    if (canPlace(board, piece, r, c)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    fun serializeSnapshot(snapshot: SavedGameSnapshot): String {
        val boardEncoded = buildString(BOARD_SIZE * BOARD_SIZE) {
            for (row in snapshot.board) {
                for (cell in row) {
                    append(cell?.ordinal?.toString() ?: "-")
                }
            }
        }
        val trayEncoded = snapshot.tray.joinToString(";") { piece ->
            if (piece == null) "_" else "${piece.id},${piece.shapeKey},${piece.color.name}"
        }
        return listOf(
            "v1",
            snapshot.score.toString(),
            snapshot.linesCleared.toString(),
            snapshot.currentStreak.toString(),
            snapshot.maxCombo.toString(),
            snapshot.blocksPlaced.toString(),
            boardEncoded,
            trayEncoded
        ).joinToString("|")
    }

    fun deserializeSnapshot(encoded: String): SavedGameSnapshot? {
        return try {
            val parts = encoded.split("|")
            if (parts.size != 8 || parts[0] != "v1") return null

            val score = parts[1].toInt()
            val linesCleared = parts[2].toInt()
            val currentStreak = parts[3].toInt()
            val maxCombo = parts[4].toInt()
            val blocksPlaced = parts[5].toInt()
            val boardEncoded = parts[6]
            if (boardEncoded.length != BOARD_SIZE * BOARD_SIZE) return null

            val board = List(BOARD_SIZE) { r ->
                List(BOARD_SIZE) { c ->
                    val ch = boardEncoded[r * BOARD_SIZE + c]
                    if (ch == '-') null else BlockColor.entries.getOrNull(ch.digitToInt())
                }
            }

            val trayParts = parts[7].split(";")
            if (trayParts.size != 3) return null
            val tray = trayParts.map { item ->
                if (item == "_") {
                    null
                } else {
                    val fields = item.split(",")
                    if (fields.size != 3) return null
                    val id = fields[0].ifBlank { null }
                    val shapeKey = fields[1]
                    val color = BlockColor.entries.firstOrNull { it.name == fields[2] } ?: BlockColor.CYAN
                    BlockCatalog.createPiece(shapeKey, color, id)
                }
            }

            SavedGameSnapshot(
                board = board,
                tray = tray,
                score = score,
                linesCleared = linesCleared,
                currentStreak = currentStreak,
                maxCombo = maxCombo,
                blocksPlaced = blocksPlaced
            )
        } catch (_: Exception) {
            null
        }
    }
}
