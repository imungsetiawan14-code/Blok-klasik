package com.example.ui

import com.example.data.ScoreRecord
import com.example.game.BlockColor
import com.example.game.BlockGameEngine
import com.example.game.BlockPiece
import com.example.game.CellOffset
import com.example.game.ClearPreview

data class ScorePopupEvent(
    val id: Long,
    val points: Int,
    val linesCleared: Int,
    val comboStreak: Int,
    val isNewRecord: Boolean
)

data class GameUiState(
    val board: List<List<BlockColor?>> = BlockGameEngine.createEmptyBoard(),
    val tray: List<BlockPiece?> = listOf(null, null, null),
    val selectedTrayIndex: Int? = null,
    val draggedTrayIndex: Int? = null,
    val hoverAnchor: CellOffset? = null,
    val canPlaceAtHover: Boolean = false,
    val previewClear: ClearPreview = ClearPreview(),
    val clearingCells: Set<CellOffset> = emptySet(),
    val score: Int = 0,
    val highScore: Int = 0,
    val hasBeatenHighScoreThisRun: Boolean = false,
    val linesCleared: Int = 0,
    val currentStreak: Int = 0,
    val maxCombo: Int = 0,
    val blocksPlaced: Int = 0,
    val isGameOver: Boolean = false,
    val soundEnabled: Boolean = true,
    val showRestartDialog: Boolean = false,
    val floatingPopup: ScorePopupEvent? = null,
    val isLoaded: Boolean = false
)

data class ScoreboardUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val topScores: List<ScoreRecord> = emptyList(),
    val highScore: Int = 0,
    val gamesPlayed: Int = 0,
    val totalLinesCleared: Int = 0,
    val averageScore: Int = 0
)
