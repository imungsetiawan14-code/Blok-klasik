package com.example.game

import kotlin.random.Random

enum class BlockColor {
    AMBER,
    CYAN,
    CORAL,
    EMERALD,
    VIOLET,
    SKY,
    ROSE
}

data class CellOffset(
    val row: Int,
    val col: Int
)

data class BlockPiece(
    val id: String,
    val shapeKey: String,
    val cells: List<CellOffset>,
    val color: BlockColor
) {
    val rows: Int = (cells.maxOfOrNull { it.row } ?: 0) + 1
    val cols: Int = (cells.maxOfOrNull { it.col } ?: 0) + 1
    val cellCount: Int = cells.size
}

object BlockCatalog {

    private data class ShapeTemplate(
        val key: String,
        val weight: Int,
        val cells: List<CellOffset>,
        val preferredColors: List<BlockColor>
    )

    private fun coords(vararg pairs: Pair<Int, Int>): List<CellOffset> =
        pairs.map { CellOffset(it.first, it.second) }

    private val templates = listOf(
        // 1x1 Dot
        ShapeTemplate("dot_1", 10, coords(0 to 0), listOf(BlockColor.AMBER, BlockColor.CYAN)),

        // 1x2 & 2x1 Domino
        ShapeTemplate("bar_h2", 14, coords(0 to 0, 0 to 1), listOf(BlockColor.SKY, BlockColor.EMERALD)),
        ShapeTemplate("bar_v2", 14, coords(0 to 0, 1 to 0), listOf(BlockColor.SKY, BlockColor.CYAN)),

        // 1x3 & 3x1 Tromino
        ShapeTemplate("bar_h3", 14, coords(0 to 0, 0 to 1, 0 to 2), listOf(BlockColor.CYAN, BlockColor.AMBER)),
        ShapeTemplate("bar_v3", 14, coords(0 to 0, 1 to 0, 2 to 0), listOf(BlockColor.CYAN, BlockColor.VIOLET)),

        // Small 2x2 L-corners (3 cells)
        ShapeTemplate("corner_tl_3", 12, coords(0 to 0, 0 to 1, 1 to 0), listOf(BlockColor.EMERALD, BlockColor.CORAL)),
        ShapeTemplate("corner_tr_3", 12, coords(0 to 0, 0 to 1, 1 to 1), listOf(BlockColor.EMERALD, BlockColor.AMBER)),
        ShapeTemplate("corner_bl_3", 12, coords(0 to 0, 1 to 0, 1 to 1), listOf(BlockColor.CORAL, BlockColor.ROSE)),
        ShapeTemplate("corner_br_3", 12, coords(0 to 1, 1 to 0, 1 to 1), listOf(BlockColor.CORAL, BlockColor.SKY)),

        // 2x2 Square
        ShapeTemplate("square_2x2", 16, coords(0 to 0, 0 to 1, 1 to 0, 1 to 1), listOf(BlockColor.AMBER, BlockColor.EMERALD)),

        // 1x4 & 4x1 Bars
        ShapeTemplate("bar_h4", 10, coords(0 to 0, 0 to 1, 0 to 2, 0 to 3), listOf(BlockColor.CYAN, BlockColor.SKY)),
        ShapeTemplate("bar_v4", 10, coords(0 to 0, 1 to 0, 2 to 0, 3 to 0), listOf(BlockColor.CYAN, BlockColor.VIOLET)),

        // Classic T-shapes (4 cells)
        ShapeTemplate("t_down", 9, coords(0 to 0, 0 to 1, 0 to 2, 1 to 1), listOf(BlockColor.VIOLET, BlockColor.ROSE)),
        ShapeTemplate("t_up", 9, coords(0 to 1, 1 to 0, 1 to 1, 1 to 2), listOf(BlockColor.VIOLET, BlockColor.AMBER)),
        ShapeTemplate("t_right", 9, coords(0 to 0, 1 to 0, 2 to 0, 1 to 1), listOf(BlockColor.VIOLET, BlockColor.CYAN)),
        ShapeTemplate("t_left", 9, coords(0 to 1, 1 to 0, 1 to 1, 2 to 1), listOf(BlockColor.VIOLET, BlockColor.EMERALD)),

        // Classic L-shapes (4 cells)
        ShapeTemplate("l_1", 9, coords(0 to 0, 1 to 0, 2 to 0, 2 to 1), listOf(BlockColor.CORAL, BlockColor.AMBER)),
        ShapeTemplate("l_2", 9, coords(0 to 1, 1 to 1, 2 to 0, 2 to 1), listOf(BlockColor.CORAL, BlockColor.SKY)),
        ShapeTemplate("l_3", 9, coords(0 to 0, 0 to 1, 1 to 0, 2 to 0), listOf(BlockColor.SKY, BlockColor.ROSE)),
        ShapeTemplate("l_4", 9, coords(0 to 0, 0 to 1, 1 to 1, 2 to 1), listOf(BlockColor.SKY, BlockColor.EMERALD)),

        // S & Z shapes (4 cells)
        ShapeTemplate("s_h", 7, coords(0 to 1, 0 to 2, 1 to 0, 1 to 1), listOf(BlockColor.EMERALD, BlockColor.ROSE)),
        ShapeTemplate("z_h", 7, coords(0 to 0, 0 to 1, 1 to 1, 1 to 2), listOf(BlockColor.ROSE, BlockColor.CORAL)),

        // 1x5 & 5x1 Long Bars
        ShapeTemplate("bar_h5", 6, coords(0 to 0, 0 to 1, 0 to 2, 0 to 3, 0 to 4), listOf(BlockColor.ROSE, BlockColor.AMBER)),
        ShapeTemplate("bar_v5", 6, coords(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0), listOf(BlockColor.ROSE, BlockColor.CYAN)),

        // 3x3 Big Corner (5 cells)
        ShapeTemplate("big_corner_tl", 6, coords(0 to 0, 0 to 1, 0 to 2, 1 to 0, 2 to 0), listOf(BlockColor.AMBER, BlockColor.VIOLET)),
        ShapeTemplate("big_corner_br", 6, coords(0 to 2, 1 to 2, 2 to 0, 2 to 1, 2 to 2), listOf(BlockColor.SKY, BlockColor.CORAL)),

        // 3x3 Big Square (9 cells)
        ShapeTemplate(
            "square_3x3",
            5,
            coords(
                0 to 0, 0 to 1, 0 to 2,
                1 to 0, 1 to 1, 1 to 2,
                2 to 0, 2 to 1, 2 to 2
            ),
            listOf(BlockColor.VIOLET, BlockColor.AMBER)
        )
    )

    private val totalWeight = templates.sumOf { it.weight }
    private var pieceCounter = 0L

    fun findTemplateCells(shapeKey: String): List<CellOffset>? =
        templates.firstOrNull { it.key == shapeKey }?.cells

    fun createPiece(shapeKey: String, color: BlockColor, id: String? = null): BlockPiece? {
        val cells = findTemplateCells(shapeKey) ?: return null
        return BlockPiece(
            id = id ?: "piece_${++pieceCounter}_${shapeKey}",
            shapeKey = shapeKey,
            cells = cells,
            color = color
        )
    }

    fun generateTray(random: Random = Random.Default): List<BlockPiece> {
        val selected = mutableListOf<BlockPiece>()
        val usedKeys = mutableSetOf<String>()

        repeat(3) {
            var template = pickWeightedTemplate(random)
            var attempts = 0
            while (template.key in usedKeys && attempts < 8) {
                template = pickWeightedTemplate(random)
                attempts++
            }
            usedKeys.add(template.key)
            val color = template.preferredColors[random.nextInt(template.preferredColors.size)]
            selected.add(
                BlockPiece(
                    id = "piece_${++pieceCounter}_${template.key}",
                    shapeKey = template.key,
                    cells = template.cells,
                    color = color
                )
            )
        }
        return selected
    }

    private fun pickWeightedTemplate(random: Random): ShapeTemplate {
        var roll = random.nextInt(totalWeight)
        for (template in templates) {
            roll -= template.weight
            if (roll < 0) return template
        }
        return templates.first()
    }
}
