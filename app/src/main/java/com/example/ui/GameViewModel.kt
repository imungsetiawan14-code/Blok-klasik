package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundEffect
import com.example.audio.SoundEffectsPlayer
import com.example.data.ScoreRepository
import com.example.game.BlockCatalog
import com.example.game.BlockColor
import com.example.game.BlockGameEngine
import com.example.game.BlockPiece
import com.example.game.CellOffset
import com.example.game.ClearPreview
import com.example.game.SavedGameSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GameViewModel(
    private val repository: ScoreRepository,
    private val soundPlayer: SoundEffectsPlayer,
    private val currentUserId: String,
    private val userDisplayName: String
) : ViewModel() {

    private val _gameState = MutableStateFlow(GameUiState())
    val gameState: StateFlow<GameUiState> = _gameState.asStateFlow()

    val scoreboardState: StateFlow<ScoreboardUiState> = combine(
        repository.observeTopScores(currentUserId),
        repository.observeUserStats(currentUserId),
        repository.observeCachedHighScore(currentUserId)
    ) { scores, userStats, cachedHigh ->
        val bestFromEntries = scores.maxOfOrNull { it.score.toInt() } ?: 0
        val statsHigh = (userStats?.highScore ?: 0L).toInt()
        val effectiveHigh = maxOf(cachedHigh, statsHigh, bestFromEntries)
        val gamesPlayed = maxOf((userStats?.gamesPlayed ?: 0L).toInt(), scores.size)
        val totalLines = maxOf(
            (userStats?.totalLinesCleared ?: 0L).toInt(),
            scores.sumOf { it.linesCleared.toInt() }
        )
        val avg = if (scores.isNotEmpty()) scores.sumOf { it.score.toInt() } / scores.size else 0

        ScoreboardUiState(
            isLoading = false,
            errorMessage = null,
            topScores = scores,
            highScore = effectiveHigh,
            gamesPlayed = gamesPlayed,
            totalLinesCleared = totalLines,
            averageScore = avg
        )
    }.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing scoreboard", rootError)
        emit(
            ScoreboardUiState(
                isLoading = false,
                errorMessage = rootError.localizedMessage ?: "Gagal memuat papan skor dari cloud."
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ScoreboardUiState(isLoading = true)
    )

    private var isAnimatingClear = false
    private var initialRunHighScore = 0
    private var hasRecordedCurrentRun = false
    private var popupCounter = 0L

    init {
        observePreferencesAndCloudHighScore()
        restoreOrStartGame()
    }

    private fun observePreferencesAndCloudHighScore() {
        viewModelScope.launch {
            repository.soundEnabledFlow.collect { enabled ->
                soundPlayer.setSoundEnabled(enabled)
                _gameState.update { it.copy(soundEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            repository.observeCachedHighScore(currentUserId).collect { cachedHigh ->
                _gameState.update { current ->
                    current.copy(highScore = maxOf(current.highScore, cachedHigh))
                }
            }
        }
        viewModelScope.launch {
            scoreboardState.collect { board ->
                if (!board.isLoading && board.errorMessage == null && board.highScore > 0) {
                    repository.cacheHighScoreIfHigher(currentUserId, board.highScore)
                    _gameState.update { current ->
                        current.copy(highScore = maxOf(current.highScore, board.highScore))
                    }
                }
            }
        }
    }

    private fun restoreOrStartGame() {
        viewModelScope.launch {
            val savedHigh = repository.getCachedHighScore(currentUserId)
            val savedSnapshot = repository.loadActiveGame(currentUserId)
            if (savedSnapshot != null && BlockGameEngine.hasAnyValidMove(savedSnapshot.board, savedSnapshot.tray)) {
                initialRunHighScore = savedHigh
                hasRecordedCurrentRun = false
                _gameState.update {
                    it.copy(
                        board = savedSnapshot.board,
                        tray = savedSnapshot.tray,
                        score = savedSnapshot.score,
                        highScore = maxOf(savedHigh, savedSnapshot.score),
                        hasBeatenHighScoreThisRun = savedHigh > 0 && savedSnapshot.score > savedHigh,
                        linesCleared = savedSnapshot.linesCleared,
                        currentStreak = savedSnapshot.currentStreak,
                        maxCombo = savedSnapshot.maxCombo,
                        blocksPlaced = savedSnapshot.blocksPlaced,
                        isGameOver = false,
                        isLoaded = true
                    )
                }
            } else {
                startFreshGame(savedHigh)
            }
        }
    }

    private fun startFreshGame(knownHighScore: Int? = null) {
        val board = BlockGameEngine.createEmptyBoard()
        val tray = BlockCatalog.generateTray()
        val high = knownHighScore ?: _gameState.value.highScore
        initialRunHighScore = high
        hasRecordedCurrentRun = false
        isAnimatingClear = false

        _gameState.update {
            it.copy(
                board = board,
                tray = tray,
                selectedTrayIndex = null,
                draggedTrayIndex = null,
                hoverAnchor = null,
                canPlaceAtHover = false,
                previewClear = ClearPreview(),
                clearingCells = emptySet(),
                score = 0,
                highScore = high,
                hasBeatenHighScoreThisRun = false,
                linesCleared = 0,
                currentStreak = 0,
                maxCombo = 0,
                blocksPlaced = 0,
                isGameOver = false,
                showRestartDialog = false,
                floatingPopup = null,
                isLoaded = true
            )
        }
        persistActiveSnapshot()
    }

    fun toggleSound() {
        val next = !_gameState.value.soundEnabled
        soundPlayer.setSoundEnabled(next)
        _gameState.update { it.copy(soundEnabled = next) }
        if (next) {
            soundPlayer.play(SoundEffect.PICKUP)
        }
        viewModelScope.launch {
            repository.setSoundEnabled(next)
        }
    }

    fun onPieceSelected(index: Int) {
        val state = _gameState.value
        if (state.isGameOver || isAnimatingClear) return
        if (index !in state.tray.indices || state.tray[index] == null) return

        val newSelection = if (state.selectedTrayIndex == index) null else index
        if (newSelection != null) {
            soundPlayer.play(SoundEffect.PICKUP)
        }
        _gameState.update {
            it.copy(selectedTrayIndex = newSelection)
        }
    }

    fun onDragStarted(index: Int) {
        val state = _gameState.value
        if (state.isGameOver || isAnimatingClear) return
        if (index !in state.tray.indices || state.tray[index] == null) return

        soundPlayer.play(SoundEffect.PICKUP)
        _gameState.update {
            it.copy(
                draggedTrayIndex = index,
                selectedTrayIndex = index,
                hoverAnchor = null,
                canPlaceAtHover = false,
                previewClear = ClearPreview()
            )
        }
    }

    fun onDragHover(anchorRow: Int?, anchorCol: Int?) {
        val state = _gameState.value
        val dragIndex = state.draggedTrayIndex ?: return
        val piece = state.tray.getOrNull(dragIndex) ?: return

        if (anchorRow == null || anchorCol == null) {
            if (state.hoverAnchor != null) {
                _gameState.update {
                    it.copy(
                        hoverAnchor = null,
                        canPlaceAtHover = false,
                        previewClear = ClearPreview()
                    )
                }
            }
            return
        }

        val anchor = CellOffset(anchorRow, anchorCol)
        if (anchor == state.hoverAnchor) return

        val canPlace = BlockGameEngine.canPlace(state.board, piece, anchorRow, anchorCol)
        val preview = if (canPlace) {
            BlockGameEngine.findClearableLines(state.board, piece, anchorRow, anchorCol)
        } else {
            ClearPreview()
        }

        _gameState.update {
            it.copy(
                hoverAnchor = anchor,
                canPlaceAtHover = canPlace,
                previewClear = preview
            )
        }
    }

    fun onDragEnded() {
        val state = _gameState.value
        val dragIndex = state.draggedTrayIndex ?: return
        val anchor = state.hoverAnchor
        val canPlace = state.canPlaceAtHover

        _gameState.update {
            it.copy(
                draggedTrayIndex = null,
                hoverAnchor = null,
                canPlaceAtHover = false,
                previewClear = ClearPreview()
            )
        }

        if (anchor != null) {
            if (canPlace) {
                placePieceAt(dragIndex, anchor.row, anchor.col)
            } else {
                soundPlayer.play(SoundEffect.INVALID)
            }
        }
    }

    fun onBoardCellTapped(row: Int, col: Int) {
        val state = _gameState.value
        if (state.isGameOver || isAnimatingClear) return
        val selectedIndex = state.selectedTrayIndex ?: return
        val piece = state.tray.getOrNull(selectedIndex) ?: return

        val anchorRow = (row - piece.rows / 2).coerceIn(0, BlockGameEngine.BOARD_SIZE - piece.rows)
        val anchorCol = (col - piece.cols / 2).coerceIn(0, BlockGameEngine.BOARD_SIZE - piece.cols)

        if (BlockGameEngine.canPlace(state.board, piece, anchorRow, anchorCol)) {
            placePieceAt(selectedIndex, anchorRow, anchorCol)
        } else if (BlockGameEngine.canPlace(state.board, piece, row, col)) {
            placePieceAt(selectedIndex, row, col)
        } else {
            soundPlayer.play(SoundEffect.INVALID)
        }
    }

    private fun placePieceAt(trayIndex: Int, anchorRow: Int, anchorCol: Int) {
        val state = _gameState.value
        if (state.isGameOver || isAnimatingClear) return
        val piece = state.tray.getOrNull(trayIndex) ?: return

        val result = BlockGameEngine.placePiece(
            board = state.board,
            piece = piece,
            anchorRow = anchorRow,
            anchorCol = anchorCol,
            currentStreak = state.currentStreak
        ) ?: run {
            soundPlayer.play(SoundEffect.INVALID)
            return
        }

        val updatedTray = state.tray.toMutableList()
        updatedTray[trayIndex] = null

        val newScore = state.score + result.pointsEarned
        val newLinesCleared = state.linesCleared + result.linesClearedCount
        val newBlocksPlaced = state.blocksPlaced + 1
        val newMaxCombo = maxOf(state.maxCombo, result.linesClearedCount, result.newStreak)
        val newHighScore = maxOf(state.highScore, newScore)
        val justBrokeExistingRecord = !state.hasBeatenHighScoreThisRun &&
            initialRunHighScore > 0 &&
            newScore > initialRunHighScore
        val hasBeatenNow = state.hasBeatenHighScoreThisRun ||
            (initialRunHighScore > 0 && newScore > initialRunHighScore)

        val popup = ScorePopupEvent(
            id = ++popupCounter,
            points = result.pointsEarned,
            linesCleared = result.linesClearedCount,
            comboStreak = result.newStreak,
            isNewRecord = justBrokeExistingRecord
        )

        soundPlayer.play(SoundEffect.PLACE)

        if (newHighScore > state.highScore) {
            viewModelScope.launch {
                repository.syncHighScoreToCloud(currentUserId, userDisplayName, newHighScore)
            }
        }

        if (result.linesClearedCount > 0) {
            isAnimatingClear = true
            _gameState.update {
                it.copy(
                    board = result.boardBeforeClear,
                    tray = updatedTray,
                    selectedTrayIndex = null,
                    clearingCells = result.clearedCells,
                    score = newScore,
                    highScore = newHighScore,
                    hasBeatenHighScoreThisRun = hasBeatenNow,
                    linesCleared = newLinesCleared,
                    currentStreak = result.newStreak,
                    maxCombo = newMaxCombo,
                    blocksPlaced = newBlocksPlaced,
                    floatingPopup = popup
                )
            }

            soundPlayer.play(SoundEffect.LINE_CLEAR, comboLevel = result.linesClearedCount + result.newStreak)
            if (justBrokeExistingRecord) {
                soundPlayer.play(SoundEffect.NEW_HIGH_SCORE)
            }

            viewModelScope.launch {
                delay(200L)
                isAnimatingClear = false
                finalizeTurnAfterPlacement(
                    boardAfterClear = result.boardAfterClear,
                    currentTray = updatedTray
                )
            }
        } else {
            if (justBrokeExistingRecord) {
                soundPlayer.play(SoundEffect.NEW_HIGH_SCORE)
            }
            _gameState.update {
                it.copy(
                    board = result.boardAfterClear,
                    tray = updatedTray,
                    selectedTrayIndex = null,
                    clearingCells = emptySet(),
                    score = newScore,
                    highScore = newHighScore,
                    hasBeatenHighScoreThisRun = hasBeatenNow,
                    linesCleared = newLinesCleared,
                    currentStreak = result.newStreak,
                    maxCombo = newMaxCombo,
                    blocksPlaced = newBlocksPlaced,
                    floatingPopup = popup
                )
            }
            finalizeTurnAfterPlacement(
                boardAfterClear = result.boardAfterClear,
                currentTray = updatedTray
            )
        }
    }

    private fun finalizeTurnAfterPlacement(
        boardAfterClear: List<List<BlockColor?>>,
        currentTray: List<BlockPiece?>
    ) {
        val trayEmpty = currentTray.all { it == null }
        val finalTray = if (trayEmpty) {
            soundPlayer.play(SoundEffect.NEW_TRAY)
            BlockCatalog.generateTray()
        } else {
            currentTray
        }

        val hasMoves = BlockGameEngine.hasAnyValidMove(boardAfterClear, finalTray)
        if (!hasMoves) {
            soundPlayer.play(SoundEffect.GAME_OVER)
            _gameState.update {
                it.copy(
                    board = boardAfterClear,
                    tray = finalTray,
                    clearingCells = emptySet(),
                    isGameOver = true
                )
            }
            recordCurrentGameFinished()
        } else {
            _gameState.update {
                it.copy(
                    board = boardAfterClear,
                    tray = finalTray,
                    clearingCells = emptySet()
                )
            }
            persistActiveSnapshot()
        }
    }

    fun clearFloatingPopup(popupId: Long) {
        _gameState.update { current ->
            if (current.floatingPopup?.id == popupId) {
                current.copy(floatingPopup = null)
            } else {
                current
            }
        }
    }

    fun requestRestart() {
        val state = _gameState.value
        if (state.isGameOver || state.score == 0) {
            confirmRestart()
        } else {
            _gameState.update { it.copy(showRestartDialog = true) }
        }
    }

    fun dismissRestartDialog() {
        _gameState.update { it.copy(showRestartDialog = false) }
    }

    fun confirmRestart() {
        val state = _gameState.value
        if (!state.isGameOver && state.score > 0) {
            recordCurrentGameFinished()
        }
        soundPlayer.play(SoundEffect.NEW_TRAY)
        startFreshGame(maxOf(state.highScore, state.score))
    }

    fun clearScoreboardHistory() {
        viewModelScope.launch {
            repository.clearAllScoreHistory(currentUserId, userDisplayName)
            initialRunHighScore = 0
            _gameState.update {
                it.copy(
                    highScore = it.score,
                    hasBeatenHighScoreThisRun = false
                )
            }
        }
    }

    private fun recordCurrentGameFinished() {
        if (hasRecordedCurrentRun) return
        hasRecordedCurrentRun = true
        val state = _gameState.value
        viewModelScope.launch {
            repository.saveActiveGame(currentUserId, null)
            repository.recordFinishedGame(
                userId = currentUserId,
                displayName = userDisplayName,
                score = state.score,
                linesCleared = state.linesCleared,
                maxCombo = state.maxCombo,
                blocksPlaced = state.blocksPlaced,
                isHighScoreRecord = state.score > 0 && state.score >= state.highScore && state.score > initialRunHighScore
            )
        }
    }

    private fun persistActiveSnapshot() {
        val state = _gameState.value
        if (state.isGameOver) return
        val snapshot = SavedGameSnapshot(
            board = state.board,
            tray = state.tray,
            score = state.score,
            linesCleared = state.linesCleared,
            currentStreak = state.currentStreak,
            maxCombo = state.maxCombo,
            blocksPlaced = state.blocksPlaced
        )
        viewModelScope.launch {
            repository.saveActiveGame(currentUserId, snapshot)
        }
    }

    private companion object {
        const val TAG = "GameViewModel"
    }
}
