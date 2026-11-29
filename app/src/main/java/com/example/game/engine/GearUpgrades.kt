package com.example.game.engine

import com.example.game.model.EquipmentSlot
import com.example.game.model.GameWorldState
import com.example.game.model.ItemCatalog
import com.example.game.model.ItemDefinition
import com.example.game.world.WorldMaps
import kotlin.random.Random

/**
 * Gear upgrades +1..+5 for worn weapons, shields and armor pieces. Done in any town (protection
 * zone) for gold plus ore matching the item's level. Each level adds +8% to the item's main stat.
 * Higher levels can fail: gold and ore are used up, and a failed +4 or +5 attempt drops one level.
 */
object GearUpgrades {
    const val MAX_LEVEL = 5
    val UPGRADE_SLOTS = listOf(
        EquipmentSlot.WEAPON, EquipmentSlot.SHIELD, EquipmentSlot.HELMET,
        EquipmentSlot.ARMOR, EquipmentSlot.LEGS, EquipmentSlot.BOOTS
    )

    /** Chance (0..1) that going from [current] to current+1 works. */
    fun successChance(current: Int): Double = when (current) {
        0 -> 1.0
        1 -> 0.90
        2 -> 0.75
        3 -> 0.60
        else -> 0.45
    }

    fun goldCost(def: ItemDefinition, current: Int): Long =
        (100L + def.requiredLevel.coerceAtLeast(1) * 25L) * (current + 1L) * (current + 1L)

    fun oreFor(def: ItemDefinition): String = when {
        def.requiredLevel < 10 -> "copper_ore"
        def.requiredLevel < 20 -> "bog_iron_ore"
        def.requiredLevel < 30 -> "mire_silver_ore"
        def.requiredLevel < 42 -> "vesperite_ore"
        def.requiredLevel < 52 -> "frost_iron_ore"
        else -> "cinderite_ore"
    }

    fun oreCost(current: Int): Int = 2 * (current + 1)

    fun isUpgradeable(def: ItemDefinition): Boolean =
        !def.stackable && def.equipSlot in UPGRADE_SLOTS && (def.attack > 0 || def.armor > 0 || def.defense > 0)

    fun inTown(state: GameWorldState): Boolean =
        WorldMaps.getFloor(state.floor).isProtectionZone(state.playerX, state.playerY)

    /** Ore the player can use: carried first, then the depot. */
    fun oreAvailable(state: GameWorldState, oreId: String): Int =
        state.backpack.filter { it.itemId == oreId }.sumOf { it.count } +
            state.depot.filter { it.itemId == oreId }.sumOf { it.count }

    data class Offer(
        val slot: EquipmentSlot,
        val def: ItemDefinition,
        val level: Int,
        val gold: Long,
        val oreId: String,
        val oreCount: Int,
        val chance: Double
    ) {
        val maxed: Boolean get() = level >= MAX_LEVEL
    }

    fun offers(state: GameWorldState): List<Offer> = UPGRADE_SLOTS.mapNotNull { slot ->
        val id = state.equipment.getSlot(slot) ?: return@mapNotNull null
        val def = ItemCatalog.get(id)
        if (!isUpgradeable(def)) return@mapNotNull null
        val lv = state.equipment.upgradeOf(id)
        Offer(slot, def, lv, goldCost(def, lv), oreFor(def), oreCost(lv), successChance(lv))
    }

    fun handleAction(state: GameWorldState, cmd: String, rng: Random = Random): GameWorldState? {
        if (!cmd.startsWith("upgrade:")) return null
        val slot = EquipmentSlot.entries.firstOrNull { it.name == cmd.substringAfter(':') } ?: return state
        return upgrade(state, slot, rng)
    }

    fun upgrade(state: GameWorldState, slot: EquipmentSlot, rng: Random = Random): GameWorldState {
        val offer = offers(state).firstOrNull { it.slot == slot }
            ?: return state.addLogInternal("Wear a weapon, shield or armor piece to upgrade it.")
        val name = offer.def.name
        if (offer.maxed) return state.addLogInternal("$name is already +$MAX_LEVEL.")
        if (!inTown(state)) return state.addLogInternal("Upgrades can only be done in a town.")
        if (state.gold + state.bankGold < offer.gold) {
            return state.addLogInternal("Upgrading $name costs ${offer.gold} gold. You don't have enough.")
        }
        val oreName = ItemCatalog.get(offer.oreId).name
        if (oreAvailable(state, offer.oreId) < offer.oreCount) {
            return state.addLogInternal("Upgrading $name needs ${offer.oreCount} $oreName (backpack or depot).")
        }

        // Pay: carried gold first, then the bank. Ore: backpack first, then the depot.
        val fromCarried = minOf(state.gold.toLong(), offer.gold)
        val fromBank = offer.gold - fromCarried
        val inPack = state.backpack.filter { it.itemId == offer.oreId }.sumOf { it.count }
        val takePack = minOf(inPack, offer.oreCount)
        val takeDepot = offer.oreCount - takePack
        var s = state.copy(
            gold = state.gold - fromCarried.toInt(),
            bankGold = state.bankGold - fromBank,
            backpack = GameEngine.removeItemPublic(state.backpack, offer.oreId, takePack),
            depot = if (takeDepot > 0) GameEngine.removeItemPublic(state.depot, offer.oreId, takeDepot) else state.depot
        )

        val newLevel = if (rng.nextDouble() < offer.chance) {
            offer.level + 1
        } else if (offer.level >= 3) {
            offer.level - 1
        } else {
            offer.level
        }
        val upgrades = if (newLevel <= 0) s.equipment.upgrades - offer.def.id else s.equipment.upgrades + (offer.def.id to newLevel)
        s = s.copy(equipment = s.equipment.copy(upgrades = upgrades))
        return when {
            newLevel > offer.level -> s.addLogInternal("Success! $name is now +$newLevel.")
            newLevel < offer.level -> s.addLogInternal("The upgrade failed and $name dropped to +$newLevel.")
            else -> s.addLogInternal("The upgrade failed. $name stays at +$newLevel.")
        }
    }
}
