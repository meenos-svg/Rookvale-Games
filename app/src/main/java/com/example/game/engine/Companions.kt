package com.example.game.engine

import com.example.game.model.ActivePanel
import com.example.game.model.FloatingTextKind
import com.example.game.model.GameWorldState
import kotlin.math.abs
import kotlin.math.max

/**
 * Mounts (faster walking) and pets (auto-loot your own corpses). Bought in any town; owned ones and
 * the active choice are saved in npcProgress, so no Supabase change is needed.
 */
object Companions {
    data class Mount(val id: String, val name: String, val level: Int, val price: Long, val speedBonus: Double, val colorArgb: Long)
    data class Pet(val id: String, val name: String, val level: Int, val price: Long, val radius: Int, val intervalMs: Long, val colorArgb: Long)

    val mounts = listOf(
        Mount("pony", "Heath Pony", 10, 5_000, 0.15, 0xFF9C6B3E),
        Mount("warhorse", "Ironshod Warhorse", 30, 25_000, 0.25, 0xFF3B3A40),
        Mount("ashdrake", "Ash Drake", 55, 80_000, 0.35, 0xFFB5482A)
    )
    val pets = listOf(
        Pet("hound", "Loyal Hound", 15, 8_000, 2, 3_000, 0xFF8A6A48),
        Pet("fox", "Moss Fox", 35, 30_000, 3, 2_000, 0xFFD9772B),
        Pet("imp", "Ember Imp", 55, 90_000, 4, 1_000, 0xFFE0452B)
    )

    private const val ACTIVE_MOUNT = "mount_active"
    private const val ACTIVE_PET = "pet_active"
    fun ownKey(id: String) = "own_$id"

    fun owns(state: GameWorldState, id: String) = (state.npcProgress[ownKey(id)] ?: 0) > 0

    /** The mount being ridden, if any (stored as list index + 1). */
    fun activeMount(state: GameWorldState): Mount? =
        state.npcProgress[ACTIVE_MOUNT]?.let { mounts.getOrNull(it - 1) }?.takeIf { owns(state, it.id) }

    fun activePet(state: GameWorldState): Pet? =
        state.npcProgress[ACTIVE_PET]?.let { pets.getOrNull(it - 1) }?.takeIf { owns(state, it.id) }

    fun speedMultiplier(state: GameWorldState): Double = 1.0 + (activeMount(state)?.speedBonus ?: 0.0)

    fun handleAction(state: GameWorldState, cmd: String): GameWorldState? {
        val arg = cmd.substringAfter(':', "")
        return when (cmd.substringBefore(':')) {
            "buy_companion" -> buy(state, arg)
            "use_companion" -> toggle(state, arg)
            else -> null
        }
    }

    fun buy(state: GameWorldState, id: String): GameWorldState {
        val mount = mounts.firstOrNull { it.id == id }
        val pet = pets.firstOrNull { it.id == id }
        val (name, level, price) = when {
            mount != null -> Triple(mount.name, mount.level, mount.price)
            pet != null -> Triple(pet.name, pet.level, pet.price)
            else -> return state
        }
        if (owns(state, id)) return state.addLogInternal("You already own the $name.")
        if (!GearUpgrades.inTown(state)) return state.addLogInternal("Companions can only be bought in a town.")
        if (state.level < level) return state.addLogInternal("The $name needs Level $level.")
        if (state.gold + state.bankGold < price) return state.addLogInternal("The $name costs $price gold. You don't have enough.")
        val fromCarried = minOf(state.gold.toLong(), price)
        val bought = state.copy(
            gold = state.gold - fromCarried.toInt(),
            bankGold = state.bankGold - (price - fromCarried),
            npcProgress = state.npcProgress + (ownKey(id) to 1)
        ).addLogInternal("You bought the $name!")
        return toggle(bought, id)
    }

    /** Ride/dismiss a mount or call/dismiss a pet. */
    fun toggle(state: GameWorldState, id: String): GameWorldState {
        if (!owns(state, id)) return state
        val mi = mounts.indexOfFirst { it.id == id }
        if (mi >= 0) {
            val riding = activeMount(state)?.id == id
            return state.copy(npcProgress = state.npcProgress + (ACTIVE_MOUNT to if (riding) 0 else mi + 1))
                .addLogInternal(if (riding) "You dismount." else "You ride your ${mounts[mi].name}.")
        }
        val pi = pets.indexOfFirst { it.id == id }
        if (pi < 0) return state
        val active = activePet(state)?.id == id
        return state.copy(npcProgress = state.npcProgress + (ACTIVE_PET to if (active) 0 else pi + 1))
            .addLogInternal(if (active) "Your ${pets[pi].name} rests." else "Your ${pets[pi].name} follows you.")
    }

    /**
     * Called every combat tick: the active pet empties one of your own corpses in range every
     * [Pet.intervalMs]. It never touches other players' loot.
     */
    fun petTick(state: GameWorldState, nowMs: Long): GameWorldState {
        val pet = activePet(state) ?: return state
        if (nowMs - state.petLastLootMs < pet.intervalMs) return state
        val corpse = state.corpses.firstOrNull {
            it.floor == state.floor && (it.gold > 0 || it.items.isNotEmpty()) &&
                it.ownerPlayerId == state.saveId &&
                max(abs(it.x - state.playerX), abs(it.y - state.playerY)) <= pet.radius
        } ?: return state
        val (s0, gold, units) = GameEngine.takeLootFromCorpse(state, corpse.id, nowMs)
        if (gold == 0 && units == 0) return state.copy(petLastLootMs = nowMs)
        val after = s0.corpses.firstOrNull { it.id == corpse.id }
        var s = s0.copy(
            petLastLootMs = nowMs,
            outboundLootSpawns = if (after == null) s0.outboundLootSpawns.filterNot { it.id == corpse.id }
            else s0.outboundLootSpawns.map { if (it.id == corpse.id) after else it }
        )
        if (s.inspectingCorpseId == corpse.id && after == null) {
            s = s.copy(inspectingCorpseId = null, activePanel = if (s.activePanel == ActivePanel.LOOT_CORPSE) ActivePanel.NONE else s.activePanel)
        }
        val label = buildList {
            if (gold > 0) add("+$gold gp")
            if (units > 0) add("$units item(s)")
        }.joinToString(", ")
        return s.addFloatingInternal(corpse.floor, corpse.x.toFloat(), corpse.y.toFloat() - 0.3f, "${pet.name}: $label", FloatingTextKind.XP, nowMs)
    }
}
