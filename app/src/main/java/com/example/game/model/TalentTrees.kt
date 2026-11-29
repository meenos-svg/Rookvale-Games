package com.example.game.model

/**
 * Skill trees for the three Oracle promotions (Knight, Paladin, Mage).
 *
 * - Points: one talent point for every level after the promotion at Lv 20 (Lv 39 = 19, Lv 75 = 55).
 * - Each class has 3 branches of 7 talents (ranks 5 / 3 / 3 / 2 / 1 / 3 / 3 = 20 points per branch,
 *   60 per tree), so even a Lv 75 hero can't take everything.
 * - Deeper talents unlock after spending points in the same branch (0 / 3 / 6 / 9 / 12 / 13 / 16).
 * - Learned ranks are saved in `npcProgress` under `talent:<id>`, so no new save columns are needed.
 * - A respec refunds every point for 100 gold per character level.
 */
enum class TalentEffect(val label: String, val suffix: String) {
    HP_PCT("Max HP", "%"),
    ARMOR("Armor", ""),
    MELEE_DMG_PCT("Melee damage", "%"),
    DISTANCE_DMG_PCT("Distance damage", "%"),
    MAGIC_DMG_PCT("Magic damage", "%"),
    ATTACK_SPEED_PCT("Attack speed", "%"),
    CRIT_CHANCE_PCT("Critical hit chance", "%"),
    LIFESTEAL_PCT("Life steal", "%"),
    PROC_CHANCE_PCT("Special effect chance", "%"),
    PROC_POWER_PCT("Special effect power", "%"),
    PROC_TARGETS("Special effect targets", ""),
    MANA_COST_PCT("Mana cost reduction", "%"),
    HIT_CHANCE_PCT("Distance hit chance", "%"),
    HEAL_PCT("Healing", "%"),
    AMMO_SAVE_PCT("Chance to save ammo", "%")
}

data class TalentBonus(val effect: TalentEffect, val perRank: Double)

data class Talent(
    val id: String,
    val name: String,
    val tier: Int,
    val maxRanks: Int,
    val bonuses: List<TalentBonus>,
    val flavor: String
) {
    /** Plain-language summary of what [ranks] ranks give, e.g. "+6% Max HP". */
    fun describe(ranks: Int): String = bonuses.joinToString(", ") { b ->
        val v = b.perRank * ranks
        val num = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)
        "+$num${b.effect.suffix} ${b.effect.label}"
    }
}

data class TalentBranch(val id: String, val name: String, val theme: String, val talents: List<Talent>)

data class TalentTree(val vocation: Vocation, val title: String, val branches: List<TalentBranch>)

object TalentTrees {
    const val LEVELS_PER_POINT = 1
    const val RESPEC_GOLD_PER_LEVEL = 100L
    private const val KEY_PREFIX = "talent:"

    /** Points that must already be spent in a branch before a talent of each tier can be learned. */
    val TIER_UNLOCK_POINTS = intArrayOf(0, 3, 6, 9, 12, 13, 16)

    private fun t(id: String, name: String, tier: Int, ranks: Int, flavor: String, vararg bonuses: Pair<TalentEffect, Double>) =
        Talent(id, name, tier, ranks, bonuses.map { TalentBonus(it.first, it.second) }, flavor)

    private val E = TalentEffect.entries.associateBy { it.name }
    private fun e(name: String) = E.getValue(name)

    val knight = TalentTree(
        Vocation.KNIGHT, "Vanguard of Steel",
        listOf(
            TalentBranch(
                "k_bulwark", "Bulwark", "Stand firm and outlast anything",
                listOf(
                    t("k_iron_hide", "Iron Hide", 0, 5, "Toughened skin under the plate.", e("ARMOR") to 1.0),
                    t("k_stalwart", "Stalwart", 1, 3, "A body built for the front line.", e("HP_PCT") to 3.0),
                    t("k_shield_wall", "Shield Wall", 2, 3, "Brace behind steel.", e("ARMOR") to 2.0),
                    t("k_second_wind", "Second Wind", 3, 2, "Every blow you land keeps you standing.", e("LIFESTEAL_PCT") to 1.5),
                    t("k_unbreakable", "Unbreakable", 4, 1, "Capstone: nothing gets through.", e("HP_PCT") to 10.0, e("ARMOR") to 4.0),
                    t("k_iron_will", "Iron Will", 5, 3, "Mastery: endure what would fell others.", e("HP_PCT") to 2.0),
                    t("k_bastion", "Bastion", 6, 3, "Mastery: a wall that walks.", e("ARMOR") to 1.0)
                )
            ),
            TalentBranch(
                "k_warmonger", "Warmonger", "Hit harder and faster",
                listOf(
                    t("k_brutal_strikes", "Brutal Strikes", 0, 5, "Put your weight behind every swing.", e("MELEE_DMG_PCT") to 1.5),
                    t("k_battle_rhythm", "Battle Rhythm", 1, 3, "Find the beat of the fight.", e("ATTACK_SPEED_PCT") to 3.0),
                    t("k_executioner", "Executioner", 2, 3, "Strike where armor is thin.", e("CRIT_CHANCE_PCT") to 3.0),
                    t("k_bloodthirst", "Bloodthirst", 3, 2, "Drink the strength of the fallen.", e("LIFESTEAL_PCT") to 2.0),
                    t("k_berserker", "Berserker", 4, 1, "Capstone: an unstoppable storm of steel.", e("MELEE_DMG_PCT") to 7.0, e("ATTACK_SPEED_PCT") to 5.0),
                    t("k_relentless", "Relentless", 5, 3, "Mastery: never stop swinging.", e("ATTACK_SPEED_PCT") to 1.5),
                    t("k_deep_wounds", "Deep Wounds", 6, 3, "Mastery: every crit cuts deeper.", e("CRIT_CHANCE_PCT") to 1.5)
                )
            ),
            TalentBranch(
                "k_warlord", "Warlord", "Empower your weapons' special effects",
                listOf(
                    t("k_weapon_mastery", "Weapon Mastery", 0, 5, "Your gear answers to you.", e("PROC_CHANCE_PCT") to 1.0),
                    t("k_sweeping_blows", "Sweeping Blows", 1, 3, "Wide arcs that catch the crowd.", e("PROC_POWER_PCT") to 8.0),
                    t("k_war_cry", "War Cry", 2, 3, "Fury that sharpens every edge.", e("MELEE_DMG_PCT") to 2.0),
                    t("k_cleave", "Cleave", 3, 2, "One swing, many foes.", e("PROC_TARGETS") to 1.0),
                    t("k_warlord_cap", "Warlord", 4, 1, "Capstone: your weapon's power unleashed.", e("PROC_CHANCE_PCT") to 3.0, e("PROC_POWER_PCT") to 10.0),
                    t("k_battle_standard", "Battle Standard", 5, 3, "Mastery: your gear burns brighter.", e("PROC_POWER_PCT") to 4.0),
                    t("k_overwhelm", "Overwhelm", 6, 3, "Mastery: effects that never let up.", e("PROC_CHANCE_PCT") to 1.0)
                )
            )
        )
    )

    val paladin = TalentTree(
        Vocation.PALADIN, "Sacred Marksman",
        listOf(
            TalentBranch(
                "p_deadeye", "Deadeye", "Precise, deadly shots",
                listOf(
                    t("p_steady_aim", "Steady Aim", 0, 5, "Breathe out, then loose.", e("HIT_CHANCE_PCT") to 1.5),
                    t("p_piercing_shots", "Piercing Shots", 1, 3, "Heads that punch through plate.", e("DISTANCE_DMG_PCT") to 3.0),
                    t("p_rapid_fire", "Rapid Fire", 2, 3, "Nock, draw, loose, again.", e("ATTACK_SPEED_PCT") to 3.0),
                    t("p_headhunter", "Headhunter", 3, 2, "Aim for the weak spot.", e("CRIT_CHANCE_PCT") to 4.0),
                    t("p_deadeye_cap", "Deadeye", 4, 1, "Capstone: every shot counts.", e("DISTANCE_DMG_PCT") to 10.0, e("CRIT_CHANCE_PCT") to 5.0),
                    t("p_eagle_eye", "Eagle Eye", 5, 3, "Mastery: nothing escapes your sight.", e("HIT_CHANCE_PCT") to 1.0),
                    t("p_kill_shot", "Kill Shot", 6, 3, "Mastery: the final arrow.", e("DISTANCE_DMG_PCT") to 1.5)
                )
            ),
            TalentBranch(
                "p_warden", "Holy Warden", "Holy armor and healing",
                listOf(
                    t("p_blessed_mail", "Blessed Mail", 0, 5, "Mail sanctified at the temple.", e("ARMOR") to 1.0),
                    t("p_sacred_vigor", "Sacred Vigor", 1, 3, "Faith that hardens the body.", e("HP_PCT") to 3.0),
                    t("p_healing_light", "Healing Light", 2, 3, "Your healing runes shine brighter.", e("HEAL_PCT") to 8.0),
                    t("p_radiant_ward", "Radiant Ward", 3, 2, "A halo that turns blades.", e("ARMOR") to 2.0),
                    t("p_templar", "Templar", 4, 1, "Capstone: the light protects its own.", e("HP_PCT") to 8.0, e("HEAL_PCT") to 15.0),
                    t("p_devotion", "Devotion", 5, 3, "Mastery: faith that mends.", e("HEAL_PCT") to 4.0),
                    t("p_aegis_of_faith", "Aegis of Faith", 6, 3, "Mastery: the light as a shield.", e("ARMOR") to 1.0)
                )
            ),
            TalentBranch(
                "p_quartermaster", "Quartermaster", "Ammo, volleys and special effects",
                listOf(
                    t("p_thrifty_quiver", "Thrifty Quiver", 0, 5, "Recover shafts after the fight.", e("AMMO_SAVE_PCT") to 4.0),
                    t("p_volley", "Volley", 1, 3, "Your gear's effects trigger more often.", e("PROC_CHANCE_PCT") to 1.0),
                    t("p_burning_tips", "Burning Tips", 2, 3, "Pitch-soaked heads that flare on impact.", e("PROC_POWER_PCT") to 8.0),
                    t("p_spread_shot", "Spread Shot", 3, 2, "Effects spill onto more foes.", e("PROC_TARGETS") to 1.0),
                    t("p_storm_of_arrows", "Storm of Arrows", 4, 1, "Capstone: blot out the sun.", e("PROC_CHANCE_PCT") to 4.0, e("ATTACK_SPEED_PCT") to 5.0),
                    t("p_fletchers_eye", "Fletcher's Eye", 5, 3, "Mastery: waste not a single shaft.", e("AMMO_SAVE_PCT") to 4.0),
                    t("p_barrage", "Barrage", 6, 3, "Mastery: loose faster than they can close.", e("ATTACK_SPEED_PCT") to 1.5)
                )
            )
        )
    )

    val mage = TalentTree(
        Vocation.MAGE, "Arcane Runecaster",
        listOf(
            TalentBranch(
                "m_destruction", "Destruction", "Raw spell damage",
                listOf(
                    t("m_arcane_focus", "Arcane Focus", 0, 5, "Narrow the will, sharpen the bolt.", e("MAGIC_DMG_PCT") to 1.5),
                    t("m_overload", "Overload", 1, 3, "Push past the safe limit.", e("CRIT_CHANCE_PCT") to 3.0),
                    t("m_searing_power", "Searing Power", 2, 3, "Spells that burn hotter.", e("MAGIC_DMG_PCT") to 3.0),
                    t("m_chain_lightning", "Chain Lightning", 3, 2, "Effects arc between foes.", e("PROC_TARGETS") to 1.0),
                    t("m_archmage", "Archmage", 4, 1, "Capstone: mastery of destruction.", e("MAGIC_DMG_PCT") to 9.0),
                    t("m_ignition", "Ignition", 5, 3, "Mastery: effects that burn hotter.", e("PROC_POWER_PCT") to 4.0),
                    t("m_annihilation", "Annihilation", 6, 3, "Mastery: power beyond the archmage.", e("MAGIC_DMG_PCT") to 1.5)
                )
            ),
            TalentBranch(
                "m_weaving", "Mana Weaving", "Cast cheaper and faster",
                listOf(
                    t("m_efficient_casting", "Efficient Casting", 0, 5, "Waste nothing.", e("MANA_COST_PCT") to 3.0),
                    t("m_swift_incantation", "Swift Incantation", 1, 3, "Words that come quicker.", e("ATTACK_SPEED_PCT") to 3.0),
                    t("m_mana_shield", "Mana Shield", 2, 3, "A shimmer that blunts blows.", e("ARMOR") to 2.0),
                    t("m_soul_siphon", "Soul Siphon", 3, 2, "Draw life from your targets.", e("LIFESTEAL_PCT") to 2.0),
                    t("m_ley_line", "Ley Line", 4, 1, "Capstone: tap the world's own mana.", e("MANA_COST_PCT") to 10.0, e("ATTACK_SPEED_PCT") to 5.0),
                    t("m_clarity", "Clarity", 5, 3, "Mastery: a mind like still water.", e("MANA_COST_PCT") to 2.0),
                    t("m_flow", "Flow", 6, 3, "Mastery: spell follows spell.", e("ATTACK_SPEED_PCT") to 1.5)
                )
            ),
            TalentBranch(
                "m_restoration", "Restoration", "Healing and resilience",
                listOf(
                    t("m_mending", "Mending", 0, 5, "Your healing runes knit wounds faster.", e("HEAL_PCT") to 6.0),
                    t("m_arcane_vigor", "Arcane Vigor", 1, 3, "Mana that strengthens the flesh.", e("HP_PCT") to 3.0),
                    t("m_warding_glyph", "Warding Glyph", 2, 3, "Runes etched into your robes.", e("ARMOR") to 2.0),
                    t("m_spellsurge", "Spellsurge", 3, 2, "Your gear's effects trigger more often.", e("PROC_CHANCE_PCT") to 2.0),
                    t("m_lifebloom", "Lifebloom", 4, 1, "Capstone: life answers your call.", e("HEAL_PCT") to 20.0, e("HP_PCT") to 8.0),
                    t("m_renewal", "Renewal", 5, 3, "Mastery: life that keeps returning.", e("HEAL_PCT") to 4.0),
                    t("m_stoneskin", "Stoneskin", 6, 3, "Mastery: skin like granite.", e("ARMOR") to 1.0)
                )
            )
        )
    )

    val all: List<TalentTree> = listOf(knight, paladin, mage)

    fun treeFor(vocation: Vocation): TalentTree? = all.firstOrNull { it.vocation == vocation }

    private val talentIndex: Map<String, Pair<TalentTree, TalentBranch>> =
        all.flatMap { tree -> tree.branches.flatMap { b -> b.talents.map { it.id to (tree to b) } } }.toMap()

    fun talent(id: String): Talent? = talentIndex[id]?.second?.talents?.firstOrNull { it.id == id }

    fun key(talentId: String) = KEY_PREFIX + talentId

    /** Total points earned so far: one for every level after the Lv 20 promotion. Adventurers have none. */
    fun pointsEarned(level: Int, vocation: Vocation): Int =
        if (treeFor(vocation) == null) 0 else ((level - ORACLE_MIN_LEVEL) / LEVELS_PER_POINT).coerceAtLeast(0)

    fun branchMaxPoints(branch: TalentBranch): Int = branch.talents.sumOf { it.maxRanks }

    fun rank(progress: Map<String, Int>, talentId: String): Int = progress[key(talentId)] ?: 0

    fun pointsSpentInBranch(progress: Map<String, Int>, branch: TalentBranch): Int =
        branch.talents.sumOf { rank(progress, it.id) }

    fun pointsSpent(progress: Map<String, Int>, vocation: Vocation): Int =
        treeFor(vocation)?.branches?.sumOf { pointsSpentInBranch(progress, it) } ?: 0

    fun pointsAvailable(level: Int, vocation: Vocation, progress: Map<String, Int>): Int =
        (pointsEarned(level, vocation) - pointsSpent(progress, vocation)).coerceAtLeast(0)

    /** Why a rank can't be learned right now, or null if it can. */
    fun blockReason(level: Int, vocation: Vocation, progress: Map<String, Int>, talentId: String): String? {
        val tree = treeFor(vocation) ?: return "Choose a vocation at the Oracle first."
        val (owner, branch) = talentIndex[talentId] ?: return "Unknown talent."
        if (owner != tree) return "That talent belongs to another vocation."
        val talent = branch.talents.first { it.id == talentId }
        if (rank(progress, talentId) >= talent.maxRanks) return "${talent.name} is already maxed."
        val needed = TIER_UNLOCK_POINTS[talent.tier]
        val spent = pointsSpentInBranch(progress, branch)
        if (spent < needed) return "Spend $needed points in ${branch.name} first (you have $spent)."
        if (pointsAvailable(level, vocation, progress) <= 0) return "No talent points left. You earn one every level."
        return null
    }

    /** Sum of one effect across every learned talent of the hero's own tree. */
    fun bonus(vocation: Vocation, progress: Map<String, Int>, effect: TalentEffect): Double {
        val tree = treeFor(vocation) ?: return 0.0
        var total = 0.0
        for (b in tree.branches) for (t in b.talents) {
            val r = rank(progress, t.id)
            if (r == 0) continue
            for (bonus in t.bonuses) if (bonus.effect == effect) total += bonus.perRank * r
        }
        return total
    }

    fun respecCost(level: Int): Long = level * RESPEC_GOLD_PER_LEVEL
}

/** Shortcut used by the combat code: this hero's total bonus for one talent effect. */
fun GameWorldState.talentBonus(effect: TalentEffect): Double = TalentTrees.bonus(vocation, npcProgress, effect)
