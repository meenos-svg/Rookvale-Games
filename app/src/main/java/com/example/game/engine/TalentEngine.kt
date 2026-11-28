package com.example.game.engine

import com.example.game.model.GameWorldState
import com.example.game.model.TalentTrees

/** Learning and resetting skill-tree talents. Commands come from the Skills panel: `talent_learn:<id>`, `talent_reset`. */
object TalentEngine {

    fun handleAction(state: GameWorldState, cmd: String, arg: String): GameWorldState? = when (cmd) {
        "talent_learn" -> learn(state, arg)
        "talent_reset" -> reset(state)
        else -> null
    }

    fun learn(state: GameWorldState, talentId: String): GameWorldState {
        val reason = TalentTrees.blockReason(state.level, state.vocation, state.npcProgress, talentId)
        if (reason != null) return state.addLogInternal(reason)
        val talent = TalentTrees.talent(talentId) ?: return state
        val rank = TalentTrees.rank(state.npcProgress, talentId) + 1
        val progress = state.npcProgress + (TalentTrees.key(talentId) to rank)
        return state.copy(npcProgress = progress)
            .addLogInternal("${talent.name} rank $rank/${talent.maxRanks}: ${talent.describe(rank)}.")
    }

    /** Refunds every talent point for 100 gold per level (paid from carried gold, then the bank). */
    fun reset(state: GameWorldState): GameWorldState {
        val spent = TalentTrees.pointsSpent(state.npcProgress, state.vocation)
        if (spent == 0) return state.addLogInternal("You have no talents to reset.")
        val cost = TalentTrees.respecCost(state.level)
        if (state.gold + state.bankGold < cost) return state.addLogInternal("Resetting talents costs $cost gold. You don't have enough.")
        val fromCarried = minOf(state.gold.toLong(), cost)
        val fromBank = cost - fromCarried
        val progress = state.npcProgress.filterKeys { !it.startsWith("talent:") }
        val next = state.copy(npcProgress = progress, gold = state.gold - fromCarried.toInt(), bankGold = state.bankGold - fromBank)
        return next.copy(hp = next.hp.coerceAtMost(next.effectiveMaxHp()))
            .addLogInternal("Talents reset for $cost gold. $spent points refunded.")
    }
}
