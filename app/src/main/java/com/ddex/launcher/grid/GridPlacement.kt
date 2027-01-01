package com.ddex.launcher.grid

import com.ddex.launcher.data.ItemInfo

object GridPlacement {
    private data class Cell(val page: Int, val x: Int, val y: Int)

    fun normalize(items: List<ItemInfo>, columns: Int, rows: Int): List<ItemInfo> {
        val cols = columns.coerceAtLeast(1)
        val rowCount = rows.coerceAtLeast(1)
        val occupied = mutableSetOf<Cell>()
        val result = mutableListOf<ItemInfo>()

        items.forEach { item ->
            val spanX = item.spanX.coerceIn(1, cols)
            val spanY = item.spanY.coerceIn(1, rowCount)
            val desiredX = item.cellX.coerceIn(0, cols - spanX)
            val desiredY = item.cellY.coerceIn(0, rowCount - spanY)
            val placement = findFreeCell(
                item.page,
                desiredX,
                desiredY,
                spanX,
                spanY,
                cols,
                rowCount,
                occupied
            ) ?: return@forEach

            occupied += cells(item.page, placement.first, placement.second, spanX, spanY)
            result += item.withGrid(placement.first, placement.second, spanX, spanY)
        }
        return result
    }

    private fun findFreeCell(
        page: Int,
        desiredX: Int,
        desiredY: Int,
        spanX: Int,
        spanY: Int,
        columns: Int,
        rows: Int,
        occupied: Set<Cell>
    ): Pair<Int, Int>? {
        if (isFree(page, desiredX, desiredY, spanX, spanY, occupied)) {
            return desiredX to desiredY
        }
        for (y in 0..rows - spanY) {
            for (x in 0..columns - spanX) {
                if (isFree(page, x, y, spanX, spanY, occupied)) {
                    return x to y
                }
            }
        }
        return null
    }

    private fun isFree(
        page: Int,
        x: Int,
        y: Int,
        spanX: Int,
        spanY: Int,
        occupied: Set<Cell>
    ): Boolean = cells(page, x, y, spanX, spanY).none { it in occupied }

    private fun cells(page: Int, x: Int, y: Int, spanX: Int, spanY: Int): List<Cell> {
        val result = mutableListOf<Cell>()
        for (row in y until y + spanY) {
            for (column in x until x + spanX) {
                result += Cell(page, column, row)
            }
        }
        return result
    }

    private fun ItemInfo.withGrid(x: Int, y: Int, spanX: Int, spanY: Int): ItemInfo = when (this) {
        is ItemInfo.Shortcut -> copy(cellX = x, cellY = y, spanX = spanX, spanY = spanY)
        is ItemInfo.Folder -> copy(cellX = x, cellY = y, spanX = spanX, spanY = spanY)
        is ItemInfo.Widget -> copy(cellX = x, cellY = y, spanX = spanX, spanY = spanY)
    }
}
