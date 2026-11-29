package com.example

import com.example.game.engine.GameEngine
import com.example.game.engine.TalentEngine
import com.example.game.model.GameWorldState
import com.example.game.model.TalentEffect
import com.example.game.model.TalentTrees
import com.example.game.model.Vocation
import com.example.game.model.talentBonus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TalentTreeTest {

    private fun hero(vocation: Vocation, level: Int): GameWorldState =
        GameEngine.createNewWorld("Talented").copy(vocation = vocation, level = level, gold = 100_000)

    @Test
    fun everyPromotionHasThreeFullBranches() {
        assertEquals(setOf(Vocation.KNIGHT, Vocation.PALADIN, Vocation.MAGE), TalentTrees.all.map { it.vocation }.toSet())
        val ids = mutableSetOf<String>()
        for (tree in TalentTrees.all) {
            assertEquals(3, tree.branches.size)
            for (b in tree.branches) {
                assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), b.talents.map { it.tier })
                assertEquals("${b.name} should hold 20 points", 20, b.talents.sumOf { it.maxRanks })
                b.talents.forEach { t ->
                    assertTrue("duplicate id ${t.id}", ids.add(t.id))
                    assertTrue(t.bonuses.isNotEmpty())
                }
                // Every tier is reachable from the ranks below it
                for (tier in 1..6) assertTrue(b.talents.take(tier).sumOf { it.maxRanks } >= TalentTrees.TIER_UNLOCK_POINTS[tier])
            }
        }
        assertNull(TalentTrees.treeFor(Vocation.ADVENTURER))
    }

    @Test
    fun pointsComeEveryLevelAfterThePromotion() {
        assertEquals(0, TalentTrees.pointsEarned(20, Vocation.KNIGHT))
        assertEquals(1, TalentTrees.pointsEarned(21, Vocation.KNIGHT))
        assertEquals(19, TalentTrees.pointsEarned(39, Vocation.KNIGHT))
        assertEquals(55, TalentTrees.pointsEarned(75, Vocation.MAGE))
        // Even at Lv 75 you can't take every talent (60 per tree)
        assertTrue(TalentTrees.all.all { tree -> tree.branches.sumOf { TalentTrees.branchMaxPoints(it) } > TalentTrees.pointsEarned(75, tree.vocation) })
        assertEquals(0, TalentTrees.pointsEarned(60, Vocation.ADVENTURER))
    }

    @Test
    fun deeperTalentsUnlockAfterSpendingInTheBranch() {
        var s = hero(Vocation.KNIGHT, 75)
        // Tier 1 is locked until 3 points are in the branch
        assertNotNull(TalentTrees.blockReason(s.level, s.vocation, s.npcProgress, "k_stalwart"))
        repeat(3) { s = TalentEngine.learn(s, "k_iron_hide") }
        assertNull(TalentTrees.blockReason(s.level, s.vocation, s.npcProgress, "k_stalwart"))
        // Another vocation's talent is refused
        assertNotNull(TalentTrees.blockReason(s.level, s.vocation, s.npcProgress, "m_archmage"))
        // Can't go past max rank
        repeat(4) { s = TalentEngine.learn(s, "k_iron_hide") }
        assertEquals(5, TalentTrees.rank(s.npcProgress, "k_iron_hide"))
        assertEquals(5.0, s.talentBonus(TalentEffect.ARMOR), 0.001)
        assertEquals(s.equipment.totalArmor() + 5, s.effectiveArmor())
    }

    @Test
    fun youCannotSpendMorePointsThanYouHave() {
        var s = hero(Vocation.MAGE, 23) // 3 points
        repeat(10) { s = TalentEngine.learn(s, "m_arcane_focus") }
        assertEquals(3, TalentTrees.rank(s.npcProgress, "m_arcane_focus"))
        assertEquals(0, TalentTrees.pointsAvailable(s.level, s.vocation, s.npcProgress))
        assertEquals(4.5, s.talentBonus(TalentEffect.MAGIC_DMG_PCT), 0.001)
    }

    @Test
    fun hpAndManaTalentsChangeTheHerosStats() {
        var s = hero(Vocation.KNIGHT, 75)
        val baseHp = s.effectiveMaxHp()
        repeat(5) { s = TalentEngine.learn(s, "k_iron_hide") }
        repeat(3) { s = TalentEngine.learn(s, "k_stalwart") }
        assertEquals((baseHp * 1.09).toInt(), s.effectiveMaxHp())

        var m = hero(Vocation.MAGE, 75)
        repeat(5) { m = TalentEngine.learn(m, "m_efficient_casting") }
        assertEquals(17, m.effectiveManaCost(20)) // 15% off, rounded up
        assertEquals(1, m.effectiveManaCost(1))
    }

    @Test
    fun resetRefundsPointsForGold() {
        var s = hero(Vocation.PALADIN, 50)
        repeat(5) { s = TalentEngine.learn(s, "p_steady_aim") }
        val goldBefore = s.gold
        s = TalentEngine.reset(s)
        assertEquals(0, TalentTrees.pointsSpent(s.npcProgress, s.vocation))
        assertEquals(goldBefore - 5_000, s.gold)
        // Broke heroes can't reset
        var poor = hero(Vocation.PALADIN, 50).copy(gold = 10, bankGold = 0L)
        poor = TalentEngine.learn(poor, "p_steady_aim")
        val after = TalentEngine.reset(poor)
        assertEquals(1, TalentTrees.rank(after.npcProgress, "p_steady_aim"))
    }

    @Test
    fun talentsFlowThroughTheSkillsPanelCommands() {
        var s = hero(Vocation.KNIGHT, 30)
        s = com.example.game.engine.NpcInteractions.handleAction(s, "talent_learn:k_brutal_strikes", 0L)
        assertEquals(1, TalentTrees.rank(s.npcProgress, "k_brutal_strikes"))
        s = com.example.game.engine.NpcInteractions.handleAction(s, "talent_reset", 0L)
        assertEquals(0, TalentTrees.rank(s.npcProgress, "k_brutal_strikes"))
    }
}
