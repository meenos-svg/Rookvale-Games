package com.example.game.model

/**
 * The experience chart: the total XP needed to reach each level.
 *
 * Uses the classic MMO curve, total XP = 50/3 x (L^3 - 6L^2 + 17L - 12), so every level needs a
 * bit more than the last:
 *   Lv 2: 100      Lv 10: 9,300      Lv 20: 98,800      Lv 30: 368,300
 *   Lv 40: 917,800  Lv 50: 1,847,300  Lv 60: 3,256,800  Lv 75: 6,489,800
 * (At about 2-4k XP per same-level kill late on, that is roughly 15 kills per level at Lv 10,
 * 25-30 at Lv 20 and 50-60 at Lv 50-75.)
 */
object ExperienceChart {
    fun totalXpForLevel(level: Int): Long {
        if (level <= 1) return 0L
        val l = level.toLong()
        return 50L * (l * l * l - 6L * l * l + 17L * l - 12L) / 3L
    }

    /** XP needed to go from [level] to the next one. */
    fun xpToAdvanceFrom(level: Int): Long = totalXpForLevel(level + 1) - totalXpForLevel(level)

    /** Highest level reached with [xp] total experience. */
    fun levelForXp(xp: Long): Int {
        var lvl = 1
        while (totalXpForLevel(lvl + 1) <= xp) lvl++
        return lvl
    }

    /** Rows for the in-game chart: every level up to [maxLevel]. */
    fun rows(maxLevel: Int = 80): List<Triple<Int, Long, Long>> =
        (1..maxLevel).map { Triple(it, totalXpForLevel(it), xpToAdvanceFrom(it)) }
}
