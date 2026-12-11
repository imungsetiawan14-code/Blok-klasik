package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.BlockGameEngine
import com.example.game.BlockPiece
import com.example.ui.GameUiState
import com.example.ui.ScorePopupEvent
import com.example.ui.components.BlockPieceCanvas
import com.example.ui.components.GameBoardGrid
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.ArcadeCyanSoft
import com.example.ui.theme.ArcadeEmerald
import com.example.ui.theme.ArcadeGold
import com.example.ui.theme.ArcadeGoldSoft
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.SlateSurfaceHigh
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GameScreen(
    state: GameUiState,
    onToggleSound: () -> Unit,
    onOpenScoreboard: () -> Unit,
    onRequestRestart: () -> Unit,
    onConfirmRestart: () -> Unit,
    onDismissRestart: () -> Unit,
    onPieceSelected: (Int) -> Unit,
    onDragStarted: (Int) -> Unit,
    onDragHover: (Int?, Int?) -> Unit,
    onDragEnded: () -> Unit,
    onBoardCellTapped: (Int, Int) -> Unit,
    onPopupConsumed: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val fingerLiftPx = with(density) { 68.dp.toPx() }

    var rootTopLeftInRoot by remember { mutableStateOf(Offset.Zero) }
    var boardBoundsInRoot by remember { mutableStateOf(Rect.Zero) }
    var boardCellPx by remember { mutableFloatStateOf(0f) }
    val trayBoundsInRoot = remember { mutableStateMapOf<Int, Rect>() }
    var pointerInRoot by remember { mutableStateOf(Offset.Zero) }

    val draggedPiece = state.draggedTrayIndex?.let { state.tray.getOrNull(it) }
    val activePreviewPiece = draggedPiece ?: state.selectedTrayIndex?.let { state.tray.getOrNull(it) }

    LaunchedEffect(state.floatingPopup?.id) {
        val popupId = state.floatingPopup?.id ?: return@LaunchedEffect
        delay(1150L)
        onPopupConsumed(popupId)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1A2744),
                            SlateBackground
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.25f),
                        radius = size.maxDimension * 0.85f
                    )
                )
            }
            .onGloballyPositioned { coords ->
                rootTopLeftInRoot = coords.boundsInRoot().topLeft
            }
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                val isWideScreen = maxWidth >= 700.dp

                if (isWideScreen) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            BoardWithPopup(
                                state = state,
                                activePreviewPiece = activePreviewPiece,
                                onBoardBoundsChanged = { rect, cellPx ->
                                    boardBoundsInRoot = rect
                                    boardCellPx = cellPx
                                },
                                onBoardCellTapped = { r, c ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBoardCellTapped(r, c)
                                },
                                modifier = Modifier.widthIn(max = 460.dp)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            TopHudBar(
                                soundEnabled = state.soundEnabled,
                                onToggleSound = onToggleSound,
                                onOpenScoreboard = onOpenScoreboard,
                                onRequestRestart = onRequestRestart
                            )
                            ScoreHudRow(state = state)
                            HintBanner(hasSelectedPiece = state.selectedTrayIndex != null)
                            PieceTrayRow(
                                tray = state.tray,
                                selectedIndex = state.selectedTrayIndex,
                                draggedIndex = state.draggedTrayIndex,
                                onSlotBoundsChanged = { idx, rect -> trayBoundsInRoot[idx] = rect },
                                onSlotTapped = { idx ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPieceSelected(idx)
                                },
                                onSlotDragStart = { idx, localOffset ->
                                    val slotTopLeft = trayBoundsInRoot[idx]?.topLeft ?: Offset.Zero
                                    pointerInRoot = slotTopLeft + localOffset
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDragStarted(idx)
                                },
                                onSlotDrag = { idx, dragAmount ->
                                    pointerInRoot += dragAmount
                                    val piece = state.tray.getOrNull(idx)
                                    val anchor = computeAnchorFromPointer(
                                        pointerInRoot = pointerInRoot,
                                        fingerLiftPx = fingerLiftPx,
                                        piece = piece,
                                        boardBoundsInRoot = boardBoundsInRoot,
                                        boardCellPx = boardCellPx
                                    )
                                    onDragHover(anchor?.first, anchor?.second)
                                },
                                onSlotDragEnd = {
                                    onDragEnded()
                                }
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 500.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TopHudBar(
                                soundEnabled = state.soundEnabled,
                                onToggleSound = onToggleSound,
                                onOpenScoreboard = onOpenScoreboard,
                                onRequestRestart = onRequestRestart
                            )
                            ScoreHudRow(state = state)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BoardWithPopup(
                                state = state,
                                activePreviewPiece = activePreviewPiece,
                                onBoardBoundsChanged = { rect, cellPx ->
                                    boardBoundsInRoot = rect
                                    boardCellPx = cellPx
                                },
                                onBoardCellTapped = { r, c ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBoardCellTapped(r, c)
                                }
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            HintBanner(hasSelectedPiece = state.selectedTrayIndex != null)
                            PieceTrayRow(
                                tray = state.tray,
                                selectedIndex = state.selectedTrayIndex,
                                draggedIndex = state.draggedTrayIndex,
                                onSlotBoundsChanged = { idx, rect -> trayBoundsInRoot[idx] = rect },
                                onSlotTapped = { idx ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPieceSelected(idx)
                                },
                                onSlotDragStart = { idx, localOffset ->
                                    val slotTopLeft = trayBoundsInRoot[idx]?.topLeft ?: Offset.Zero
                                    pointerInRoot = slotTopLeft + localOffset
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDragStarted(idx)
                                },
                                onSlotDrag = { idx, dragAmount ->
                                    pointerInRoot += dragAmount
                                    val piece = state.tray.getOrNull(idx)
                                    val anchor = computeAnchorFromPointer(
                                        pointerInRoot = pointerInRoot,
                                        fingerLiftPx = fingerLiftPx,
                                        piece = piece,
                                        boardBoundsInRoot = boardBoundsInRoot,
                                        boardCellPx = boardCellPx
                                    )
                                    onDragHover(anchor?.first, anchor?.second)
                                },
                                onSlotDragEnd = {
                                    onDragEnded()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Floating dragged piece overlay (rendered above all layers, lifted above thumb)
        if (draggedPiece != null && boardCellPx > 0f) {
            val cellDp = with(density) { boardCellPx.toDp() }
            val pieceWidthPx = draggedPiece.cols * boardCellPx
            val pieceHeightPx = draggedPiece.rows * boardCellPx
            val localOffset = pointerInRoot - rootTopLeftInRoot
            val drawX = (localOffset.x - pieceWidthPx / 2f).roundToInt()
            val drawY = (localOffset.y - fingerLiftPx - pieceHeightPx / 2f).roundToInt()

            Box(
                modifier = Modifier
                    .offset { IntOffset(drawX, drawY) }
            ) {
                BlockPieceCanvas(
                    piece = draggedPiece,
                    cellSize = cellDp,
                    alpha = 0.94f
                )
            }
        }
    }

    if (state.showRestartDialog) {
        AlertDialog(
            onDismissRequest = onDismissRestart,
            containerColor = SlateSurfaceElevated,
            title = {
                Text(
                    text = stringResource(R.string.dialog_restart_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_restart_message),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmRestart,
                    modifier = Modifier.testTag("confirm_restart_button")
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissRestart,
                    modifier = Modifier.testTag("cancel_restart_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (state.isGameOver) {
        GameOverDialog(
            score = state.score,
            highScore = state.highScore,
            linesCleared = state.linesCleared,
            maxCombo = state.maxCombo,
            isNewRecord = state.hasBeatenHighScoreThisRun,
            onPlayAgain = onConfirmRestart,
            onViewScoreboard = onOpenScoreboard
        )
    }
}

private fun computeAnchorFromPointer(
    pointerInRoot: Offset,
    fingerLiftPx: Float,
    piece: BlockPiece?,
    boardBoundsInRoot: Rect,
    boardCellPx: Float
): Pair<Int, Int>? {
    if (piece == null || boardCellPx <= 0f || boardBoundsInRoot == Rect.Zero) return null
    val pieceWidthPx = piece.cols * boardCellPx
    val pieceHeightPx = piece.rows * boardCellPx

    val pieceTopLeftX = pointerInRoot.x - pieceWidthPx / 2f
    val pieceTopLeftY = (pointerInRoot.y - fingerLiftPx) - pieceHeightPx / 2f

    val relX = pieceTopLeftX - boardBoundsInRoot.left
    val relY = pieceTopLeftY - boardBoundsInRoot.top

    // Only engage hover when piece overlaps or is immediately adjacent to the board
    val margin = boardCellPx * 0.75f
    if (relX + pieceWidthPx < -margin ||
        relY + pieceHeightPx < -margin ||
        relX > boardBoundsInRoot.width + margin ||
        relY > boardBoundsInRoot.height + margin
    ) {
        return null
    }

    val col = (relX / boardCellPx).roundToInt()
    val row = (relY / boardCellPx).roundToInt()
    return row to col
}

@Composable
private fun BoardWithPopup(
    state: GameUiState,
    activePreviewPiece: BlockPiece?,
    onBoardBoundsChanged: (Rect, Float) -> Unit,
    onBoardCellTapped: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        GameBoardGrid(
            board = state.board,
            activePiece = if (state.draggedTrayIndex != null) activePreviewPiece else null,
            hoverAnchor = state.hoverAnchor,
            canPlaceAtHover = state.canPlaceAtHover,
            previewClear = state.previewClear,
            clearingCells = state.clearingCells,
            onBoardBoundsChanged = onBoardBoundsChanged,
            onCellTapped = onBoardCellTapped
        )

        androidx.compose.animation.AnimatedVisibility(
            visible = state.floatingPopup != null,
            enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) +
                slideInVertically { it / 3 } + fadeIn(),
            exit = scaleOut() + fadeOut()
        ) {
            state.floatingPopup?.let { popup ->
                FloatingScoreBadge(popup = popup)
            }
        }
    }
}

@Composable
private fun FloatingScoreBadge(popup: ScorePopupEvent) {
    val containerColor = if (popup.isNewRecord) ArcadeGold else SlateSurfaceHigh
    val contentColor = if (popup.isNewRecord) Color(0xFF281A00) else Color.White

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 10.dp,
        border = BorderStroke(
            1.5.dp,
            if (popup.isNewRecord) Color.White.copy(alpha = 0.7f) else ArcadeCyan
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (popup.isNewRecord) {
                Text(
                    text = stringResource(R.string.badge_new_record),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold
                )
            } else if (popup.linesCleared >= 2 || popup.comboStreak >= 2) {
                val label = buildString {
                    if (popup.linesCleared >= 2) append("${popup.linesCleared} BARIS!")
                    if (popup.comboStreak >= 2) {
                        if (isNotEmpty()) append(" • ")
                        append("KOMBO x${popup.comboStreak}")
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = ArcadeGold
                )
            }
            Text(
                text = "+${formatScore(popup.points)}",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun TopHudBar(
    soundEnabled: Boolean,
    onToggleSound: () -> Unit,
    onOpenScoreboard: () -> Unit,
    onRequestRestart: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(ArcadeCyan, Color(0xFF3B82F6))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = onToggleSound,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sound_toggle_button"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (soundEnabled) SlateSurfaceElevated else SlateSurface,
                    contentColor = if (soundEnabled) ArcadeCyan else MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    imageVector = if (soundEnabled) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = stringResource(
                        if (soundEnabled) R.string.cd_sound_on else R.string.cd_sound_off
                    )
                )
            }

            FilledTonalIconButton(
                onClick = onOpenScoreboard,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("scoreboard_button"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = ArcadeGoldSoft,
                    contentColor = ArcadeGold
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = stringResource(R.string.cd_scoreboard)
                )
            }

            FilledTonalIconButton(
                onClick = onRequestRestart,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("restart_button"),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = SlateSurfaceElevated,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.cd_restart)
                )
            }
        }
    }
}

@Composable
private fun ScoreHudRow(state: GameUiState) {
    val animatedScore by animateIntAsState(
        targetValue = state.score,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "score_roll"
    )
    val animatedHigh by animateIntAsState(
        targetValue = state.highScore,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "high_score_roll"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Current Score Card
        Card(
            modifier = Modifier
                .weight(1.15f)
                .testTag("current_score_card"),
            colors = CardDefaults.cardColors(containerColor = SlateSurfaceElevated),
            border = BorderStroke(
                1.dp,
                if (state.hasBeatenHighScoreThisRun) ArcadeGold else SlateSurfaceHigh
            ),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.label_score),
                        style = MaterialTheme.typography.labelSmall,
                        color = ArcadeCyan
                    )
                    if (state.hasBeatenHighScoreThisRun) {
                        Surface(
                            color = ArcadeGoldSoft,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.badge_new_record),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = ArcadeGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = formatScore(animatedScore),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(R.string.label_lines)}: ${state.linesCleared}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.currentStreak > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = ArcadeGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "x${state.currentStreak}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = ArcadeGold
                            )
                        }
                    }
                }
            }
        }

        // High Score Card
        Card(
            modifier = Modifier
                .weight(0.85f)
                .testTag("high_score_card"),
            colors = CardDefaults.cardColors(containerColor = SlateSurfaceElevated),
            border = BorderStroke(1.dp, ArcadeGold.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = ArcadeGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.label_high_score),
                        style = MaterialTheme.typography.labelSmall,
                        color = ArcadeGold
                    )
                }
                Text(
                    text = formatScore(animatedHigh),
                    style = MaterialTheme.typography.displaySmall,
                    color = ArcadeGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${stringResource(R.string.label_combo)}: x${maxOf(1, state.maxCombo)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HintBanner(hasSelectedPiece: Boolean) {
    Surface(
        color = if (hasSelectedPiece) ArcadeCyanSoft else SlateSurface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = stringResource(
                if (hasSelectedPiece) R.string.hint_piece_selected else R.string.hint_drag_or_tap
            ),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
            color = if (hasSelectedPiece) ArcadeCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PieceTrayRow(
    tray: List<BlockPiece?>,
    selectedIndex: Int?,
    draggedIndex: Int?,
    onSlotBoundsChanged: (Int, Rect) -> Unit,
    onSlotTapped: (Int) -> Unit,
    onSlotDragStart: (Int, Offset) -> Unit,
    onSlotDrag: (Int, Offset) -> Unit,
    onSlotDragEnd: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tray.forEachIndexed { index, piece ->
            val isSelected = selectedIndex == index && piece != null
            val isDragging = draggedIndex == index
            val scale by animateFloatAsState(
                targetValue = if (isSelected && !isDragging) 1.06f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "tray_scale_$index"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .scale(scale)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (isSelected) SlateSurfaceHigh else SlateSurfaceElevated
                    )
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) ArcadeCyan else SlateSurfaceHigh,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .onGloballyPositioned { coords ->
                        onSlotBoundsChanged(index, coords.boundsInRoot())
                    }
                    .then(
                        if (piece != null) {
                            Modifier
                                .clickable { onSlotTapped(index) }
                                .pointerInput(piece.id) {
                                    detectDragGestures(
                                        onDragStart = { startOffset ->
                                            onSlotDragStart(index, startOffset)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            onSlotDrag(index, dragAmount)
                                        },
                                        onDragEnd = {
                                            onSlotDragEnd()
                                        },
                                        onDragCancel = {
                                            onSlotDragEnd()
                                        }
                                    )
                                }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("tray_slot_$index"),
                contentAlignment = Alignment.Center
            ) {
                if (piece != null && !isDragging) {
                    val maxDim = maxOf(piece.rows, piece.cols)
                    val cellDp = when {
                        maxDim >= 5 -> 16.dp
                        maxDim == 4 -> 19.dp
                        maxDim == 3 -> 22.dp
                        else -> 25.dp
                    }
                    BlockPieceCanvas(
                        piece = piece,
                        cellSize = cellDp
                    )
                }
            }
        }
    }
}

@Composable
private fun GameOverDialog(
    score: Int,
    highScore: Int,
    linesCleared: Int,
    maxCombo: Int,
    isNewRecord: Boolean,
    onPlayAgain: () -> Unit,
    onViewScoreboard: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = SlateSurfaceElevated,
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(if (isNewRecord) ArcadeGoldSoft else ArcadeCyanSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isNewRecord) Icons.Rounded.AutoAwesome else Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = if (isNewRecord) ArcadeGold else ArcadeCyan,
                    modifier = Modifier.size(30.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.title_game_over),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(
                        if (isNewRecord) R.string.subtitle_game_over_new_record else R.string.subtitle_game_over
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    color = SlateSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.label_score),
                            style = MaterialTheme.typography.labelSmall,
                            color = ArcadeCyan
                        )
                        Text(
                            text = formatScore(score),
                            style = MaterialTheme.typography.displayLarge,
                            color = if (isNewRecord) ArcadeGold else MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatPill(
                                label = stringResource(R.string.label_high_score),
                                value = formatScore(highScore),
                                valueColor = ArcadeGold
                            )
                            StatPill(
                                label = stringResource(R.string.label_lines),
                                value = linesCleared.toString(),
                                valueColor = ArcadeEmerald
                            )
                            StatPill(
                                label = stringResource(R.string.label_combo),
                                value = "x${maxOf(1, maxCombo)}",
                                valueColor = ArcadeCyan
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onPlayAgain,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("game_over_play_again_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ArcadeCyan,
                    contentColor = Color(0xFF04222B)
                )
            ) {
                Text(
                    text = stringResource(R.string.action_play_again),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onViewScoreboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("game_over_scoreboard_button"),
                border = BorderStroke(1.dp, ArcadeGold.copy(alpha = 0.6f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = ArcadeGold,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_view_scoreboard),
                    color = ArcadeGold
                )
            }
        }
    )
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    valueColor: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            fontWeight = FontWeight.Bold
        )
    }
}

fun formatScore(value: Int): String =
    NumberFormat.getNumberInstance(Locale("id", "ID")).format(value)
