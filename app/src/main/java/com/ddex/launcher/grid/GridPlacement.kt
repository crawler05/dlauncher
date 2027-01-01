package com.ddex.launcher.grid

import com.ddex.launcher.data.ItemInfo

object GridPlacement {
    private data class Cell(val page: Int, val x: Int, val y: Int)

    fun findFirstFreeCell(
        items: List<ItemInfo>,
        page: Int,
        columns: Int,
        rows: Int,
        spanX: Int = 1,
        spanY: Int = 1,
        ignoreItemId: Long? = null
    ): Pair<Int, Int>? {
        val cols = columns.coerceAtLeast(1)
        val rowCount = rows.coerceAtLeast(1)
        val width = spanX.coerceIn(1, cols)
        val height = spanY.coerceIn(1, rowCount)
        val occupied = items.filter { it.page == page && it.id != ignoreItemId }
            .flatMap { cells(it.page, it.cellX, it.cellY, it.spanX, it.spanY) }
            .toSet()
        for (y in 0..rowCount - height) {
            for (x in 0..cols - width) {
                if (cells(page, x, y, width, height).none { it in occupied }) return x to y
            }
        }
        return null
    }

    fun isCellFree(
        items: List<ItemInfo>,
        page: Int,
        x: Int,
        y: Int,
        columns: Int,
        rows: Int,
        spanX: Int = 1,
        spanY: Int = 1,
        ignoreItemId: Long? = null
    ): Boolean {
        val cols = columns.coerceAtLeast(1)
        val rowCount = rows.coerceAtLeast(1)
        val width = spanX.coerceIn(1, cols)
        val height = spanY.coerceIn(1, rowCount)
        if (x !in 0..cols - width || y !in 0..rowCount - height) return false
        val occupied = items.filter { it.page == page && it.id != ignoreItemId }
            .flatMap { cells(it.page, it.cellX, it.cellY, it.spanX, it.spanY) }
            .toSet()
        return cells(page, x, y, width, height).none { it in occupied }
    }

    fun moveItem(
        items: List<ItemInfo>,
        itemId: Long,
        page: Int,
        x: Int,
        y: Int,
        columns: Int,
        rows: Int
    ): List<ItemInfo>? {
        val item = items.firstOrNull { it.id == itemId } ?: return null
        val cols = columns.coerceAtLeast(1)
        val rowCount = rows.coerceAtLeast(1)
        val spanX = item.spanX.coerceIn(1, cols)
        val spanY = item.spanY.coerceIn(1, rowCount)
        if (x !in 0..cols - spanX || y !in 0..rowCount - spanY) return null
        val occupied = items.filter { it.page == page && it.id != itemId }
            .flatMap { cells(it.page, it.cellX, it.cellY, it.spanX, it.spanY) }
            .toSet()
        if (cells(page, x, y, spanX, spanY).any { it in occupied }) return null
        return items.map { current ->
            if (current.id == itemId) current.withGrid(page, x, y, spanX, spanY) else current
        }
    }

    fun normalize(
        items: List<ItemInfo>,
        columns: Int,
        rows: Int,
        existingPages: List<Int> = emptyList()
    ): List<ItemInfo> {
        val cols = columns.coerceAtLeast(1)
        val rowCount = rows.coerceAtLeast(1)
        val occupied = mutableSetOf<Cell>()
        val result = MutableList<ItemInfo?>(items.size) { null }
        val deferred = mutableListOf<Pair<Int, ItemInfo>>()
        val usedPages = (items.map { it.page.coerceAtLeast(0) } +
                existingPages.map { it.coerceAtLeast(0) }).distinct()

        items.forEachIndexed { index, item ->
            val page = item.page.coerceAtLeast(0)
            val spanX = item.spanX.coerceIn(1, cols)
            val spanY = item.spanY.coerceIn(1, rowCount)
            val desiredX = item.cellX.coerceIn(0, cols - spanX)
            val desiredY = item.cellY.coerceIn(0, rowCount - spanY)
            val placement = findFreeCell(
                page,
                desiredX,
                desiredY,
                spanX,
                spanY,
                cols,
                rowCount,
                occupied
            )
            if (placement == null) {
                deferred += index to item
            } else {
                occupied += cells(page, placement.first, placement.second, spanX, spanY)
                result[index] = item.withGrid(page, placement.first, placement.second, spanX, spanY)
            }
        }

        val preferredPages = existingPages.map { it.coerceAtLeast(0) }.distinct()
            .ifEmpty { usedPages }
        var nextOverflowPage = (usedPages.maxOrNull() ?: -1) + 1
        deferred.forEach { (index, item) ->
            val spanX = item.spanX.coerceIn(1, cols)
            val spanY = item.spanY.coerceIn(1, rowCount)
            val desiredX = item.cellX.coerceIn(0, cols - spanX)
            val desiredY = item.cellY.coerceIn(0, rowCount - spanY)
            val candidates = mutableListOf<Int>()
            val originalIndex = preferredPages.indexOf(item.page.coerceAtLeast(0))
            if (originalIndex >= 0) {
                for (offset in 1..preferredPages.size) {
                    candidates += preferredPages[(originalIndex + offset) % preferredPages.size]
                }
            } else {
                candidates += preferredPages
            }
            candidates += usedPages
            var targetPage = item.page.coerceAtLeast(0)
            var placement: Pair<Int, Int>? = null
            for (page in candidates.distinct()) {
                val candidate = findFreeCell(
                    page,
                    desiredX,
                    desiredY,
                    spanX,
                    spanY,
                    cols,
                    rowCount,
                    occupied
                )
                if (candidate != null) {
                    targetPage = page
                    placement = candidate
                    break
                }
            }
            if (placement == null) {
                targetPage = nextOverflowPage++
                placement = findFreeCell(
                    targetPage,
                    0,
                    0,
                    spanX,
                    spanY,
                    cols,
                    rowCount,
                    occupied
                ) ?: (0 to 0)
            }
            val resolvedPlacement = placement ?: (0 to 0)
            occupied += cells(targetPage, resolvedPlacement.first, resolvedPlacement.second, spanX, spanY)
            result[index] = item.withGrid(
                targetPage,
                resolvedPlacement.first,
                resolvedPlacement.second,
                spanX,
                spanY
            )
        }
        return result.filterNotNull()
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

    private fun ItemInfo.withGrid(
        page: Int,
        x: Int,
        y: Int,
        spanX: Int,
        spanY: Int
    ): ItemInfo = when (this) {
        is ItemInfo.Shortcut -> copy(page = page, cellX = x, cellY = y, spanX = spanX, spanY = spanY)
        is ItemInfo.Folder -> copy(page = page, cellX = x, cellY = y, spanX = spanX, spanY = spanY)
        is ItemInfo.Widget -> copy(page = page, cellX = x, cellY = y, spanX = spanX, spanY = spanY)
    }
}
