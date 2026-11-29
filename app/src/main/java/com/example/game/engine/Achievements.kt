package com.example.game.engine

import com.example.game.model.FloatingTextKind
import com.example.game.model.GameWorldState
import com.example.game.model.MonsterType
import com.example.game.model.TalentTrees

/**
 * Achievements: long-term goals read straight from the hero's existing progress (level, kills,
 * bosses, floors visited, contracts, bestiary, quests, skills, talents). Finishing one lets you claim
 * a gold reward from the Achievements tab. Only the "claimed" mark is stored: `ach:<id>` in npcProgress.
 */
data class Achievement(
    val id: String,
    val name: String,
    val description: String,
    val category: String,
    val goal: Int,
    val gold: Int,
    val progress: (GameWorldState) -> Int
)

object Achievements {
    private fun totalKills(s: GameWorldState): Int = s.npcProgress.entries.filter { it.key.startsWith("kill_") }.sumOf { it.value }
    private fun killsOf(s: GameWorldState, t: MonsterType): Int = s.npcProgress[Bestiary.killKey(t)] ?: 0
    private fun bossesSlain(s: GameWorldState): Int = MonsterType.entries.count { it.isBoss && s.questFlags["slain_${it.name.lowercase()}"] == true }
    private fun slainAll(s: GameWorldState, vararg types: MonsterType): Int = types.count { s.questFlags["slain_${it.name.lowercase()}"] == true }
    private fun floorsVisited(s: GameWorldState): Int = s.questFlags.keys.count { it.startsWith("visited_floor_") }
    private fun bestiaryRecorded(s: GameWorldState): Int = s.npcProgress.keys.count { it.startsWith("bestiary_") }
    private fun bestWeaponSkill(s: GameWorldState): Int = listOf(s.skills.sword, s.skills.axe, s.skills.club, s.skills.distance, s.skills.magic).maxOf { it.level }

    val all: List<Achievement> = listOf(
        Achievement("lv10", "Finding Your Feet", "Reach level 10.", "Levels", 10, 500) { it.level },
        Achievement("lv20", "Ready for the Oracle", "Reach level 20.", "Levels", 20, 2_000) { it.level },
        Achievement("vocation", "Chosen Path", "Choose a vocation at the Oracle.", "Levels", 1, 1_500) { if (it.questFlags["oracle_vocation_chosen"] == true) 1 else 0 },
        Achievement("lv40", "Veteran", "Reach level 40.", "Levels", 40, 8_000) { it.level },
        Achievement("lv60", "Champion", "Reach level 60.", "Levels", 60, 20_000) { it.level },
        Achievement("lv75", "Legend of Rookvale", "Reach level 75.", "Levels", 75, 40_000) { it.level },
        Achievement("kills100", "Monster Hunter", "Slay 100 monsters.", "Hunting", 100, 1_000) { totalKills(it) },
        Achievement("kills1000", "Slayer", "Slay 1,000 monsters.", "Hunting", 1_000, 6_000) { totalKills(it) },
        Achievement("kills5000", "Scourge of Beasts", "Slay 5,000 monsters.", "Hunting", 5_000, 20_000) { totalKills(it) },
        Achievement("yetis", "Yeti Tamer", "Slay 100 Yeti Ravagers.", "Hunting", 100, 6_000) { killsOf(it, MonsterType.YETI_RAVAGER) },
        Achievement("hounds", "Kennel Keeper", "Slay 100 Smolder Hounds.", "Hunting", 100, 8_000) { killsOf(it, MonsterType.SMOLDER_HOUND) },
        Achievement("bosses5", "Boss Hunter", "Slay 5 different bosses.", "Bosses", 5, 5_000) { bossesSlain(it) },
        Achievement("bosses15", "Kingslayer", "Slay 15 different bosses.", "Bosses", 15, 20_000) { bossesSlain(it) },
        Achievement("frostbane", "Frostpeak's Bane", "Slay Kragor, Malgrath and Hrimgar.", "Bosses", 3, 12_000) {
            slainAll(it, MonsterType.KRAGOR_THE_STONE_EYED, MonsterType.LORD_MALGRATH_THE_UNDYING, MonsterType.HRIMGAR_THE_GLACIER_KING)
        },
        Achievement("ashenbane", "Ashen Conqueror", "Slay Ordrak, Sevra, Vulkaris and Ignivar.", "Bosses", 4, 25_000) {
            slainAll(it, MonsterType.ORDRAK_THE_MOLTEN_FOREMAN, MonsterType.SEVRA_THE_ASH_CROWNED, MonsterType.VULKARIS_THE_FORGE_TITAN, MonsterType.IGNIVAR_ASH_WING_WYRM)
        },
        Achievement("floors5", "Delver", "Enter 5 different dungeon floors.", "Exploring", 5, 1_500) { floorsVisited(it) },
        Achievement("floors15", "Deep Delver", "Enter 15 different dungeon floors.", "Exploring", 15, 6_000) { floorsVisited(it) },
        Achievement("floors25", "Cartographer", "Enter 25 different dungeon floors.", "Exploring", 25, 15_000) { floorsVisited(it) },
        Achievement("contracts10", "For Hire", "Complete 10 hunt contracts.", "Quests", 10, 3_000) { NpcInteractions.huntsCompleted(it) },
        Achievement("contracts50", "Bounty Legend", "Complete 50 hunt contracts.", "Quests", 50, 15_000) { NpcInteractions.huntsCompleted(it) },
        Achievement("saint", "Keeper of the Vigil", "Finish The Drowned Saint's Vigil.", "Quests", 1, 2_500) { if (CityQuests.isFinished(it, CityQuests.saintsVigil)) 1 else 0 },
        Achievement("sunking", "Relic Bearer", "Finish The Sun King's Tomb.", "Quests", 1, 3_500) { if (CityQuests.isFinished(it, CityQuests.sunKingsTomb)) 1 else 0 },
        Achievement("jarl", "Saga of the North", "Finish The Jarl's Saga.", "Quests", 1, 5_000) { if (CityQuests.isFinished(it, CityQuests.jarlsSaga)) 1 else 0 },
        Achievement("crown", "Keeper of the Crown", "Finish Embers of the Old Crown.", "Quests", 1, 8_000) { if (CityQuests.isFinished(it, CityQuests.embersOfTheCrown)) 1 else 0 },
        Achievement("bestiary10", "Naturalist", "Record 10 bestiary entries with Sage Ilsa.", "Lore", 10, 3_000) { bestiaryRecorded(it) },
        Achievement("bestiary30", "Monster Scholar", "Record 30 bestiary entries.", "Lore", 30, 12_000) { bestiaryRecorded(it) },
        Achievement("fishing50", "Master Angler", "Reach Fishing 50.", "Skills", 50, 6_000) { it.skills.fishing.level },
        Achievement("mining50", "Master Miner", "Reach Mining 50.", "Skills", 50, 6_000) { it.skills.mining.level },
        Achievement("weapon60", "Weapon Master", "Reach 60 in Sword, Axe, Club, Distance or Magic.", "Skills", 60, 12_000) { bestWeaponSkill(it) },
        Achievement("talents", "Fully Trained", "Spend 55 talent points.", "Skills", 55, 15_000) { TalentTrees.pointsSpent(it.npcProgress, it.vocation) }
    )

    fun key(a: Achievement) = "ach:${a.id}"
    fun progress(state: GameWorldState, a: Achievement): Int = a.progress(state).coerceIn(0, a.goal)
    fun isDone(state: GameWorldState, a: Achievement): Boolean = a.progress(state) >= a.goal
    fun isClaimed(state: GameWorldState, a: Achievement): Boolean = (state.npcProgress[key(a)] ?: 0) > 0
    fun claimable(state: GameWorldState): List<Achievement> = all.filter { isDone(state, it) && !isClaimed(state, it) }
    fun claimedCount(state: GameWorldState): Int = all.count { isClaimed(state, it) }

    /** Logs a one-time "unlocked" message for anything newly finished. Called after kills. */
    fun announceNew(state: GameWorldState): GameWorldState {
        var s = state
        for (a in all) {
            val seenKey = "achn:${a.id}"
            if (s.npcProgress.containsKey(seenKey) || isClaimed(s, a) || !isDone(s, a)) continue
            s = s.copy(npcProgress = s.npcProgress + (seenKey to 1))
                .addLogInternal("🏆 Achievement unlocked: ${a.name}! Claim ${a.gold} gp in Skills ▸ Feats.")
        }
        return s
    }

    fun handleAction(state: GameWorldState, cmd: String, arg: String): GameWorldState? =
        if (cmd == "ach_claim") claim(state, arg) else null

    fun claim(state: GameWorldState, id: String): GameWorldState {
        val a = all.firstOrNull { it.id == id } ?: return state
        if (isClaimed(state, a)) return state
        if (!isDone(state, a)) return state.addLogInternal("${a.name}: ${progress(state, a)}/${a.goal}. Keep going!")
        return state.copy(gold = state.gold + a.gold, npcProgress = state.npcProgress + (key(a) to 1))
            .addFloatingInternal(state.floor, state.playerX.toFloat(), state.playerY.toFloat(), "+${a.gold} gp", FloatingTextKind.HEAL, System.currentTimeMillis())
            .addLogInternal("Achievement claimed: ${a.name}! (+${a.gold} gp)")
    }
}
