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

    val saintsVigil = CityQuest(
        id = "saints_vigil", title = "The Drowned Saint's Vigil", giver = "Abbess Morwen", minLevel = 20,
        intro = "Abbess Morwen: 'The Drowned Saint kept the marsh's evils asleep. Her vigil has lapsed and they are waking. Will you keep it for her?'",
        steps = listOf(
            QuestStep("Slay 15 Bog Hags in Murkfen Hollow, just west of Mirewatch.", MonsterType.BOG_HAG, null, 15, 900, xpFor(21, 0.5),
                "Abbess Morwen: 'The hags scatter. Bring iron so we can mend the shrine's bells.'"),
            QuestStep("Bring the Abbess 6 Bog Iron Ore for the shrine bells.", null, "bog_iron_ore", 6, 700, xpFor(22, 0.3),
                "Abbess Morwen: 'The bells ring again! Their mother still waits on her island.'"),
            QuestStep("Slay Hagmother Vessa on her moated island in Murkfen Hollow.", MonsterType.HAGMOTHER_VESSA, null, 1, 2000, xpFor(25, 0.8),
                "Abbess Morwen: 'Vessa is gone. Now the drowned vaults stir.'"),
            QuestStep("Slay 15 Mire Lurkers in the Sunken Mire Vaults.", MonsterType.MIRE_LURKER, null, 15, 1800, xpFor(27, 0.6),
                "Abbess Morwen: 'The lurkers fall back to their master in the sump.'"),
            QuestStep("Slay Miremaw the Drowned below the Mire Vaults.", MonsterType.MIREMAW_THE_DROWNED, null, 1, 3500, xpFor(30, 0.8),
                "Abbess Morwen: 'One last evil: the Sun-Fang beneath the Ziggurat.'"),
            QuestStep("Slay Xolatl the Sun-Fang beneath the Overgrown Ziggurat.", MonsterType.XOLATL_THE_SUN_FANG, null, 1, 5000, xpFor(35, 1.0),
                "Abbess Morwen: 'The marsh sleeps again!'")
        ),
        finalRewardItemId = "saints_tide_amulet",
        outro = "Abbess Morwen: 'Wear the Saint's own amulet. The tide will always carry you home.'"
    )

    val sunKingsTomb = CityQuest(
        id = "sun_kings_tomb", title = "The Sun King's Tomb", giver = "Vizier Rashid", minLevel = 30,
        intro = "Vizier Rashid: 'Pharaoh Akhet broke his oath to Sunspire and took our sun-relics into the desert. I want them back, and his allies humbled.'",
        steps = listOf(
            QuestStep("Lay 15 Sand Wraiths to rest in the Tomb of Akhet.", MonsterType.SAND_WRAITH, null, 15, 2000, xpFor(30, 0.5),
                "Vizier Rashid: 'The tomb's guards are dust. I need vesperite to forge the relic seals.'"),
            QuestStep("Bring the Vizier 6 Vesperite Ore.", null, "vesperite_ore", 6, 1500, xpFor(31, 0.3),
                "Vizier Rashid: 'Good. Now face Akhet himself in his sanctum.'"),
            QuestStep("Slay Akhet the Sand Pharaoh in the Tomb's sanctum.", MonsterType.AKHET_THE_SAND_PHARAOH, null, 1, 4000, xpFor(35, 0.8),
                "Vizier Rashid: 'The first relic! Akhet's gold paid the Gorek warband.'"),
            QuestStep("Slay 15 Gorek Raiders in the Gorek Labyrinth.", MonsterType.GOREK_RAIDER, null, 15, 3500, xpFor(37, 0.6),
                "Vizier Rashid: 'The raiders are broken. Their warden holds the second relic.'"),
            QuestStep("Slay Vaelgor the Labyrinth Warden.", MonsterType.VAELGOR_LABYRINTH_WARDEN, null, 1, 6000, xpFor(40, 0.8),
                "Vizier Rashid: 'Two relics! The last was given to the storm djinn of the Rift.'"),
            QuestStep("Slay Sirocco the Storm Djinn atop the Scorchglass Rift.", MonsterType.SIROCCO_THE_STORM_DJINN, null, 1, 9000, xpFor(45, 1.0),
                "Vizier Rashid: 'Every relic is home!'")
        ),
        finalRewardItemId = "viziers_sunstone_ring",
        outro = "Vizier Rashid: 'The Sultan grants you this sunstone ring. Sunspire's gates are always open to you.'"
    )

    val all = listOf(saintsVigil, sunKingsTomb, jarlsSaga, embersOfTheCrown)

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
