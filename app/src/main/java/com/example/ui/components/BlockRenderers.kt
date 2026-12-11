package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.game.BlockColor
import com.example.game.BlockGameEngine
import com.example.game.BlockPiece
import com.example.game.CellOffset
import com.example.game.ClearPreview
import com.example.ui.theme.ArcadeCoral
import com.example.ui.theme.ArcadeCyan
import com.example.ui.theme.ArcadeGold
import com.example.ui.theme.BoardFrameColor
import com.example.ui.theme.BoardGridEmpty
import com.example.ui.theme.BoardGridLine
import com.example.ui.theme.JewelAmber
import com.example.ui.theme.JewelCoral
import com.example.ui.theme.JewelCyan
import com.example.ui.theme.JewelEmerald
import com.example.ui.theme.JewelOrange
import com.example.ui.theme.JewelPalette
import com.example.ui.theme.JewelSky
import com.example.ui.theme.JewelViolet

fun BlockColor.toJewelPalette(): JewelPalette = when (this) {
    BlockColor.AMBER -> JewelAmber
    BlockColor.CYAN -> JewelCyan
    BlockColor.CORAL -> JewelCoral
    BlockColor.EMERALD -> JewelEmerald
    BlockColor.VIOLET -> JewelViolet
    BlockColor.SKY -> JewelSky
    BlockColor.ROSE -> JewelOrange
}

private fun DrawScope.drawBeveledBlockCell(
    topLeft: Offset,
    cellSize: Float,
    palette: JewelPalette,
    alpha: Float = 1f,
    scale: Float = 1f,
    highlightGoldBorder: Boolean = false
) {
    val gap = cellSize * 0.06f
    val rawSize = (cellSize - gap * 2f) * scale
    val offsetAdjust = (cellSize - rawSize) / 2f
    val cellTopLeft = Offset(topLeft.x + offsetAdjust, topLeft.y + offsetAdjust)
    val rectSize = Size(rawSize, rawSize)
    val corner = CornerRadius(rawSize * 0.22f, rawSize * 0.22f)

    // Base body gradient
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                palette.highlight.copy(alpha = alpha),
                palette.base.copy(alpha = alpha),
                palette.shadow.copy(alpha = alpha)
            ),
            start = cellTopLeft,
            end = Offset(cellTopLeft.x + rawSize, cellTopLeft.y + rawSize)
        ),
        topLeft = cellTopLeft,
        size = rectSize,
        cornerRadius = corner
    )

    // Inner specular bevel highlight
    val inset = rawSize * 0.14f
    val innerSize = Size(rawSize - inset * 2f, rawSize - inset * 2f)
    if (innerSize.width > 2f) {
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.28f * alpha),
                    Color.Transparent
                )
            ),
            topLeft = Offset(cellTopLeft.x + inset, cellTopLeft.y + inset),
            size = innerSize,
            cornerRadius = CornerRadius(rawSize * 0.14f, rawSize * 0.14f)
        )
    }

    // Crisp rim stroke
    drawRoundRect(
        color = if (highlightGoldBorder) ArcadeGold.copy(alpha = alpha) else palette.highlight.copy(alpha = 0.45f * alpha),
        topLeft = cellTopLeft,
        size = rectSize,
        cornerRadius = corner,
        style = Stroke(width = if (highlightGoldBorder) (cellSize * 0.08f) else (cellSize * 0.03f))
    )
}

@Composable
fun GameBoardGrid(
    board: List<List<BlockColor?>>,
    activePiece: BlockPiece?,
    hoverAnchor: CellOffset?,
    canPlaceAtHover: Boolean,
    previewClear: ClearPreview,
    clearingCells: Set<CellOffset>,
    onBoardBoundsChanged: (Rect, Float) -> Unit,
    onCellTapped: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val clearAnimProgress by animateFloatAsState(
        targetValue = if (clearingCells.isNotEmpty()) 0.25f else 1f,
        animationSpec = if (clearingCells.isNotEmpty()) tween(180) else spring(stiffness = Spring.StiffnessMedium),
        label = "clear_anim"
    )

    val hoverCells: Set<CellOffset> = if (activePiece != null && hoverAnchor != null) {
        activePiece.cells.map { CellOffset(hoverAnchor.row + it.row, hoverAnchor.col + it.col) }.toSet()
    } else {
        emptySet()
    }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(BoardFrameColor)
            .border(1.5.dp, BoardGridLine, RoundedCornerShape(20.dp))
            .padding(8.dp)
            .testTag("game_board_grid"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInRoot()
                    val cellPx = bounds.width / BlockGameEngine.BOARD_SIZE
                    onBoardBoundsChanged(bounds, cellPx)
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val cellPx = size.width / BlockGameEngine.BOARD_SIZE.toFloat()
                        val col = (offset.x / cellPx).toInt().coerceIn(0, BlockGameEngine.BOARD_SIZE - 1)
                        val row = (offset.y / cellPx).toInt().coerceIn(0, BlockGameEngine.BOARD_SIZE - 1)
                        onCellTapped(row, col)
                    }
                }
        ) {
            val cellSize = size.width / BlockGameEngine.BOARD_SIZE.toFloat()
            val slotGap = cellSize * 0.06f
            val slotCorner = CornerRadius(cellSize * 0.18f, cellSize * 0.18f)

            for (r in 0 until BlockGameEngine.BOARD_SIZE) {
                for (c in 0 until BlockGameEngine.BOARD_SIZE) {
                    val topLeft = Offset(c * cellSize, r * cellSize)
                    val cellCoord = CellOffset(r, c)
                    val isPendingClearLine = r in previewClear.rows || c in previewClear.cols

                    // Empty recessed grid cell background
                    drawRoundRect(
                        color = if (isPendingClearLine) ArcadeGold.copy(alpha = 0.16f) else BoardGridEmpty,
                        topLeft = Offset(topLeft.x + slotGap, topLeft.y + slotGap),
                        size = Size(cellSize - slotGap * 2f, cellSize - slotGap * 2f),
                        cornerRadius = slotCorner
                    )

                    drawRoundRect(
                        color = if (isPendingClearLine) ArcadeGold.copy(alpha = 0.5f) else BoardGridLine.copy(alpha = 0.55f),
                        topLeft = Offset(topLeft.x + slotGap, topLeft.y + slotGap),
                        size = Size(cellSize - slotGap * 2f, cellSize - slotGap * 2f),
                        cornerRadius = slotCorner,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Placed block
                    val placedColor = board[r][c]
                    if (placedColor != null) {
                        val isClearing = cellCoord in clearingCells
                        drawBeveledBlockCell(
                            topLeft = topLeft,
                            cellSize = cellSize,
                            palette = placedColor.toJewelPalette(),
                            alpha = if (isClearing) clearAnimProgress else 1f,
                            scale = if (isClearing) (0.35f + 0.65f * clearAnimProgress) else 1f,
                            highlightGoldBorder = isPendingClearLine || isClearing
                        )
                    }

                    // Drag hover ghost preview
                    if (cellCoord in hoverCells && activePiece != null) {
                        if (canPlaceAtHover) {
                            drawBeveledBlockCell(
                                topLeft = topLeft,
                                cellSize = cellSize,
                                palette = activePiece.color.toJewelPalette(),
                                alpha = 0.55f,
                                scale = 0.94f,
                                highlightGoldBorder = isPendingClearLine
                            )
                        } else {
                            drawRoundRect(
                                color = ArcadeCoral.copy(alpha = 0.42f),
                                topLeft = Offset(topLeft.x + slotGap, topLeft.y + slotGap),
                                size = Size(cellSize - slotGap * 2f, cellSize - slotGap * 2f),
                                cornerRadius = slotCorner
                            )
                            drawRoundRect(
                                color = ArcadeCoral,
                                topLeft = Offset(topLeft.x + slotGap, topLeft.y + slotGap),
                                size = Size(cellSize - slotGap * 2f, cellSize - slotGap * 2f),
                                cornerRadius = slotCorner,
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BlockPieceCanvas(
    piece: BlockPiece,
    cellSize: Dp,
    alpha: Float = 1f,
    modifier: Modifier = Modifier
) {
    val width = cellSize * piece.cols
    val height = cellSize * piece.rows
    val palette = piece.color.toJewelPalette()

    Canvas(
        modifier = modifier.size(width = width, height = height)
    ) {
        val cellPx = cellSize.toPx()
        for (cell in piece.cells) {
            drawBeveledBlockCell(
                topLeft = Offset(cell.col * cellPx, cell.row * cellPx),
                cellSize = cellPx,
                palette = palette,
                alpha = alpha
            )
        }
    }
}
