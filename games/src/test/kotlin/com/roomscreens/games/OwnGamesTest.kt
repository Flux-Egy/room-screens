package com.roomscreens.games

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnGamesTest {

    @Test
    fun backroomsCollectsThreeLightsAndOpensExit() {
        val g = BackroomsGame()
        assertEquals("روح للزر الأزرق", g.primaryHudPill())
        g.move(2, 0) // reach blue button (3,1)
        assertEquals("اضغط X حتى تبدي", g.primaryHudPill())
        assertEquals("الباب انفتح", g.pressConfirmX())
        assertEquals(BackroomsGame.Phase.MAZE, g.phase)
        assertEquals("الأضواء: 0 من 3", g.lightCounterText())

        // Hide in locker test
        g.move(-1, 2) // (2,3) locker
        g.pressConfirmX()
        assertTrue(g.hidingInLocker)

        // Collect all 3 lights directly by moving onto each light
        for (target in g.remainingLights().toList()) {
            g.move(target.x - g.playerPos.x, target.y - g.playerPos.y)
        }
        assertEquals(3, g.collectedLights)
        assertEquals("الأضواء: 3 من 3", g.lightCounterText())
        assertTrue(g.exitOpen)

        g.move(g.exitPos.x - g.playerPos.x, g.exitPos.y - g.playerPos.y)
        assertEquals(BackroomsGame.Phase.ESCAPED, g.phase)
    }

    @Test
    fun cubesHas20LevelsUnlocksNextAndRestoresUndoRedoExactState() {
        val cubes = CubesPuzzleGame()
        assertEquals(20, cubes.levelGridLabels().size)
        assertEquals("مكعبات", cubes.gridTitle())
        assertEquals("المرحلة 1", cubes.levelTitle())

        val beforeRotate = cubes.snapshot()
        cubes.rotatePiece(clockwise = true)
        assertTrue(cubes.undo())
        assertEquals(beforeRotate, cubes.snapshot())
        assertTrue(cubes.redo())

        // Reset to level 1 and solve using hint + place
        cubes.startLevel(1)
        assertNotNull(cubes.requestHint(10_000L))
        // Hint rate-limited within 10s
        assertNull(cubes.requestHint(12_000L))
        assertTrue(cubes.placePiece())

        assertNotNull(cubes.requestHint(25_000L))
        assertTrue(cubes.placePiece())
        assertTrue(cubes.isLevelComplete())
        assertEquals(2, cubes.unlockedLevel)
        assertTrue(cubes.startLevel(2))
        assertFalse(cubes.startLevel(5))
    }

    @Test
    fun islandRunsThreeDayNightCyclesWithBuildMenu() {
        val island = IslandDefenseGame()
        assertEquals("اليوم 1", island.dayHudText())
        assertEquals("شنو تبني هنا؟", island.buildMenuTitle())
        assertEquals(4, IslandDefenseGame.BuildingType.entries.size)

        repeat(3) { cycle ->
            assertEquals(cycle + 1, island.day)
            island.buildAtSlot(cycle, IslandDefenseGame.BuildingType.TOWER)
            island.startNightWave()
            assertEquals(IslandDefenseGame.TimeOfDay.NIGHT, island.timeOfDay)
            var guard = 0
            while (island.timeOfDay == IslandDefenseGame.TimeOfDay.NIGHT && guard++ < 20) {
                island.stepNightTick()
            }
            assertEquals(IslandDefenseGame.TimeOfDay.DAY, island.timeOfDay)
        }
        assertEquals(4, island.day)
    }
}
