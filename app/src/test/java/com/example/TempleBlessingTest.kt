package com.example

import com.example.game.engine.GameEngine
import com.example.game.engine.NpcInteractions
import com.example.game.engine.TempleBlessing
import com.example.game.model.ExperienceChart
import com.example.game.model.GameWorldState
import com.example.game.world.NpcRole
import com.example.game.world.WorldMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TempleBlessingTest {

    private fun heroNearPriest(): GameWorldState {
        val priest = WorldMaps.npcs.first { it.role == NpcRole.TEMPLE_PRIEST && it.floor == 0 }
        return GameEngine.createNewWorld("Pilgrim").copy(
            level = 40, xp = ExperienceChart.totalXpForLevel(40) + 10_000, gold = 50_000,
            floor = 0, playerX = priest.x + 1, playerY = priest.y
        )
    }

    private fun die(s: GameWorldState): GameWorldState =
        GameEngine.processCombatTick(s.copy(hp = 1, poisonTicks = 3, floor = -1, playerX = 16, playerY = 16), 5_000L)

    @Test
    fun aBlessingHalvesTheNextDeathAndIsUsedUp() {
        var s = heroNearPriest()
        s = NpcInteractions.handleAction(s, "buy_blessing", 0L)
        assertTrue(TempleBlessing.isBlessed(s))
        assertEquals(50_000 - 6_000, s.gold)

        val xpBefore = s.xp
        val afterBlessedDeath = die(s)
        assertEquals((xpBefore * 0.05).toLong(), xpBefore - afterBlessedDeath.xp)
        assertFalse(TempleBlessing.isBlessed(afterBlessedDeath))

        val unblessed = heroNearPriest()
        val afterPlainDeath = die(unblessed)
        assertEquals((unblessed.xp * 0.10).toLong(), unblessed.xp - afterPlainDeath.xp)
    }

    @Test
    fun blessingsNeedAPriestAndGold() {
        val far = heroNearPriest().copy(playerX = 10, playerY = 10)
        assertFalse(TempleBlessing.isBlessed(TempleBlessing.buy(far)))
        val poor = heroNearPriest().copy(gold = 5, bankGold = 0L)
        assertFalse(TempleBlessing.isBlessed(TempleBlessing.buy(poor)))
        // Every town priest can bless
        assertTrue(WorldMaps.npcs.count { it.role == NpcRole.TEMPLE_PRIEST } >= 9)
    }
}
