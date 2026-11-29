package com.example

import com.example.game.model.SkillProgress
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillCurveTest {
    private fun totalPoints(from: Int, to: Int) = (from until to).sumOf { SkillProgress(it, 0.0).requiredPointsForNext() }
    private fun totalMagic(from: Int, to: Int) = (from until to).sumOf { SkillProgress(it, 0.0).requiredMagicXpForNext() }

    @Test
    fun skillsNeverGetSlowerThanBefore() {
        for (lv in 10..100) {
            val old = 14.0 * Math.pow(1.22, (lv - 9).coerceAtLeast(1).toDouble())
            assertTrue(SkillProgress(lv, 0.0).requiredPointsForNext() <= old + 1e-6)
            val oldMagic = 30.0 * Math.pow(1.24, (lv - 1).coerceAtLeast(0).toDouble())
            assertTrue(SkillProgress(lv, 0.0).requiredMagicXpForNext() <= oldMagic + 1e-6)
        }
    }

    @Test
    fun skillsKeepPaceWithTierSixGear() {
        // A Knight lands ~5.3 skill points per sword hit and ~14,000 hits by Lv 60 (about 75,000 points
        // including the pre-promotion levels). Sword 52 must be reachable within that.
        assertTrue("Sword 52 costs ${totalPoints(10, 52)}", totalPoints(10, 52) < 75_000)
        assertTrue(totalPoints(10, 60) < 110_000)
        // A Mage spends roughly 275,000 mana-points (with the magic gain rate) by Lv 60.
        assertTrue("Magic 52 costs ${totalMagic(1, 52)}", totalMagic(1, 52) < 300_000)
        // ...but not trivially fast either
        assertTrue(totalPoints(10, 52) > 40_000)
        assertTrue(totalMagic(1, 52) > 150_000)
    }
}
