package com.example.game.engine

import com.example.game.model.ExperienceChart
import com.example.game.model.FloatingTextKind
import com.example.game.model.GameWorldState
import com.example.game.model.ItemCatalog
import com.example.game.model.MonsterType

/**
 * Story quest chains for the frontier cities. Each city has a quest giver; talking to them starts the
 * chain, checks progress, hands out step rewards and moves on. Steps are either "slay N of a creature"
 * (bosses are count 1) or "bring N of an item". Progress lives in npcProgress:
 * `quest:<id>:step` (0 = not started, 1..n = current step, n+1 = finished) and `quest:<id>:kills`.
 */
data class QuestStep(
    val text: String,
    val target: MonsterType? = null,
    val itemId: String? = null,
    val count: Int,
    val gold: Int,
    val xp: Long,
    val doneLine: String
)

data class CityQuest(
    val id: String,
    val title: String,
    val giver: String,
    val minLevel: Int,
    val intro: String,
    val steps: List<QuestStep>,
    val finalRewardItemId: String,
    val outro: String
)

object CityQuests {
    private fun xpFor(level: Int, share: Double) = (ExperienceChart.xpToAdvanceFrom(level) * share).toLong()

    val jarlsSaga = CityQuest(
        id = "jarls_saga", title = "The Jarl's Saga", giver = "Jarl Eirikr", minLevel = 42,
        intro = "Jarl Eirikr: 'Frostpeak bleeds from three wounds: the quarry giants, the restless barrow and the Glacier King. Close them, and you'll have a seat at my hearth.'",
        steps = listOf(
            QuestStep("Slay 15 Grimmaw Quarrymen in the Grimmaw Quarry, south-west of the citadel.", MonsterType.GRIMMAW_QUARRYMAN, null, 15, 3500, xpFor(42, 0.5),
                "Jarl Eirikr: 'The quarry road is safe again. Now bring me iron for the new gate.'"),
            QuestStep("Bring the Jarl 6 Frost-Iron Ore for the new citadel gate.", null, "frost_iron_ore", 6, 2500, xpFor(43, 0.3),
                "Jarl Eirikr: 'Good iron. But the quarry's master still lives below.'"),
            QuestStep("Slay Kragor the Stone-Eyed in his Deep Quarry Pit.", MonsterType.KRAGOR_THE_STONE_EYED, null, 1, 7000, xpFor(46, 0.8),
                "Jarl Eirikr: 'Kragor is dust! The dead in the barrow stir, though. Lay them to rest.'"),
            QuestStep("Lay 15 Barrow Wights to rest in the Blightwood Barrow.", MonsterType.BARROW_WIGHT, null, 15, 5000, xpFor(48, 0.6),
                "Jarl Eirikr: 'The wights fall quiet. Their lord does not.'"),
            QuestStep("Destroy Lord Malgrath the Undying in the Barrow Sovereign's Tomb.", MonsterType.LORD_MALGRATH_THE_UNDYING, null, 1, 10000, xpFor(52, 0.8),
                "Jarl Eirikr: 'Malgrath is gone. One wound remains: the Glacier King on his Throne of Rime.'"),
            QuestStep("Topple Hrimgar the Glacier King in the Rimeheart Caverns.", MonsterType.HRIMGAR_THE_GLACIER_KING, null, 1, 15000, xpFor(57, 1.0),
                "Jarl Eirikr: 'The Glacier King has fallen!'")
        ),
        finalRewardItemId = "jarls_oathring",
        outro = "Jarl Eirikr: 'Take my oathring. Wherever you go, Frostpeak stands behind you.'"
    )

    val embersOfTheCrown = CityQuest(
        id = "embers_crown", title = "Embers of the Old Crown", giver = "Forgelord Varrus", minLevel = 55,
        intro = "Forgelord Varrus: 'The old crown of Ashen was forged from a sovereign's ember. Its keepers went mad and its pieces scattered. Help me gather them.'",
        steps = listOf(
            QuestStep("Slay 15 Ashborn Miners in the Cinderfall Mines, north of the Bastion.", MonsterType.ASHBORN_MINER, null, 15, 5000, xpFor(55, 0.5),
                "Forgelord Varrus: 'The mine is ours again. Bring me its cinderite.'"),
            QuestStep("Bring the Forgelord 8 Cinderite Ore from the Mines.", null, "cinderite_ore", 8, 4000, xpFor(56, 0.3),
                "Forgelord Varrus: 'Fine ore. Ordrak hoarded the first ember shard in his forge.'"),
            QuestStep("Defeat Ordrak the Molten Foreman in the Foreman's Forge.", MonsterType.ORDRAK_THE_MOLTEN_FOREMAN, null, 1, 9000, xpFor(59, 0.8),
                "Forgelord Varrus: 'The first shard! The second lies with Emberhold's buried queen.'"),
            QuestStep("Lay 15 Ashen Revenants to rest in Emberhold, the Buried City.", MonsterType.ASHEN_REVENANT, null, 15, 7000, xpFor(61, 0.6),
                "Forgelord Varrus: 'Her guards are ash. Now the queen herself.'"),
            QuestStep("Defeat Sevra the Ash-Crowned in her palace.", MonsterType.SEVRA_THE_ASH_CROWNED, null, 1, 12000, xpFor(65, 0.8),
                "Forgelord Varrus: 'Two shards! The last burns inside the Forge Titan, deep under the Caldera Foundry.'"),
            QuestStep("Defeat Vulkaris the Forge Titan in the Heart of the Crucible.", MonsterType.VULKARIS_THE_FORGE_TITAN, null, 1, 20000, xpFor(70, 1.0),
                "Forgelord Varrus: 'The crown is whole again!'")
        ),
        finalRewardItemId = "forgelords_seal",
        outro = "Forgelord Varrus: 'I cast its last spark into this seal. Wear it, champion of Ashen.'"
    )

    val all = listOf(jarlsSaga, embersOfTheCrown)

    fun forGiver(name: String): CityQuest? = all.firstOrNull { it.giver == name }

    fun stepKey(q: CityQuest) = "quest:${q.id}:step"
    fun killKey(q: CityQuest) = "quest:${q.id}:kills"

    /** 0 = not started, 1..n = working on that step, n+1 = finished. */
    fun stepNumber(state: GameWorldState, q: CityQuest): Int = state.npcProgress[stepKey(q)] ?: 0
    fun kills(state: GameWorldState, q: CityQuest): Int = state.npcProgress[killKey(q)] ?: 0
    fun isFinished(state: GameWorldState, q: CityQuest): Boolean = stepNumber(state, q) > q.steps.size
    fun currentStep(state: GameWorldState, q: CityQuest): QuestStep? = q.steps.getOrNull(stepNumber(state, q) - 1)

    /** Quests the hero is working on, for the Skills panel: title and progress text. */
    fun activeSummaries(state: GameWorldState): List<Pair<String, String>> = all.mapNotNull { q ->
        val step = currentStep(state, q) ?: return@mapNotNull null
        val prog = when {
            step.target != null -> "${kills(state, q).coerceAtMost(step.count)}/${step.count}"
            step.itemId != null -> "${state.itemCount(step.itemId).coerceAtMost(step.count)}/${step.count}"
            else -> ""
        }
        "${q.title} (${stepNumber(state, q)}/${q.steps.size})" to "${step.text} $prog — report to ${q.giver}."
    }

    fun talk(state: GameWorldState, q: CityQuest, nowMs: Long): GameWorldState {
        val step = stepNumber(state, q)
        if (step == 0) {
            if (state.level < q.minLevel) return state.addLogInternal("${q.giver}: 'Grow stronger first. Come back at level ${q.minLevel}.'")
            val first = q.steps.first()
            return state.copy(npcProgress = state.npcProgress + (stepKey(q) to 1) + (killKey(q) to 0))
                .addLogInternal(q.intro)
                .addLogInternal("Quest started: ${q.title}. ${first.text}")
        }
        if (isFinished(state, q)) return state.addLogInternal("${q.giver}: 'Our saga is sung in every hall, friend.'")
        val cur = q.steps[step - 1]
        var s = state
        val done = when {
            cur.target != null -> kills(s, q) >= cur.count
            cur.itemId != null -> s.itemCount(cur.itemId) >= cur.count
            else -> true
        }
        if (!done) {
            val have = if (cur.target != null) kills(s, q) else s.itemCount(cur.itemId ?: "")
            return s.addLogInternal("${q.giver}: '${cur.text}' ($have/${cur.count})")
        }
        if (cur.itemId != null) s = s.copy(backpack = GameEngine.removeItemPublic(s.backpack, cur.itemId, cur.count))
        s = s.copy(gold = s.gold + cur.gold)
        s = GameEngine.grantExperience(s, cur.xp, s.playerX.toFloat(), s.playerY.toFloat(), nowMs)
        s = s.addFloatingInternal(s.floor, s.playerX.toFloat(), s.playerY.toFloat(), "+${cur.gold} gp", FloatingTextKind.HEAL, nowMs)
            .addLogInternal(cur.doneLine)
            .addLogInternal("Quest step complete (+${cur.gold} gp, +${cur.xp} XP).")
        val next = step + 1
        s = s.copy(npcProgress = s.npcProgress + (stepKey(q) to next) + (killKey(q) to 0))
        return if (next > q.steps.size) {
            val reward = ItemCatalog.get(q.finalRewardItemId)
            s.copy(backpack = GameEngine.addItemPublic(s.backpack, reward.id, 1))
                .addLogInternal(q.outro)
                .addLogInternal("Quest complete: ${q.title}! You received the ${reward.name}.")
        } else {
            s.addLogInternal("Next: ${q.steps[next - 1].text}")
        }
    }

    /** Kill hook: advances any quest whose current step targets this creature. */
    fun onKill(state: GameWorldState, type: MonsterType): GameWorldState {
        var s = state
        for (q in all) {
            val cur = currentStep(s, q) ?: continue
            if (cur.target != type) continue
            val k = kills(s, q)
            if (k >= cur.count) continue
            s = s.copy(npcProgress = s.npcProgress + (killKey(q) to k + 1))
            if (k + 1 >= cur.count) s = s.addLogInternal("${q.title}: done! Report to ${q.giver}.")
            else if ((k + 1) % 5 == 0) s = s.addLogInternal("${q.title}: ${k + 1}/${cur.count}")
        }
        return s
    }
}
