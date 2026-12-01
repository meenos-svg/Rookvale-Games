package com.example

import com.example.game.engine.GameEngine
import com.example.game.model.MonsterType
import com.example.game.multiplayer.SyncedMonsterSnapshot
import com.example.game.world.BiomeProgressionRules
import org.junit.Assert.assertEquals
import org.junit.Test

class MonsterSyncLevelTest {
    @Test
    fun hostMonsterWithOurIdButADifferentSpawnUsesItsOwnAreaLevel() {
        val base = GameEngine.createNewWorld("Sync").copy(floor = 0, playerX = 375, playerY = 723)
        // Our id 9001: a Lv 64 Fire Devil in the far-off Ashen Caldera
        val ours = BiomeProgressionRules.createScaledMonster(9001, MonsterType.FIRE_DEVIL, 0, 300, 200, 64)
        val s = base.copy(monsters = listOf(ours))
        // The host's id 9001 is a different Fire Devil, spawned in the Sunspire badlands (Lv 30-45)
        val snap = SyncedMonsterSnapshot(9001, MonsterType.FIRE_DEVIL.name, 0, 380, 712, 382, 708, 500, 500)
        val after = GameEngine.applyRemoteMonsterSync(s, 0, listOf(snap), "me", 1_000L)
        val m = after.monsters.single { it.id == 9001 }
        assertEquals(382, m.spawnX)
        assertEquals(BiomeProgressionRules.resolveOverlandSpawnLevel(382, 708, MonsterType.FIRE_DEVIL), m.level)
        assertEquals(true, m.level <= 45)
    }

    @Test
    fun sameMonsterKeepsOurCopy() {
        val base = GameEngine.createNewWorld("Sync").copy(floor = 0, playerX = 375, playerY = 723)
        val ours = BiomeProgressionRules.createScaledMonster(7, MonsterType.SKELETON, 0, 378, 713, 31)
        val snap = SyncedMonsterSnapshot(7, MonsterType.SKELETON.name, 0, 379, 713, 378, 713, 200, ours.maxHp)
        val after = GameEngine.applyRemoteMonsterSync(base.copy(monsters = listOf(ours)), 0, listOf(snap), "me", 1_000L)
        val m = after.monsters.single()
        assertEquals(31, m.level)
        assertEquals(379, m.x)
    }
}
