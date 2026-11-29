package com.example

import com.example.game.engine.GameEngine
import com.example.game.engine.GearUpgrades
import com.example.game.engine.NpcInteractions
import com.example.game.model.EquipmentSlot
import com.example.game.model.GameWorldState
import com.example.game.model.ItemCatalog
import com.example.game.model.ItemCategory
import com.example.game.model.ItemStack
import com.example.game.world.NpcRole
import com.example.game.world.WorldMaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GearUpgradesTest {
    private val sword = ItemCatalog.all.values.first {
        it.category == ItemCategory.WEAPON_MELEE && !it.stackable && it.requiredLevel in 20..29 && it.attack > 20
    }

    private fun heroInTown(): GameWorldState {
        val priest = WorldMaps.npcs.first { it.role == NpcRole.TEMPLE_PRIEST && it.floor == 0 }
        val s = GameEngine.createNewWorld("Smith").copy(
            level = 40, gold = 100_000, floor = 0, playerX = priest.x + 1, playerY = priest.y
        )
        return s.copy(
            equipment = s.equipment.copy(weaponId = sword.id),
            backpack = s.backpack + ItemStack(GearUpgrades.oreFor(sword), 40)
        )
    }

    /** An rng that always succeeds (0.0) or always fails (0.99). */
    private fun rng(roll: Double) = object : Random() {
        override fun nextBits(bitCount: Int) = 0
        override fun nextDouble() = roll
    }

    @Test
    fun upgradingCostsGoldAndOreAndRaisesAttack() {
        assertTrue(GearUpgrades.inTown(heroInTown()))
        var s = heroInTown()
        val oreBefore = s.itemCount(GearUpgrades.oreFor(sword))
        s = GearUpgrades.upgrade(s, EquipmentSlot.WEAPON, rng(0.0))
        assertEquals(1, s.equipment.upgradeOf(sword.id))
        assertEquals(100_000 - GearUpgrades.goldCost(sword, 0).toInt(), s.gold)
        assertEquals(oreBefore - 2, s.itemCount(GearUpgrades.oreFor(sword)))
        assertTrue(s.equipment.upgradedAttack(sword) > sword.attack)

        repeat(6) { s = GearUpgrades.upgrade(s, EquipmentSlot.WEAPON, rng(0.0)) }
        assertEquals(GearUpgrades.MAX_LEVEL, s.equipment.upgradeOf(sword.id))
        // +5 = +40% attack
        assertEquals(sword.attack + Math.round(sword.attack * 0.40).toInt(), s.equipment.upgradedAttack(sword))
    }

    @Test
    fun failedHighUpgradesDropALevelButLowOnesDont() {
        var s = heroInTown()
        s = s.copy(equipment = s.equipment.copy(upgrades = mapOf(sword.id to 1)))
        s = GearUpgrades.upgrade(s, EquipmentSlot.WEAPON, rng(0.99))
        assertEquals(1, s.equipment.upgradeOf(sword.id))
        s = s.copy(equipment = s.equipment.copy(upgrades = mapOf(sword.id to 4)))
        s = GearUpgrades.upgrade(s, EquipmentSlot.WEAPON, rng(0.99))
        assertEquals(3, s.equipment.upgradeOf(sword.id))
    }

    @Test
    fun upgradesOnlyWorkInTownAndStayWithTheItem() {
        val outside = heroInTown().copy(floor = -1, playerX = 16, playerY = 16)
        val after = NpcInteractions.handleAction(outside, "upgrade:WEAPON", 0L)
        assertEquals(0, after.equipment.upgradeOf(sword.id))

        // The Gear panel button goes through the townsfolk action router (+1 always succeeds)
        val viaButton = NpcInteractions.handleAction(heroInTown(), "upgrade:WEAPON", 0L)
        assertEquals(1, viaButton.equipment.upgradeOf(sword.id))

        var s = GearUpgrades.upgrade(heroInTown(), EquipmentSlot.WEAPON, rng(0.0))
        s = s.copy(equipment = s.equipment.withSlot(EquipmentSlot.WEAPON, null))
        assertEquals(1, s.equipment.upgradeOf(sword.id))
    }
}
