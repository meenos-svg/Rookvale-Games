package com.example

import com.example.game.engine.Achievements
import com.example.game.engine.Bestiary
import com.example.game.engine.CityQuests
import com.example.game.engine.GameEngine
import com.example.game.engine.NpcInteractions
import com.example.game.model.MonsterType
import com.example.game.world.BiomeProgressionRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementsTest {

    @Test
    fun achievementsHaveUniqueIdsAndSensibleGoals() {
        assertEquals(Achievements.all.size, Achievements.all.map { it.id }.toSet().size)
        Achievements.all.forEach { assertTrue(it.goal > 0 && it.gold > 0) }
        assertTrue(Achievements.all.size >= 25)
    }

    @Test
    fun levelAchievementsCanBeClaimedOnce() {
        val hero = GameEngine.createNewWorld("Achiever").copy(level = 22)
        val lv20 = Achievements.all.first { it.id == "lv20" }
        assertTrue(Achievements.isDone(hero, lv20))
        val claimed = NpcInteractions.handleAction(hero, "ach_claim:lv20", 0L)
        assertEquals(hero.gold + lv20.gold, claimed.gold)
        val again = NpcInteractions.handleAction(claimed, "ach_claim:lv20", 0L)
        assertEquals(claimed.gold, again.gold)
        // Not done yet: nothing paid
        val lv40 = NpcInteractions.handleAction(claimed, "ach_claim:lv40", 0L)
        assertEquals(claimed.gold, lv40.gold)
    }

    @Test
    fun killsCountTowardsAchievementsAndQuests() {
        var s = GameEngine.createNewWorld("Hunter").copy(level = 50)
        // Start the Jarl's quest so its first step tracks quarrymen
        s = s.copy(npcProgress = s.npcProgress + (CityQuests.stepKey(CityQuests.jarlsSaga) to 1))
        val m = BiomeProgressionRules.createScaledMonster(1, MonsterType.GRIMMAW_QUARRYMAN, -6, 10, 10, 44)
        repeat(100) { s = NpcInteractions.onKillCredited(s, m, 0L) }
        assertEquals(100, s.npcProgress[Bestiary.killKey(MonsterType.GRIMMAW_QUARRYMAN)])
        assertEquals(15, CityQuests.kills(s, CityQuests.jarlsSaga))
        val hunter = Achievements.all.first { it.id == "kills100" }
        assertTrue(Achievements.isDone(s, hunter))
        assertTrue(s.statusLog.any { it.contains("Achievement unlocked: Monster Hunter") })
        assertFalse(Achievements.isClaimed(s, hunter))
    }
}
