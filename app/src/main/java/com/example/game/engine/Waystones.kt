package com.example.game.engine

import com.example.game.model.ActivePanel
import com.example.game.model.FloatingTextKind
import com.example.game.model.GameWorldState

/**
 * Waystones: a glowing travel stone in every town. Touching one unlocks it for good; from any
 * unlocked waystone you can travel to any other unlocked one for a small fee
 * (100 gold + 10 per character level). Unlocks are stored in npcProgress as `waystone:<id>`.
 */
data class Waystone(val id: String, val town: String, val x: Int, val y: Int)

object Waystones {
    val all: List<Waystone> = listOf(
        Waystone("rookvale", "Rookvale City", 1361, 581),
        Waystone("spirewood", "Spirewood Crossing", 1037, 586),
        Waystone("mirewatch", "Mirewatch", 534, 587),
        Waystone("boghollow", "Boghollow", 354, 554),
        Waystone("sunleaf", "Sunleaf Village", 955, 989),
        Waystone("sunspire", "Sunspire", 370, 785),
        Waystone("scorchwind", "Scorchwind Camp", 311, 905),
        Waystone("frostpeak", "Frostpeak", 1393, 199),
        Waystone("boreal", "Boreal Watch", 1264, 251),
        Waystone("ashen", "Ashen Bastion", 380, 253),
        Waystone("duskport", "Duskport Keep", 896, 243),
        Waystone("emberwatch", "Ember Watch", 1454, 945)
    )
    private val byCoord = all.associateBy { it.x to it.y }

    fun at(x: Int, y: Int): Waystone? = byCoord[x to y]
    fun key(w: Waystone) = "waystone:${w.id}"
    fun isUnlocked(state: GameWorldState, w: Waystone): Boolean =
        w.id == "rookvale" || (state.npcProgress[key(w)] ?: 0) > 0
    fun unlocked(state: GameWorldState): List<Waystone> = all.filter { isUnlocked(state, it) }
    fun fee(level: Int): Int = 100 + level.coerceAtLeast(1) * 10

    /** The waystone the hero is standing next to, if any. */
    fun nearby(state: GameWorldState): Waystone? =
        if (state.floor != 0) null else all.firstOrNull { maxOf(kotlin.math.abs(it.x - state.playerX), kotlin.math.abs(it.y - state.playerY)) <= 2 }

    /** Tapping a waystone up close: unlock it and open the travel list. */
    fun touch(state: GameWorldState, w: Waystone, nowMs: Long): GameWorldState {
        var s = state.copy(activePanel = ActivePanel.WAYSTONE, walkPath = emptyList())
        if (!isUnlocked(s, w)) {
            s = s.copy(npcProgress = s.npcProgress + (key(w) to 1))
                .addFloatingInternal(0, w.x.toFloat(), w.y.toFloat() - 0.6f, "WAYSTONE!", FloatingTextKind.SKILL_UP, nowMs)
                .addLogInternal("The ${w.town} waystone hums awake. You can now travel here from any waystone.")
        } else {
            s = s.addLogInternal("${w.town} waystone: choose where to travel (${fee(s.level)} gold).")
        }
        return s
    }

    fun handleAction(state: GameWorldState, cmd: String, arg: String, nowMs: Long): GameWorldState? =
        if (cmd == "waystone_travel") travel(state, arg, nowMs) else null

    fun travel(state: GameWorldState, destId: String, nowMs: Long): GameWorldState {
        val here = nearby(state) ?: return state.addLogInternal("You must stand at a waystone to travel.")
        val dest = all.firstOrNull { it.id == destId } ?: return state
        if (dest == here) return state.addLogInternal("You are already at the ${dest.town} waystone.")
        if (!isUnlocked(state, dest)) return state.addLogInternal("Touch the ${dest.town} waystone first to unlock it.")
        val price = fee(state.level)
        if (state.gold < price) return state.addLogInternal("Travelling costs $price gold (carried). You have ${state.gold}.")
        val moved = GameEngine.relocatePlayer(state.copy(gold = state.gold - price), 0, dest.x, dest.y + 1, nowMs)
        return moved.copy(activePanel = ActivePanel.NONE)
            .addFloatingInternal(0, moved.playerX.toFloat(), moved.playerY.toFloat(), "WHOOSH!", FloatingTextKind.SKILL_UP, nowMs)
            .addLogInternal("The waystone carries you to ${dest.town} (-$price gold).")
    }
}
