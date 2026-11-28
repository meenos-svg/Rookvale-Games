package com.example

import com.example.game.engine.GameEngine
import com.example.game.model.ExperienceChart
import com.example.game.model.GameWorldState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperienceChartTest {

    @Test
    fun chartMatchesTheClassicCurve() {
        assertEquals(0L, ExperienceChart.totalXpForLevel(1))
        assertEquals(100L, ExperienceChart.totalXpForLevel(2))
        assertEquals(9_300L, ExperienceChart.totalXpForLevel(10))
        assertEquals(98_800L, ExperienceChart.totalXpForLevel(20))
        assertEquals(1_847_300L, ExperienceChart.totalXpForLevel(50))
        assertEquals(6_489_800L, ExperienceChart.totalXpForLevel(75))
        // From Lv 3 on, every level costs more than the one before
        (3..100).forEach { assertTrue(ExperienceChart.xpToAdvanceFrom(it) > ExperienceChart.xpToAdvanceFrom(it - 1)) }
        assertEquals(20, ExperienceChart.levelForXp(98_800L))
        assertEquals(19, ExperienceChart.levelForXp(98_799L))
        assertEquals(GameWorldState().xpForLevel(33), ExperienceChart.totalXpForLevel(33))
    }

    @Test
    fun levellingTakesManyKillsNotAHandful() {
        // A same-level kill late in the game gives a few thousand XP; levels now take dozens of them
        assertTrue(ExperienceChart.xpToAdvanceFrom(20) / 600 >= 25)
        assertTrue(ExperienceChart.xpToAdvanceFrom(50) / 2_300 >= 45)
    }

    @Test
    fun existingHeroesKeepTheirLevelAfterTheChartChange() {
        val oldHero = GameEngine.createNewWorld("Veteran").copy(level = 40, xp = 80_000L) // xp from the old, much smaller chart
        val reloaded = GameEngine.fromSaveData(GameEngine.toSaveData(oldHero))
        assertEquals(40, reloaded.level)
        assertEquals(ExperienceChart.totalXpForLevel(40), reloaded.xp)
        assertEquals(0f, reloaded.levelProgressFraction(), 0.0001f)
    }
}
