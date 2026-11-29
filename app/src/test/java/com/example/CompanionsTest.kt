package com.example

import com.example.game.engine.Companions
import com.example.game.engine.GameEngine
import com.example.game.engine.NpcInteractions
import com.example.game.model.CorpseEntity
import com.example.game.model.GameWorldState
import com.example.game.model.ItemStack
import com.example.game.world.NpcRole
import com.example.game.world.WorldMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionsTest {
    private fun heroInTown(level: Int = 60): GameWorldState {
        val priest = WorldMaps.npcs.first { it.role == NpcRole.TEMPLE_PRIEST && it.floor == 0 }
        return GameEngine.createNewWorld("Rider").copy(level = level, gold = 200_000, floor = 0, playerX = priest.x + 1, playerY = priest.y)
    }

    @Test
    fun buyingAMountMakesYouWalkFaster() {
        val s0 = heroInTown()
        val before = GameEngine.stepIntervalMs(s0)
        val s = NpcInteractions.handleAction(s0, "buy_companion:warhorse", 0L)
        assertEquals(200_000 - 25_000, s.gold)
        assertEquals("warhorse", Companions.activeMount(s)?.id)
        assertTrue(GameEngine.stepIntervalMs(s) < before)
        val off = NpcInteractions.handleAction(s, "use_companion:warhorse", 0L)
        assertNull(Companions.activeMount(off))
        assertEquals(before, GameEngine.stepIntervalMs(off))
    }

    @Test
    fun levelAndTownAreRequired() {
        assertEquals(200_000, NpcInteractions.handleAction(heroInTown(level = 20), "buy_companion:ashdrake", 0L).gold)
        val outside = heroInTown().copy(floor = -1, playerX = 16, playerY = 16)
        assertEquals(200_000, NpcInteractions.handleAction(outside, "buy_companion:pony", 0L).gold)
    }

    @Test
    fun petLootsOnlyYourOwnCorpsesNearby() {
        var s = NpcInteractions.handleAction(heroInTown(), "buy_companion:hound", 0L).copy(saveId = "me", gold = 100) // light purse so Cap isn't full
        val mine = CorpseEntity(id = "c1", label = "Rat", isPlayerCorpse = false, expiresAtMs = 999_999_999L, floor = s.floor, x = s.playerX + 1, y = s.playerY, gold = 40, items = listOf(ItemStack("health_potion", 1)), ownerPlayerId = "me")
        val theirs = mine.copy(id = "c2", ownerPlayerId = "someone")
        s = s.copy(corpses = listOf(theirs, mine))
        val goldBefore = s.gold
        val after = Companions.petTick(s, 10_000L)
        assertEquals(goldBefore + 40, after.gold)
        assertTrue(after.corpses.none { it.id == "c1" })
        assertTrue(after.corpses.any { it.id == "c2" })
        // waits for its interval before looting again
        assertEquals(after.petLastLootMs, Companions.petTick(after, 10_500L).petLastLootMs)
    }
}
