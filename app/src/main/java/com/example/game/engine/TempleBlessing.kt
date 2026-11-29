package com.example.game.engine

import com.example.game.model.GameWorldState
import com.example.game.world.NpcRole
import com.example.game.world.WorldMaps

/**
 * Temple blessings: bought from any temple priest, a blessing halves the XP and skill progress lost
 * on your next death (10% -> 5%). It is used up by that death. Price: 150 gold per level.
 */
object TempleBlessing {
    const val KEY = "blessing"
    const val BLESSED_LOSS = 0.05
    const val GOLD_PER_LEVEL = 150L
    const val PRIEST_RANGE = 3

    fun isBlessed(state: GameWorldState): Boolean = (state.npcProgress[KEY] ?: 0) > 0

    fun cost(level: Int): Long = level.coerceAtLeast(1) * GOLD_PER_LEVEL

    fun nearPriest(state: GameWorldState): Boolean = WorldMaps.npcs.any {
        it.role == NpcRole.TEMPLE_PRIEST && it.floor == state.floor &&
            maxOf(kotlin.math.abs(it.x - state.playerX), kotlin.math.abs(it.y - state.playerY)) <= PRIEST_RANGE
    }

    fun handleAction(state: GameWorldState, cmd: String): GameWorldState? =
        if (cmd == "buy_blessing") buy(state) else null

    fun buy(state: GameWorldState): GameWorldState {
        if (isBlessed(state)) return state.addLogInternal("You already carry a blessing. It lasts until your next death.")
        if (!nearPriest(state)) return state.addLogInternal("Stand next to a temple priest to receive a blessing.")
        val price = cost(state.level)
        if (state.gold + state.bankGold < price) return state.addLogInternal("A blessing costs $price gold. You don't have enough.")
        val fromCarried = minOf(state.gold.toLong(), price)
        val fromBank = price - fromCarried
        return state.copy(
            gold = state.gold - fromCarried.toInt(),
            bankGold = state.bankGold - fromBank,
            npcProgress = state.npcProgress + (KEY to 1)
        ).addLogInternal("You are blessed for $price gold. Your next death will cost half as much.")
    }
}
