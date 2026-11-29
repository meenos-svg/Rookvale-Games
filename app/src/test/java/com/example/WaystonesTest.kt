package com.example

import com.example.game.engine.GameEngine
import com.example.game.engine.NpcInteractions
import com.example.game.engine.Waystones
import com.example.game.model.ActivePanel
import com.example.game.model.TileType
import com.example.game.world.WorldBiomeBlueprint
import com.example.game.world.WorldMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaystonesTest {

    @Test
    fun everyTownHasAReachableWaystone() {
        val f0 = WorldMaps.getFloor(0)
        assertEquals(WorldBiomeBlueprint.townDepots.size, Waystones.all.size)
        for (w in Waystones.all) {
            assertEquals("${w.town} waystone tile", TileType.WAYSTONE, f0.tileAt(w.x, w.y))
            // Open ground all around it, so it never blocks a street
            val around = (-1..1).flatMap { a -> (-1..1).map { b -> a to b } }.filter { it != 0 to 0 }
            assertTrue("${w.town} waystone must have open ground around it", around.all { (a, b) -> f0.tileAt(w.x + a, w.y + b).walkable })
            assertTrue("${w.town} waystone should be in the safe zone", f0.isProtectionZone(w.x, w.y + 1))
        }
    }

    @Test
    fun touchingUnlocksAndTravelCostsGold() {
        val frost = Waystones.all.first { it.id == "frostpeak" }
        val ashen = Waystones.all.first { it.id == "ashen" }
        var s = GameEngine.createNewWorld("Traveler").copy(level = 50, gold = 5_000, floor = 0, playerX = frost.x, playerY = frost.y + 1)
        // Ashen is not unlocked yet
        s = Waystones.touch(s, frost, 0L)
        assertEquals(ActivePanel.WAYSTONE, s.activePanel)
        assertTrue(Waystones.isUnlocked(s, frost))
        val blocked = NpcInteractions.handleAction(s, "waystone_travel:ashen", 0L)
        assertEquals(frost.y + 1, blocked.playerY)
        // Rookvale is always unlocked: travel there
        val fee = Waystones.fee(50)
        val home = NpcInteractions.handleAction(s, "waystone_travel:rookvale", 0L)
        val rook = Waystones.all.first { it.id == "rookvale" }
        assertTrue(maxOf(kotlin.math.abs(home.playerX - rook.x), kotlin.math.abs(home.playerY - rook.y)) <= 3)
        assertEquals(5_000 - fee, home.gold)
        assertFalse(Waystones.isUnlocked(home, ashen))
    }
}
