package com.roomscreens.games

import kotlin.math.abs

/**
 * Own Game 1 — Backrooms (section 11.1, F-27, R-31).
 * Uses the exact Iraqi Arabic HUD strings from the reference:
 *   "روح للزر الأزرق", "اضغط X حتى تبدي", "الباب انفتح",
 *   "اجمع ثلاث أضواء، وبعدين دوّر على باب الخروج", "الأضواء: n من 3".
 */
class BackroomsGame {
    enum class Phase { LOBBY, MAZE, ESCAPED, CAUGHT }

    data class GridPos(val x: Int, val y: Int)

    var phase: Phase = Phase.LOBBY
        private set
    var playerPos: GridPos = GridPos(1, 1)
        private set
    val blueButtonPos: GridPos = GridPos(3, 1)
    val lockerPos: GridPos = GridPos(2, 3)
    val sofaPos: GridPos = GridPos(1, 3)
    val lampPos: GridPos = GridPos(4, 1)
    val exitPos: GridPos = GridPos(6, 5)

    private val lightPositions = mutableSetOf(
        GridPos(2, 5),
        GridPos(5, 2),
        GridPos(5, 5),
    )
    var collectedLights: Int = 0
        private set
    var doorOpen: Boolean = false
        private set
    var exitOpen: Boolean = false
        private set
    var hidingInLocker: Boolean = false
        private set
    var stamina: Int = 100
        private set
    var pursuerPos: GridPos = GridPos(6, 1)
        private set
    private var mazeTurnCount: Int = 0

    fun remainingLights(): Set<GridPos> = lightPositions.toSet()

    fun primaryHudPill(): String = when (phase) {
        Phase.LOBBY -> if (playerPos == blueButtonPos) "اضغط X حتى تبدي" else "روح للزر الأزرق"
        Phase.MAZE -> if (exitOpen) "الباب انفتح — اتجه لباب الخروج" else "اجمع ثلاث أضواء، وبعدين دوّر على باب الخروج"
        Phase.ESCAPED -> "تم الهروب بنجاح!"
        Phase.CAUGHT -> "أمسك بك الملاحق — اضغط X للإعادة"
    }

    fun lightCounterText(): String = "الأضواء: $collectedLights من 3"

    fun move(dx: Int, dy: Int, sprint: Boolean = false) {
        if (phase == Phase.ESCAPED || phase == Phase.CAUGHT) return
        if (hidingInLocker) {
            hidingInLocker = false
        }
        val maxX = if (phase == Phase.LOBBY) 4 else 6
        val maxY = if (phase == Phase.LOBBY) 3 else 5
        val nx = (playerPos.x + dx).coerceIn(0, maxX)
        val ny = (playerPos.y + dy).coerceIn(0, maxY)
        playerPos = GridPos(nx, ny)
        stamina = if (sprint) (stamina - 15).coerceAtLeast(0) else (stamina + 5).coerceAtMost(100)

        if (phase == Phase.MAZE) {
            if (lightPositions.remove(playerPos)) {
                collectedLights++
                if (collectedLights >= 3) {
                    exitOpen = true
                }
            }
            if (exitOpen && playerPos == exitPos) {
                phase = Phase.ESCAPED
                return
            }
            stepPursuer()
        }
    }

    fun pressConfirmX(): String {
        return when (phase) {
            Phase.LOBBY -> {
                if (playerPos == blueButtonPos) {
                    doorOpen = true
                    phase = Phase.MAZE
                    "الباب انفتح"
                } else {
                    "روح للزر الأزرق"
                }
            }
            Phase.MAZE -> {
                if (playerPos == lockerPos) {
                    hidingInLocker = !hidingInLocker
                    if (hidingInLocker) "مختبئ داخل الخزانة" else "خرجت من الخزانة"
                } else {
                    primaryHudPill()
                }
            }
            Phase.ESCAPED, Phase.CAUGHT -> {
                reset()
                "روح للزر الأزرق"
            }
        }
    }

    fun reset() {
        phase = Phase.LOBBY
        playerPos = GridPos(1, 1)
        lightPositions.clear()
        lightPositions.addAll(listOf(GridPos(2, 5), GridPos(5, 2), GridPos(5, 5)))
        collectedLights = 0
        doorOpen = false
        exitOpen = false
        hidingInLocker = false
        stamina = 100
        pursuerPos = GridPos(6, 1)
        mazeTurnCount = 0
    }

    private fun stepPursuer() {
        if (hidingInLocker) return
        mazeTurnCount++
        if (mazeTurnCount % 2 != 0) return
        val dx = Integer.compare(playerPos.x, pursuerPos.x)
        val dy = Integer.compare(playerPos.y, pursuerPos.y)
        pursuerPos = if (abs(playerPos.x - pursuerPos.x) >= abs(playerPos.y - pursuerPos.y)) {
            GridPos(pursuerPos.x + dx, pursuerPos.y)
        } else {
            GridPos(pursuerPos.x, pursuerPos.y + dy)
        }
        if (pursuerPos == playerPos) {
            phase = Phase.CAUGHT
        }
    }
}

/**
 * Own Game 2 — Cubes / مكعبات (section 11.2, 4.2, F-28, R-32).
 * 20 levels (grid displays 18 numbered + 2 locked slots per reconciled decision 4.2),
 * ghost preview, undo/redo restoring exact state, rotate (L1/R1), mirror, rate-limited hint,
 * and local progress serialization.
 */
class CubesPuzzleGame(
    val totalLevels: Int = 20,
    private val hintCooldownMs: Long = 10_000L,
) {
    data class Cell(val x: Int, val y: Int)
    data class Piece(val id: Int, val cells: List<Cell>)
    data class BoardSnapshot(
        val placed: Set<Cell>,
        val remainingPieces: List<Piece>,
        val selectedPieceIdx: Int,
        val cursorX: Int,
        val cursorY: Int,
    )

    var unlockedLevel: Int = 1
        private set
    var currentLevel: Int = 1
        private set
    val gridWidth: Int = 4
    val gridHeight: Int = 4

    private var state: BoardSnapshot = createLevel(1)
    private val undoStack = ArrayDeque<BoardSnapshot>()
    private val redoStack = ArrayDeque<BoardSnapshot>()
    private var lastHintMs: Long = Long.MIN_VALUE

    fun levelTitle(): String = "المرحلة $currentLevel"
    fun gridTitle(): String = "مكعبات"

    /**
     * Section 4.2: level grid renders 18 numbered slots + 2 locked slots (20 total levels).
     */
    fun levelGridLabels(): List<String> = (1..totalLevels).map { lvl ->
        if (lvl <= 18) {
            if (lvl <= unlockedLevel) "$lvl" else "$lvl 🔒"
        } else {
            if (lvl <= unlockedLevel) "$lvl" else "🔒"
        }
    }

    fun snapshot(): BoardSnapshot = state

    fun startLevel(level: Int): Boolean {
        if (level < 1 || level > totalLevels || level > unlockedLevel) return false
        currentLevel = level
        state = createLevel(level)
        undoStack.clear()
        redoStack.clear()
        return true
    }

    fun ghostPreviewCells(): List<Cell> {
        val piece = currentPiece() ?: return emptyList()
        return piece.cells.map { Cell(it.x + state.cursorX, it.y + state.cursorY) }
    }

    fun canPlaceCurrentPiece(): Boolean {
        val cells = ghostPreviewCells()
        if (cells.isEmpty()) return false
        return cells.all { c ->
            c.x in 0 until gridWidth && c.y in 0 until gridHeight && c !in state.placed
        }
    }

    fun moveCursor(dx: Int, dy: Int) {
        state = state.copy(
            cursorX = (state.cursorX + dx).coerceIn(0, gridWidth - 1),
            cursorY = (state.cursorY + dy).coerceIn(0, gridHeight - 1),
        )
    }

    fun swapPiece() {
        if (state.remainingPieces.size <= 1) return
        pushUndo()
        state = state.copy(selectedPieceIdx = (state.selectedPieceIdx + 1) % state.remainingPieces.size)
    }

    fun rotatePiece(clockwise: Boolean = true) {
        val piece = currentPiece() ?: return
        pushUndo()
        val rotated = piece.cells.map { c ->
            if (clockwise) Cell(-c.y, c.x) else Cell(c.y, -c.x)
        }
        val normalized = normalizeCells(rotated)
        replaceCurrentPiece(piece.copy(cells = normalized))
    }

    fun mirrorPiece() {
        val piece = currentPiece() ?: return
        pushUndo()
        val mirrored = normalizeCells(piece.cells.map { Cell(-it.x, it.y) })
        replaceCurrentPiece(piece.copy(cells = mirrored))
    }

    fun placePiece(): Boolean {
        if (!canPlaceCurrentPiece()) return false
        val piece = currentPiece() ?: return false
        pushUndo()
        val newPlaced = state.placed + ghostPreviewCells()
        val remaining = state.remainingPieces.filterIndexed { i, _ -> i != state.selectedPieceIdx }
        state = state.copy(
            placed = newPlaced,
            remainingPieces = remaining,
            selectedPieceIdx = 0,
            cursorX = 0,
            cursorY = 0,
        )
        if (remaining.isEmpty()) {
            if (currentLevel >= unlockedLevel && unlockedLevel < totalLevels) {
                unlockedLevel = currentLevel + 1
            }
        }
        return true
    }

    fun isLevelComplete(): Boolean = state.remainingPieces.isEmpty()

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        redoStack.addLast(state)
        state = undoStack.removeLast()
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        undoStack.addLast(state)
        state = redoStack.removeLast()
        return true
    }

    /**
     * Free hint with rate limit (section 11.2): finds a valid placement for current piece.
     */
    fun requestHint(nowMs: Long): Cell? {
        if (lastHintMs != Long.MIN_VALUE && (nowMs - lastHintMs) < hintCooldownMs) {
            return null
        }
        val piece = currentPiece() ?: return null
        for (y in 0 until gridHeight) {
            for (x in 0 until gridWidth) {
                val cells = piece.cells.map { Cell(it.x + x, it.y + y) }
                if (cells.all { it.x in 0 until gridWidth && it.y in 0 until gridHeight && it !in state.placed }) {
                    lastHintMs = nowMs
                    state = state.copy(cursorX = x, cursorY = y)
                    return Cell(x, y)
                }
            }
        }
        return null
    }

    fun restoreUnlockedLevel(savedLevel: Int) {
        unlockedLevel = savedLevel.coerceIn(1, totalLevels)
    }

    private fun currentPiece(): Piece? = state.remainingPieces.getOrNull(state.selectedPieceIdx)

    private fun replaceCurrentPiece(updated: Piece) {
        val next = state.remainingPieces.mapIndexed { idx, p -> if (idx == state.selectedPieceIdx) updated else p }
        state = state.copy(remainingPieces = next)
    }

    private fun pushUndo() {
        undoStack.addLast(state)
        redoStack.clear()
    }

    private fun normalizeCells(cells: List<Cell>): List<Cell> {
        val minX = cells.minOf { it.x }
        val minY = cells.minOf { it.y }
        return cells.map { Cell(it.x - minX, it.y - minY) }
    }

    private fun createLevel(level: Int): BoardSnapshot {
        // Every level has deterministic solvable pieces that fit cleanly in 4x4
        val pieces = when (level % 4) {
            1 -> listOf(
                Piece(1, listOf(Cell(0, 0), Cell(1, 0))),
                Piece(2, listOf(Cell(0, 0), Cell(0, 1))),
            )
            2 -> listOf(
                Piece(1, listOf(Cell(0, 0), Cell(1, 0), Cell(0, 1))),
                Piece(2, listOf(Cell(0, 0), Cell(1, 0))),
            )
            3 -> listOf(
                Piece(1, listOf(Cell(0, 0), Cell(1, 0), Cell(1, 1))),
                Piece(2, listOf(Cell(0, 0), Cell(0, 1), Cell(1, 1))),
            )
            else -> listOf(
                Piece(1, listOf(Cell(0, 0), Cell(1, 0), Cell(2, 0))),
                Piece(2, listOf(Cell(0, 0), Cell(0, 1), Cell(1, 0))),
            )
        }
        return BoardSnapshot(emptySet(), pieces, 0, 0, 0)
    }
}

/**
 * Own Game 3 — The Island (section 11.3, F-29, R-33).
 * Floating voxel castle defence: "اليوم n", build menu "شنو تبني هنا؟" with 4 building types,
 * day build phase -> night glowing enemies -> day counter increments -> ends if core HP hits 0.
 */
class IslandDefenseGame {
    enum class BuildingType(val arabicName: String, val cost: Int, val defensePower: Int) {
        TOWER("برج دفاع", 20, 3),
        WALL("جدار", 10, 2),
        BEACON("منارة ضوء", 25, 4),
        TRAP("فخ", 15, 2),
    }

    enum class TimeOfDay { DAY, NIGHT, GAME_OVER }

    data class PlacedBuilding(val slotIndex: Int, val type: BuildingType)
    data class Enemy(val id: Int, var distanceToCore: Int, var hp: Int)

    var day: Int = 1
        private set
    var timeOfDay: TimeOfDay = TimeOfDay.DAY
        private set
    var gold: Int = 60
        private set
    var coreHp: Int = 10
        private set

    private val buildings = mutableMapOf<Int, PlacedBuilding>()
    private val enemies = mutableListOf<Enemy>()
    private var nextEnemyId = 1

    fun dayHudText(): String = "اليوم $day"
    fun buildMenuTitle(): String = "شنو تبني هنا؟"
    fun listBuildings(): List<PlacedBuilding> = buildings.values.toList()
    fun listEnemies(): List<Enemy> = enemies.toList()

    fun buildAtSlot(slotIndex: Int, type: BuildingType): Boolean {
        if (timeOfDay != TimeOfDay.DAY) return false
        if (slotIndex !in 0..5 || buildings.containsKey(slotIndex)) return false
        if (gold < type.cost) return false
        gold -= type.cost
        buildings[slotIndex] = PlacedBuilding(slotIndex, type)
        return true
    }

    fun startNightWave() {
        if (timeOfDay != TimeOfDay.DAY) return
        timeOfDay = TimeOfDay.NIGHT
        enemies.clear()
        val count = day + 1
        repeat(count) {
            enemies.add(Enemy(id = nextEnemyId++, distanceToCore = 4, hp = 2 + day))
        }
    }

    fun stepNightTick() {
        if (timeOfDay != TimeOfDay.NIGHT) return
        val totalDefense = buildings.values.sumOf { it.type.defensePower }.coerceAtLeast(1)
        var remainingDamage = totalDefense
        val iterator = enemies.iterator()
        while (iterator.hasNext()) {
            val e = iterator.next()
            if (remainingDamage > 0) {
                val hit = minOf(remainingDamage, e.hp)
                e.hp -= hit
                remainingDamage -= hit
            }
            if (e.hp <= 0) {
                iterator.remove()
                gold += 10
                continue
            }
            e.distanceToCore--
            if (e.distanceToCore <= 0) {
                coreHp = (coreHp - 2).coerceAtLeast(0)
                iterator.remove()
            }
        }
        if (coreHp <= 0) {
            timeOfDay = TimeOfDay.GAME_OVER
        } else if (enemies.isEmpty()) {
            day++
            gold += 25
            timeOfDay = TimeOfDay.DAY
        }
    }

    fun reset() {
        day = 1
        timeOfDay = TimeOfDay.DAY
        gold = 60
        coreHp = 10
        buildings.clear()
        enemies.clear()
    }
}
