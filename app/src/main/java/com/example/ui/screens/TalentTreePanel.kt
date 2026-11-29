package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.engine.Achievements
import com.example.game.model.GameWorldState
import com.example.game.model.ORACLE_MIN_LEVEL
import com.example.game.model.Talent
import com.example.game.model.TalentBranch
import com.example.game.model.TalentTrees
import com.example.ui.theme.ExpEmerald
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.StoneBorderLight
import com.example.ui.theme.StoneElevated
import com.example.ui.theme.StoneSurface
import com.example.ui.theme.TorchGold

private val BranchColors = listOf(Color(0xFF6FA8FF), Color(0xFFFF7A4D), Color(0xFFB98CFF))

/** Skills panel with two tabs: the classic skill levels and the vocation's talent tree. */
@Composable
fun SkillsAndTalentsContent(
    state: GameWorldState,
    skills: @Composable () -> Unit,
    onAction: (String) -> Unit,
    leaderboard: com.example.game.cloud.LeaderboardUiState = com.example.game.cloud.LeaderboardUiState(),
    onLoadLeaderboard: (String) -> Unit = {}
) {
    var tab by remember { mutableIntStateOf(0) }
    val available = TalentTrees.pointsAvailable(state.level, state.vocation, state.npcProgress)
    val claimable = Achievements.claimable(state).size + com.example.game.engine.DailyTasks.claimableCount(state, System.currentTimeMillis())
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Skills", if (available > 0) "Talents ($available)" else "Talents", if (claimable > 0) "Feats ($claimable)" else "Feats").forEachIndexed { i, label ->
                val selected = tab == i
                OutlinedButton(
                    onClick = { tab = i },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) TorchGold else Color.Transparent,
                        contentColor = if (selected) ObsidianVoid else ParchmentLight
                    ),
                    border = BorderStroke(1.dp, if (((i == 1 && available > 0) || (i == 2 && claimable > 0)) && !selected) ExpEmerald else TorchGold.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag(listOf("skills_tab_skills", "skills_tab_talents", "skills_tab_feats")[i])
                ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) }
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> skills()
                1 -> TalentTreeContent(state, onAction)
                else -> AchievementsContent(state, onAction, leaderboard, onLoadLeaderboard)
            }
        }
    }
}

@Composable
fun TalentTreeContent(state: GameWorldState, onAction: (String) -> Unit) {
    val tree = TalentTrees.treeFor(state.vocation)
    if (tree == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("TALENT TREES", color = TorchGold, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Reach Level $ORACLE_MIN_LEVEL and choose Knight, Paladin or Mage at the Oracle to unlock your skill tree. " +
                    "You then earn a talent point every ${TalentTrees.LEVELS_PER_POINT} levels.",
                color = ParchmentMuted, textAlign = TextAlign.Center
            )
        }
        return
    }
    val progress = state.npcProgress
    val earned = TalentTrees.pointsEarned(state.level, state.vocation)
    val spent = TalentTrees.pointsSpent(progress, state.vocation)
    val available = (earned - spent).coerceAtLeast(0)
    var branchIdx by remember { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    val branch = tree.branches[branchIdx.coerceIn(0, tree.branches.lastIndex)]
    val accent = BranchColors[branchIdx % BranchColors.size]

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("talent_tree")) {
        item {
            Surface(color = StoneSurface, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, TorchGold.copy(alpha = 0.55f)), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${state.vocation.displayName.uppercase()} • ${tree.title}", color = TorchGold, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$available", color = if (available > 0) ExpEmerald else ParchmentMuted, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("points to spend", color = ParchmentLight, fontWeight = FontWeight.Bold)
                            val next = if (state.level < ORACLE_MIN_LEVEL) ORACLE_MIN_LEVEL + 1 else {
                                val lv = state.level + 1
                                generateSequence(lv) { it + 1 }.first { TalentTrees.pointsEarned(it, state.vocation) > earned }
                            }
                            Text("$spent spent of $earned earned • next point at Lv $next", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                tree.branches.forEachIndexed { i, b ->
                    val selected = i == branchIdx
                    val c = BranchColors[i % BranchColors.size]
                    val inBranch = TalentTrees.pointsSpentInBranch(progress, b)
                    Surface(
                        color = if (selected) c.copy(alpha = 0.22f) else StoneSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c else StoneBorderLight),
                        modifier = Modifier.weight(1f).clickable { branchIdx = i }.testTag("talent_branch_${b.id}")
                    ) {
                        Column(Modifier.padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(b.name, color = if (selected) c else ParchmentLight, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, textAlign = TextAlign.Center)
                            Text("$inBranch/14", color = ParchmentMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        item { Text(branch.theme, color = ParchmentMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 4.dp)) }
        branch.talents.forEachIndexed { idx, talent ->
            item {
                if (idx > 0) {
                    // connector line between tiers
                    Box(Modifier.fillMaxWidth().height(10.dp), contentAlignment = Alignment.Center) {
                        val lit = TalentTrees.pointsSpentInBranch(progress, branch) >= TalentTrees.TIER_UNLOCK_POINTS[talent.tier]
                        Box(Modifier.width(3.dp).height(10.dp).background(if (lit) accent else StoneBorderLight))
                    }
                }
                TalentNode(state, branch, talent, accent, available, onAction)
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            val cost = TalentTrees.respecCost(state.level)
            if (!confirmReset) {
                OutlinedButton(
                    onClick = { confirmReset = true }, enabled = spent > 0,
                    border = BorderStroke(1.dp, StoneBorderLight),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ParchmentMuted),
                    modifier = Modifier.fillMaxWidth().testTag("talent_reset")
                ) { Text("Reset talents ($cost gold)") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { confirmReset = false }, modifier = Modifier.weight(1f)) { Text("Keep") }
                    OutlinedButton(
                        onClick = { onAction("talent_reset"); confirmReset = false },
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF6B1414), contentColor = ParchmentLight),
                        modifier = Modifier.weight(1f).testTag("talent_reset_confirm")
                    ) { Text("Reset for $cost g") }
                }
            }
        }
    }
}

@Composable
private fun TalentNode(state: GameWorldState, branch: TalentBranch, talent: Talent, accent: Color, available: Int, onAction: (String) -> Unit) {
    val progress = state.npcProgress
    val rank = TalentTrees.rank(progress, talent.id)
    val spentInBranch = TalentTrees.pointsSpentInBranch(progress, branch)
    val unlocked = spentInBranch >= TalentTrees.TIER_UNLOCK_POINTS[talent.tier]
    val maxed = rank >= talent.maxRanks
    val canLearn = unlocked && !maxed && available > 0
    val capstone = talent.tier == 4
    val borderColor = when {
        maxed -> accent
        canLearn -> ExpEmerald
        rank > 0 -> accent.copy(alpha = 0.7f)
        else -> StoneBorderLight
    }
    Surface(
        color = if (unlocked) StoneElevated else StoneSurface.copy(alpha = 0.6f),
        shape = RoundedCornerShape(if (capstone) 14.dp else 8.dp),
        border = BorderStroke(if (capstone || maxed) 2.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth().testTag("talent_${talent.id}")
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            // rank pips
            Box(
                Modifier.size(42.dp).border(2.dp, if (unlocked) accent else StoneBorderLight, CircleShape)
                    .background(if (rank > 0) accent.copy(alpha = 0.25f) else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("$rank/${talent.maxRanks}", color = if (unlocked) ParchmentLight else ParchmentMuted, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    (if (capstone) "★ " else "") + talent.name,
                    color = if (unlocked) (if (capstone) TorchGold else ParchmentLight) else ParchmentMuted,
                    fontWeight = FontWeight.ExtraBold
                )
                val shown = if (rank > 0) "Now: ${talent.describe(rank)}" else "Per rank: ${talent.describe(1)}"
                Text(shown, color = if (rank > 0) accent else ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                if (!maxed && rank > 0) Text("Next: ${talent.describe(rank + 1)}", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                if (!unlocked) {
                    Text("Unlocks after ${TalentTrees.TIER_UNLOCK_POINTS[talent.tier]} points in ${branch.name}", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                } else {
                    Text(talent.flavor, color = ParchmentMuted.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.width(6.dp))
            OutlinedButton(
                onClick = { onAction("talent_learn:${talent.id}") },
                enabled = canLearn,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = if (canLearn) ExpEmerald.copy(alpha = 0.25f) else Color.Transparent, contentColor = ParchmentLight),
                border = BorderStroke(1.dp, if (canLearn) ExpEmerald else StoneBorderLight),
                modifier = Modifier.testTag("talent_learn_${talent.id}")
            ) { Text(if (maxed) "MAX" else "+1", fontWeight = FontWeight.ExtraBold) }
        }
    }
}


@Composable
fun AchievementsContent(
    state: GameWorldState,
    onAction: (String) -> Unit,
    leaderboard: com.example.game.cloud.LeaderboardUiState = com.example.game.cloud.LeaderboardUiState(),
    onLoadLeaderboard: (String) -> Unit = {}
) {
    val all = Achievements.all
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("achievements")) {
        item { DailyTasksCard(state, onAction) }
        item { LeaderboardCard(state, leaderboard, onLoadLeaderboard) }
        item {
            Text("FEATS • ${Achievements.claimedCount(state)}/${all.size} claimed", color = TorchGold, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(4.dp))
        }
        val ordered = all.sortedWith(compareBy({ !(Achievements.isDone(state, it) && !Achievements.isClaimed(state, it)) }, { Achievements.isClaimed(state, it) }))
        ordered.forEach { a ->
            item {
                val done = Achievements.isDone(state, a)
                val claimed = Achievements.isClaimed(state, a)
                val prog = Achievements.progress(state, a)
                Surface(
                    color = if (claimed) StoneSurface.copy(alpha = 0.6f) else StoneElevated,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (done && !claimed) ExpEmerald else if (claimed) TorchGold.copy(alpha = 0.5f) else StoneBorderLight),
                    modifier = Modifier.fillMaxWidth().testTag("ach_${a.id}")
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (claimed) "🏆" else if (done) "★" else "☆", fontSize = 20.sp, color = if (done) TorchGold else ParchmentMuted)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, color = if (claimed) ParchmentMuted else ParchmentLight, fontWeight = FontWeight.ExtraBold)
                            Text("${a.description} • ${a.category}", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                            if (!claimed) {
                                Spacer(Modifier.height(3.dp))
                                Box(Modifier.fillMaxWidth().height(5.dp).background(ObsidianVoid, RoundedCornerShape(3.dp))) {
                                    Box(Modifier.fillMaxWidth(prog.toFloat() / a.goal).height(5.dp).background(if (done) ExpEmerald else TorchGold.copy(alpha = 0.7f), RoundedCornerShape(3.dp)))
                                }
                                Text("$prog/${a.goal} • reward ${a.gold} gp", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (done && !claimed) {
                            Spacer(Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = { onAction("ach_claim:${a.id}") },
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = ExpEmerald.copy(alpha = 0.25f), contentColor = ParchmentLight),
                                border = BorderStroke(1.dp, ExpEmerald),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("ach_claim_${a.id}")
                            ) { Text("Claim", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun DailyTasksCard(state: GameWorldState, onAction: (String) -> Unit) {
    val daily = com.example.game.engine.DailyTasks
    val now = System.currentTimeMillis()
    val tasks = daily.tasksFor(daily.day(now))
    val hoursLeft = com.example.game.engine.TownCrier.hoursUntilTomorrow(now)
    Surface(color = StoneSurface, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, TorchGold.copy(alpha = 0.6f)), modifier = Modifier.fillMaxWidth().testTag("daily_tasks")) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("TODAY'S TASKS • new in ${hoursLeft}h", color = TorchGold, fontWeight = FontWeight.ExtraBold)
            Text("Each pays ${daily.goldFor(state.level)} gp + ${daily.xpFor(state.level)} XP. Finish all three for a bonus.", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
            tasks.forEach { t ->
                val prog = daily.progress(state, t, now)
                val claimed = daily.isClaimed(state, t, now)
                val done = prog >= t.goal
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (claimed) "✓ " else "") + t.text, color = if (claimed) ParchmentMuted else ParchmentLight, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Box(Modifier.fillMaxWidth().height(5.dp).background(ObsidianVoid, RoundedCornerShape(3.dp))) {
                            Box(Modifier.fillMaxWidth(prog.toFloat() / t.goal).height(5.dp).background(if (done) ExpEmerald else TorchGold.copy(alpha = 0.7f), RoundedCornerShape(3.dp)))
                        }
                        Text("$prog/${t.goal}", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    if (done && !claimed) {
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(
                            onClick = { onAction("daily_claim:${t.index}") },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = ExpEmerald.copy(alpha = 0.25f), contentColor = ParchmentLight),
                            border = BorderStroke(1.dp, ExpEmerald),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("daily_claim_${t.index}")
                        ) { Text("Claim", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}


@Composable
private fun LeaderboardCard(state: GameWorldState, lb: com.example.game.cloud.LeaderboardUiState, onLoad: (String) -> Unit) {
    val kinds = listOf("level" to "Level", "feats" to "Feats", "bosses" to "Bosses")
    var kind by remember { mutableStateOf("level") }
    androidx.compose.runtime.LaunchedEffect(kind) { if (lb.boards[kind] == null) onLoad(kind) }
    Surface(color = StoneSurface, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, TorchGold.copy(alpha = 0.6f)), modifier = Modifier.fillMaxWidth().testTag("leaderboard")) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("LEADERBOARDS", color = TorchGold, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text("↻", color = TorchGold, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onLoad(kind) }.padding(horizontal = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                kinds.forEach { (k, label) ->
                    val sel = k == kind
                    Text(
                        label, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        color = if (sel) ObsidianVoid else ParchmentLight,
                        modifier = Modifier.background(if (sel) TorchGold else StoneElevated, RoundedCornerShape(12.dp))
                            .clickable { kind = k }.padding(horizontal = 12.dp, vertical = 4.dp).testTag("leaderboard_$k")
                    )
                }
            }
            val rows = lb.boards[kind]
            when {
                lb.notSetUp -> Text("Leaderboards need a one-time server update. Ask the game owner.", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                rows == null && lb.loading -> Text("Loading…", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                rows == null && lb.offline -> Text("Can't reach the server right now. Tap ↻ to retry.", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                rows.isNullOrEmpty() -> Text("No heroes ranked yet.", color = ParchmentMuted, style = MaterialTheme.typography.labelSmall)
                else -> rows.take(50).forEach { r ->
                    val me = r.name.equals(state.playerName, ignoreCase = true)
                    Row(Modifier.fillMaxWidth().background(if (me) TorchGold.copy(alpha = 0.14f) else Color.Transparent)) {
                        Text("#${r.rank}", Modifier.width(38.dp), color = if (r.rank <= 3) TorchGold else ParchmentMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(r.name, Modifier.weight(1f), color = if (me) TorchGold else ParchmentLight, fontSize = 12.sp, maxLines = 1)
                        Text(r.vocation.lowercase().replaceFirstChar { it.uppercase() }, Modifier.width(72.dp), color = ParchmentMuted, fontSize = 11.sp)
                        Text(if (kind == "level") "Lv ${r.level}" else "${r.score}", Modifier.width(52.dp), color = ParchmentLight, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.End)
                    }
                }
            }
        }
    }
}
