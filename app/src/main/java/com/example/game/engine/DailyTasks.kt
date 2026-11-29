package com.example.game.engine

import com.example.game.model.ExperienceChart
import com.example.game.model.FloatingTextKind
import com.example.game.model.GameWorldState

/**
 * Three small tasks that refresh every day (UTC midnight), the same set for everyone:
 *  1. Slay a number of monsters near your level (no lower than 8 levels below you).
 *  2. Slay any of today's featured creatures (the town criers announce them).
 *  3. A rotating side task: catch fish, mine ore, finish a hunt contract or slay a boss.
 * Each pays gold and XP scaled to the hero's level; finishing all three pays a bonus.
 * Counters live in npcProgress (`daily:day`, `daily:c0..2`, `daily:k0..2`, `daily:bonus`).
 */
enum class DailyKind { KILL_NEAR_LEVEL, KILL_FEATURED, FISH, MINE, CONTRACT, BOSS }

data class DailyTask(val index: Int, val kind: DailyKind, val goal: Int, val text: String)

object DailyTasks {
    const val LEVEL_WINDOW = 8
    private const val DAY_KEY = "daily:day"
    private const val BONUS_KEY = "daily:bonus"

    fun day(wallClockMs: Long): Long = wallClockMs / TownCrier.DAY_MS

    fun tasksFor(day: Long): List<DailyTask> {
        val h = VendorCatalog.positiveHash(day, 977L)
        val killGoal = listOf(30, 40, 50)[h % 3]
        val featuredGoal = listOf(10, 15, 20)[(h / 3) % 3]
        val side = when ((h / 9) % 4) {
            0 -> DailyTask(2, DailyKind.FISH, 10, "Catch 10 fish")
            1 -> DailyTask(2, DailyKind.MINE, 15, "Mine 15 times")
            2 -> DailyTask(2, DailyKind.CONTRACT, 1, "Finish a hunt contract")
            else -> DailyTask(2, DailyKind.BOSS, 1, "Slay any boss")
        }
        return listOf(
            DailyTask(0, DailyKind.KILL_NEAR_LEVEL, killGoal, "Slay $killGoal monsters near your level"),
            DailyTask(1, DailyKind.KILL_FEATURED, featuredGoal, "Slay $featuredGoal of today's featured creatures"),
            side
        )
    }

    /** Progress map with yesterday's counters dropped. */
    private fun fresh(state: GameWorldState, wallClockMs: Long): Map<String, Int> {
        val today = day(wallClockMs).toInt()
        return if (state.npcProgress[DAY_KEY] == today) state.npcProgress
        else state.npcProgress.filterKeys { !it.startsWith("daily:") } + (DAY_KEY to today)
    }

    fun progress(state: GameWorldState, task: DailyTask, wallClockMs: Long): Int =
        if (state.npcProgress[DAY_KEY] != day(wallClockMs).toInt()) 0 else (state.npcProgress["daily:c${task.index}"] ?: 0).coerceAtMost(task.goal)

    fun isClaimed(state: GameWorldState, task: DailyTask, wallClockMs: Long): Boolean =
        state.npcProgress[DAY_KEY] == day(wallClockMs).toInt() && (state.npcProgress["daily:k${task.index}"] ?: 0) > 0

    fun goldFor(level: Int): Int = 40 * level.coerceAtLeast(1)
    fun xpFor(level: Int): Long = (ExperienceChart.xpToAdvanceFrom(level.coerceAtLeast(1)) * 0.20).toLong()

    fun claimableCount(state: GameWorldState, wallClockMs: Long): Int =
        tasksFor(day(wallClockMs)).count { progress(state, it, wallClockMs) >= it.goal && !isClaimed(state, it, wallClockMs) }

    private fun bump(state: GameWorldState, kind: DailyKind, wallClockMs: Long, amount: Int = 1): GameWorldState {
        val task = tasksFor(day(wallClockMs)).firstOrNull { it.kind == kind } ?: return state
        var p = fresh(state, wallClockMs)
        val key = "daily:c${task.index}"
        val before = p[key] ?: 0
        if (before >= task.goal) return state.copy(npcProgress = p)
        val after = (before + amount).coerceAtMost(task.goal)
        p = p + (key to after)
        var s = state.copy(npcProgress = p)
        if (after >= task.goal) s = s.addLogInternal("Daily task done: ${task.text}! Claim it in Skills ▸ Feats.")
        return s
    }

    /** Kill hook. */
    fun onKill(state: GameWorldState, monsterLevel: Int, isBoss: Boolean, isFeatured: Boolean, wallClockMs: Long): GameWorldState {
        var s = state
        if (monsterLevel >= state.level - LEVEL_WINDOW) s = bump(s, DailyKind.KILL_NEAR_LEVEL, wallClockMs)
        if (isFeatured) s = bump(s, DailyKind.KILL_FEATURED, wallClockMs)
        if (isBoss) s = bump(s, DailyKind.BOSS, wallClockMs)
        return s
    }

    fun onFishCaught(state: GameWorldState, wallClockMs: Long = System.currentTimeMillis()) = bump(state, DailyKind.FISH, wallClockMs)
    fun onMined(state: GameWorldState, wallClockMs: Long = System.currentTimeMillis()) = bump(state, DailyKind.MINE, wallClockMs)
    fun onContractDone(state: GameWorldState, wallClockMs: Long = System.currentTimeMillis()) = bump(state, DailyKind.CONTRACT, wallClockMs)

    fun handleAction(state: GameWorldState, cmd: String, arg: String, nowMs: Long, wallClockMs: Long = System.currentTimeMillis()): GameWorldState? =
        if (cmd == "daily_claim") claim(state, arg.toIntOrNull() ?: -1, nowMs, wallClockMs) else null

    fun claim(state: GameWorldState, index: Int, nowMs: Long, wallClockMs: Long = System.currentTimeMillis()): GameWorldState {
        val tasks = tasksFor(day(wallClockMs))
        val task = tasks.getOrNull(index) ?: return state
        if (isClaimed(state, task, wallClockMs)) return state
        if (progress(state, task, wallClockMs) < task.goal) return state.addLogInternal("${task.text}: ${progress(state, task, wallClockMs)}/${task.goal}.")
        val gold = goldFor(state.level); val xp = xpFor(state.level)
        var s = state.copy(gold = state.gold + gold, npcProgress = fresh(state, wallClockMs) + ("daily:k$index" to 1))
        s = GameEngine.grantExperience(s, xp, s.playerX.toFloat(), s.playerY.toFloat(), nowMs)
            .addFloatingInternal(s.floor, s.playerX.toFloat(), s.playerY.toFloat(), "+$gold gp", FloatingTextKind.HEAL, nowMs)
            .addLogInternal("Daily task claimed: ${task.text} (+$gold gp, +$xp XP).")
        if (tasks.all { isClaimed(s, it, wallClockMs) } && (s.npcProgress[BONUS_KEY] ?: 0) == 0) {
            val bonusGold = gold * 2; val bonusXp = xp
            s = s.copy(gold = s.gold + bonusGold, npcProgress = s.npcProgress + (BONUS_KEY to 1))
            s = GameEngine.grantExperience(s, bonusXp, s.playerX.toFloat(), s.playerY.toFloat(), nowMs)
                .addLogInternal("All three daily tasks done! Bonus +$bonusGold gp, +$bonusXp XP. New tasks tomorrow.")
        }
        return s
    }
}
