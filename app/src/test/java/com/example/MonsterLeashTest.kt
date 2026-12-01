package com.example

import com.example.game.engine.GameEngine
import com.example.game.model.GameWorldState
import com.example.game.model.MonsterEntity
import com.example.game.world.WorldMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

class MonsterLeashTest {
    private fun cheb(ax: Int, ay: Int, bx: Int, by: Int) = max(abs(ax - bx), abs(ay - by))

    /** A surface monster plus an open tile [dist] east of its spawn with an open tile next to it for the player. */
    private fun setup(dist: Int): Triple<GameWorldState, MonsterEntity, Pair<Int, Int>> {
        val base = GameEngine.createNewWorld("Leash").copy(level = 200, infiniteHealth = true)
        val floor = WorldMaps.getFloor(0)
        fun open(x: Int, y: Int) = floor.tileAt(x, y).walkable && !floor.isProtectionZone(x, y)
        for (m in base.monsters.filter { it.floor == 0 && !it.type.isBoss }) {
            val mx = m.spawnX + dist
            val my = m.spawnY
            // straight open line back home so the greedy walk isn't blocked
            if ((0..dist + 1).all { open(m.spawnX + it, my) } && base.monsters.none { it.id != m.id && it.floor == 0 && cheb(it.x, it.y, mx, my) <= 10 }) {
                val moved = m.copy(x = mx, y = my, moveCooldown = 0)
                val s = base.copy(
                    floor = 0, playerX = mx + 1, playerY = my,
                    monsters = base.monsters.filter { it.floor != 0 || it.id == m.id }.map { if (it.id == m.id) moved else it }
                )
                return Triple(s, moved, mx + 1 to my)
            }
        }
        error("no open spot found")
    }

    @Test
    fun monstersStillFightNearTheirSpawn() {
        val (s0, m, _) = setup(6)
        val s = GameEngine.processCombatTick(s0, 10_000L)
        assertEquals(s0.saveId, s.monsters.first { it.id == m.id }.targetPlayerId)
    }

    @Test
    fun draggedMonstersGiveUpAndWalkHome() {
        val (s0, m, _) = setup(GameEngine.MONSTER_LEASH_TILES + 4)
        var s = s0
        var now = 10_000L
        repeat(12) {
            now += 400L
            s = GameEngine.processCombatTick(s, now)
        }
        val after = s.monsters.first { it.id == m.id }
        assertNull(after.targetPlayerId)
        assertTrue(
            "should walk back toward spawn (was ${cheb(m.x, m.y, m.spawnX, m.spawnY)}, now ${cheb(after.x, after.y, after.spawnX, after.spawnY)})",
            cheb(after.x, after.y, after.spawnX, after.spawnY) < cheb(m.x, m.y, m.spawnX, m.spawnY)
        )
    }
}
