package com.example.game.engine

import com.example.game.model.FloatingTextKind
import com.example.game.model.GameWorldState
import com.example.game.model.ItemCategory
import com.example.game.multiplayer.PlayerActionState
import com.example.game.model.PlayerSkills
import com.example.game.model.ProjectileKind
import com.example.game.model.SkillType
import com.example.game.model.TalentEffect
import com.example.game.model.talentBonus
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Training dummies: straw targets in every town's safe zone. Tap one within weapon range and your
 * hero keeps attacking it, training the skill of the equipped weapon (sword/axe/club, distance or
 * magic) at half the normal rate. No XP, no loot, no damage back; arrows are not used up, but wands
 * still spend mana. Training stops when you attack a monster, change floor or walk out of range.
 */
object TrainingDummies {
    const val SKILL_RATE = 0.5

    /** Two dummies per town, side by side (x, y) and (x + 2, y). */
    private val yards: List<Pair<Int, Int>> = listOf(
        1347 to 567,   // Rookvale (West Garden Courtyard)
        1041 to 584, 538 to 589, 358 to 553, 951 to 985, 366 to 781, 315 to 905,
        1395 to 195, 1268 to 251, 380 to 249, 894 to 239, 1454 to 941
    )
    val all: List<Pair<Int, Int>> = yards.flatMap { (x, y) -> listOf(x to y, x + 2 to y) }
    private val set = all.toHashSet()

    fun isDummy(x: Int, y: Int): Boolean = (x to y) in set

    private fun rangeFor(state: GameWorldState): Int = state.equipment.weaponDef()?.range?.coerceAtLeast(1) ?: 1

    /** Tap on a dummy: start training if in range (the caller walks the hero closer otherwise). */
    fun canTrainFrom(state: GameWorldState, x: Int, y: Int): Boolean =
        maxOf(kotlin.math.abs(state.playerX - x), kotlin.math.abs(state.playerY - y)) <= rangeFor(state)

    fun start(state: GameWorldState, x: Int, y: Int): GameWorldState =
        state.copy(trainingDummy = x to y, targetMonsterId = null, walkPath = emptyList(), autoFollowTarget = false)
            .addLogInternal("You start training on the dummy (half skill gain, no XP). Attack a monster or walk away to stop.")

    private fun stop(state: GameWorldState, why: String?): GameWorldState {
        val s = state.copy(trainingDummy = null)
        return if (why != null) s.addLogInternal(why) else s
    }

    /** Called from the attack sub-tick; returns null when the hero isn't training. */
    fun tick(state: GameWorldState, nowMs: Long): GameWorldState? {
        val (dx, dy) = state.trainingDummy ?: return null
        if (state.floor != 0 || !isDummy(dx, dy)) return stop(state, null)
        if (state.targetMonsterId != null) return stop(state, null)
        if (!canTrainFrom(state, dx, dy)) return stop(state, "You stop training.")
        val weapon = state.equipment.weaponDef()
        val baseIntervalMs = weapon?.attackIntervalMs ?: 1000L
        val speedPct = state.talentBonus(TalentEffect.ATTACK_SPEED_PCT)
        val intervalMs = if (speedPct > 0.0) (baseIntervalMs / (1.0 + speedPct / 100.0)).toLong() else baseIntervalMs
        if (nowMs - state.lastPlayerAttackMs < intervalMs) return state

        var s = state.copy(lastPlayerAttackMs = nowMs, playerFacing = GameEngine.directionToward(state.playerX, state.playerY, dx, dy))
        val atk = (weapon?.attack ?: 6) + s.level * 0.6
        val shown: Int
        when (weapon?.category) {
            ItemCategory.WEAPON_WAND -> {
                val cost = s.effectiveManaCost(weapon.manaCost)
                if (s.mp < cost) return stop(s, "Out of mana: training stopped. Drink a mana potion or rest in the safe zone.")
                s = s.copy(mp = s.mp - cost)
                s = GameEngine.awardMagicXpFromMana(s, (cost * SKILL_RATE).roundToInt().coerceAtLeast(1), nowMs)
                shown = (atk * s.magicSkillMultiplier() * Random.nextDouble(0.85, 1.18)).roundToInt()
                s = s.addProjectileInternal(s.floor, s.playerX.toFloat(), s.playerY.toFloat(), dx.toFloat(), dy.toFloat(), ProjectileKind.ENERGY_BOLT, nowMs)
                    .queuePlayerFx(null, null, PlayerActionState.CASTING)
            }
            ItemCategory.WEAPON_DISTANCE -> {
                s = GameEngine.advanceSkillPublic(s, SkillType.DISTANCE, 3.0 * SKILL_RATE, nowMs)
                shown = (atk * s.attackSkillMultiplier(s.skills.distance.level) * Random.nextDouble(0.8, 1.2)).roundToInt()
                s = s.addProjectileInternal(s.floor, s.playerX.toFloat(), s.playerY.toFloat(), dx.toFloat(), dy.toFloat(), ProjectileKind.ARROW, nowMs)
                    .queuePlayerFx(null, null, PlayerActionState.ATTACKING)
            }
            else -> {
                val type = if (weapon == null) SkillType.FIST else PlayerSkills.meleeSkillTypeForWeapon(weapon.id)
                s = GameEngine.advanceSkillPublic(s, type, (if (weapon == null) 1.5 else 3.2) * SKILL_RATE, nowMs)
                shown = (atk * s.attackSkillMultiplier(s.skills.levelFor(type)) * Random.nextDouble(0.8, 1.2)).roundToInt()
                s = s.queuePlayerFx(null, null, PlayerActionState.ATTACKING)
            }
        }
        return s.addFloatingInternal(0, dx.toFloat(), dy.toFloat() - 0.5f, "$shown", FloatingTextKind.DAMAGE_MONSTER, nowMs)
    }
}
