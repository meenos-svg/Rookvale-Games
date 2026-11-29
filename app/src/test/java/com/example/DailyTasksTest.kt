package com.example

import com.example.game.engine.DailyKind
import com.example.game.engine.DailyTasks
import com.example.game.engine.GameEngine
import com.example.game.engine.TownCrier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyTasksTest {
    private val day = 20_000L
    private val now = day * TownCrier.DAY_MS + 1_000L

    @Test
    fun threeTasksEachDayAndTheyRotate() {
        val tasks = DailyTasks.tasksFor(day)
        assertEquals(3, tasks.size)
        assertEquals(DailyKind.KILL_NEAR_LEVEL, tasks[0].kind)
        assertEquals(DailyKind.KILL_FEATURED, tasks[1].kind)
        val sideKinds = (0L until 40L).map { DailyTasks.tasksFor(day + it)[2].kind }.toSet()
        assertTrue("side task should rotate", sideKinds.size >= 3)
    }

    @Test
    fun killsCountOnlyNearYourLevelAndResetNextDay() {
        var s = GameEngine.createNewWorld("Daily").copy(level = 40)
        val goal = DailyTasks.tasksFor(day)[0].goal
        repeat(5) { s = DailyTasks.onKill(s, 20, false, false, now) } // far too low: no credit
        assertEquals(0, DailyTasks.progress(s, DailyTasks.tasksFor(day)[0], now))
        repeat(goal + 5) { s = DailyTasks.onKill(s, 38, false, false, now) }
        val t0 = DailyTasks.tasksFor(day)[0]
        assertEquals(goal, DailyTasks.progress(s, t0, now))
        // Claim pays once
        val gold = s.gold
        s = DailyTasks.claim(s, 0, 0L, now)
        assertEquals(gold + DailyTasks.goldFor(40), s.gold)
        assertTrue(DailyTasks.isClaimed(s, t0, now))
        val again = DailyTasks.claim(s, 0, 0L, now)
        assertEquals(s.gold, again.gold)
        // Tomorrow it's a fresh list
        val tomorrow = now + TownCrier.DAY_MS
        assertEquals(0, DailyTasks.progress(s, DailyTasks.tasksFor(day + 1)[0], tomorrow))
        assertFalse(DailyTasks.isClaimed(s, DailyTasks.tasksFor(day + 1)[0], tomorrow))
    }

    @Test
    fun finishingAllThreePaysABonus() {
        var s = GameEngine.createNewWorld("Daily").copy(level = 30)
        val tasks = DailyTasks.tasksFor(day)
        repeat(60) { s = DailyTasks.onKill(s, 30, true, true, now) }
        val side = tasks[2]
        repeat(side.goal) {
            s = when (side.kind) {
                DailyKind.FISH -> DailyTasks.onFishCaught(s, now)
                DailyKind.MINE -> DailyTasks.onMined(s, now)
                DailyKind.CONTRACT -> DailyTasks.onContractDone(s, now)
                else -> s
            }
        }
        val gold0 = s.gold
        for (i in 0..2) s = DailyTasks.claim(s, i, 0L, now)
        assertEquals(gold0 + 3 * DailyTasks.goldFor(30) + 2 * DailyTasks.goldFor(30), s.gold)
    }
}
