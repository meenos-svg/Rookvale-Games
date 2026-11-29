package com.example

import com.example.game.engine.CityQuests
import com.example.game.engine.GameEngine
import com.example.game.engine.NpcInteractions
import com.example.game.model.ItemCatalog
import com.example.game.model.ItemStack
import com.example.game.model.MonsterType
import com.example.game.world.BiomeCities
import com.example.game.world.WorldMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CityQuestsTest {

    private fun giver(name: String) = WorldMaps.npcs.single { it.name == name }

    @Test
    fun questGiversStandInTheirCitiesAndEveryStepIsReal() {
        val f0 = WorldMaps.getFloor(0)
        val jarl = giver("Jarl Eirikr"); val varrus = giver("Forgelord Varrus")
        assertTrue(BiomeCities.frostpeak.contains(jarl.x, jarl.y))
        assertTrue(BiomeCities.ashen.contains(varrus.x, varrus.y))
        assertTrue(f0.tileAt(jarl.x, jarl.y).walkable && f0.tileAt(varrus.x, varrus.y).walkable)
        val morwen = giver("Abbess Morwen"); val rashid = giver("Vizier Rashid")
        assertTrue(BiomeCities.mirewatch.contains(morwen.x, morwen.y) && f0.tileAt(morwen.x, morwen.y).walkable)
        assertTrue(BiomeCities.sunspire.contains(rashid.x, rashid.y) && f0.tileAt(rashid.x, rashid.y).walkable)
        assertEquals(4, CityQuests.all.size)
        // Each chain's reward fits its level band
        assertTrue(CityQuests.all.zipWithNext().all { (a, b) -> a.minLevel < b.minLevel })
        val monsters = WorldMaps.initialMonsters()
        for (q in CityQuests.all) {
            assertTrue(ItemCatalog.all.containsKey(q.finalRewardItemId))
            q.steps.forEach { st ->
                st.target?.let { t -> assertTrue("$t must exist in the world", monsters.any { it.type == t }) }
                st.itemId?.let { assertTrue(ItemCatalog.all.containsKey(it)) }
            }
        }
    }

    @Test
    fun theJarlsSagaRunsFromStartToReward() {
        val q = CityQuests.jarlsSaga
        val jarl = giver("Jarl Eirikr")
        var s = GameEngine.createNewWorld("Skald").copy(level = 30, floor = 0, playerX = jarl.x + 1, playerY = jarl.y)
        // Too low level: nothing starts
        s = NpcInteractions.talkTo(s, jarl)!!
        assertEquals(0, CityQuests.stepNumber(s, q))
        s = s.copy(level = 60)
        s = NpcInteractions.talkTo(s, jarl)!!
        assertEquals(1, CityQuests.stepNumber(s, q))
        repeat(15) { s = CityQuests.onKill(s, MonsterType.GRIMMAW_QUARRYMAN) }
        val gold0 = s.gold
        s = NpcInteractions.talkTo(s, jarl)!!
        assertEquals(2, CityQuests.stepNumber(s, q))
        assertTrue(s.gold > gold0)
        // Delivery step consumes the ore
        s = s.copy(backpack = s.backpack + ItemStack("frost_iron_ore", 6))
        s = NpcInteractions.talkTo(s, jarl)!!
        assertEquals(3, CityQuests.stepNumber(s, q))
        assertEquals(0, s.itemCount("frost_iron_ore"))
        // Bosses and the rest of the chain
        for (t in listOf(MonsterType.KRAGOR_THE_STONE_EYED)) { s = CityQuests.onKill(s, t); s = NpcInteractions.talkTo(s, jarl)!! }
        repeat(15) { s = CityQuests.onKill(s, MonsterType.BARROW_WIGHT) }
        s = NpcInteractions.talkTo(s, jarl)!!
        for (t in listOf(MonsterType.LORD_MALGRATH_THE_UNDYING, MonsterType.HRIMGAR_THE_GLACIER_KING)) { s = CityQuests.onKill(s, t); s = NpcInteractions.talkTo(s, jarl)!! }
        assertTrue(CityQuests.isFinished(s, q))
        assertEquals(1, s.itemCount("jarls_oathring"))
        assertTrue(CityQuests.activeSummaries(s).none { it.first.startsWith(q.title) })
    }
}
