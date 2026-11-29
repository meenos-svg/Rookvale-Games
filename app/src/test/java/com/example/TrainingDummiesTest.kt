package com.example

import com.example.game.engine.GameEngine
import com.example.game.engine.TrainingDummies
import com.example.game.engine.Waystones
import com.example.game.model.SkillProgress
import com.example.game.model.TileType
import com.example.game.world.WorldMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingDummiesTest {

    @Test
    fun everyTownHasTwoDummiesInItsSafeZone() {
        val f0 = WorldMaps.getFloor(0)
        assertEquals(Waystones.all.size * 2, TrainingDummies.all.size)
        TrainingDummies.all.forEach { (x, y) ->
            assertEquals("dummy at $x,$y", TileType.TRAINING_DUMMY, f0.tileAt(x, y))
            assertTrue("dummy at $x,$y must be in a safe zone", f0.isProtectionZone(x, y + 1))
            assertTrue("dummy at $x,$y needs room to stand", listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0).count { (a, b) -> f0.tileAt(x + a, y + b).walkable } >= 3)
        }
    }

    @Test
    fun trainingRaisesTheWeaponSkillWithoutXp() {
        val (dx, dy) = TrainingDummies.all.first()
        val base = GameEngine.createNewWorld("Squire")
        var s = base.copy(
            floor = 0, playerX = dx, playerY = dy + 1, level = 10,
            equipment = base.equipment.copy(weaponId = "steel_sword"),
            skills = base.skills.copy(sword = SkillProgress(15, 0.0))
        )
        s = TrainingDummies.start(s, dx, dy)
        val xp0 = s.xp
        var now = 10_000L
        repeat(600) { now += 200; s = GameEngine.processPlayerAttackSubTick(s, now) }
        assertTrue("sword skill should rise", s.skills.sword.level > 15 || s.skills.sword.points > 0.0)
        assertEquals(xp0, s.xp)
        // Walking away stops training
        s = s.copy(playerX = dx + 6)
        s = GameEngine.processPlayerAttackSubTick(s, now + 5_000)
        assertNull(s.trainingDummy)
    }
}
