package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.game.engine.Bestiary
import com.example.game.engine.GameEngine
import com.example.game.engine.HuntContracts
import com.example.game.engine.NpcInteractions
import com.example.game.engine.VendorCatalog
import com.example.game.model.ActivePanel
import com.example.game.model.FishingCatalog
import com.example.game.model.AdminEquipmentClassification
import com.example.game.model.CorpseEntity
import com.example.game.model.DeathReport
import com.example.game.model.DisplaySettings
import com.example.game.model.EquipmentSlot
import com.example.game.model.GameWorldState
import com.example.game.model.GraphicsQuality
import com.example.game.model.ItemCatalog
import com.example.game.model.ItemCategory
import com.example.game.model.ItemStack
import com.example.game.model.ORACLE_MIN_LEVEL
import com.example.game.model.SkillProgress
import com.example.game.model.Vocation
import com.example.game.multiplayer.ConnectionStatus
import com.example.game.multiplayer.RemotePlayerState
import com.example.game.sprites.EntitySpriteAtlas
import com.example.ui.theme.BasaltDark
import com.example.ui.theme.ExpEmerald
import com.example.ui.theme.HealthCrimson
import com.example.ui.theme.ManaSapphire
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.StoneBorderDark
import com.example.ui.theme.StoneBorderLight
import com.example.ui.theme.StoneElevated
import com.example.ui.theme.StoneSurface
import com.example.ui.theme.TorchAmber
import com.example.ui.theme.TorchGold
import java.util.Locale

private data class InspectedItemRequest(
    val itemId: String,
    val equippedSlot: EquipmentSlot? = null,
    val primaryActionLabel: String? = null,
    val onPrimaryAction: (() -> Unit)? = null
)

@Composable
fun SlideUpGamePanel(
    state: GameWorldState,
    remotePlayers: List<RemotePlayerState> = emptyList(),
    realmOnlinePlayers: List<RemotePlayerState> = remotePlayers,
    connectionStatus: ConnectionStatus = ConnectionStatus.OFFLINE_SOLO,
    displaySettings: DisplaySettings = DisplaySettings(),
    onClose: () -> Unit,
    onUseItem: (String) -> Unit,
    onDropItem: (String) -> Unit,
    onUnequipSlot: (EquipmentSlot) -> Unit,
    onLootAll: (String) -> Unit,
    onLootCorpseItem: (String, Int) -> Unit = { _, _ -> },
    onLootCorpseGold: (String) -> Unit = {},
    onDepositItem: (String, Int) -> Unit,
    onWithdrawItem: (String, Int) -> Unit,
    onDepositGold: (Int) -> Unit = {},
    onDepositAllGold: () -> Unit = {},
    onDepositAllMaterials: () -> Unit = {},
    leaderboard: com.example.game.cloud.LeaderboardUiState = com.example.game.cloud.LeaderboardUiState(),
    onLoadLeaderboard: (String) -> Unit = {},
    onWithdrawGold: (Long) -> Unit = {},
    onWithdrawAllGold: () -> Unit = {},
    onBuyItem: (String, Int) -> Unit,
    onSellItem: (String, Int) -> Unit,
    onCraftRecipe: (String) -> Unit,
    onBindRune: (String) -> Unit = {},
    onNpcAction: (String) -> Unit = {},
    onWalkToTile: (Int, Int) -> Unit = { _, _ -> },
    onTradePlayer: (RemotePlayerState) -> Unit = {},
    onBoardHarborFerry: (String) -> Unit = {},
    onBuyBackReaperItem: (String) -> Unit = {},
    onBuyBackAllReaperItems: () -> Unit = {},
    onDiscardReaperItem: (String) -> Unit = {},
    onSelectGraphicsQuality: (GraphicsQuality) -> Unit = {},
    onToggleMinimapSetting: (Boolean) -> Unit = {},
    onToggleFpsCounter: (Boolean) -> Unit = {},
    onSetFpsCap: (Int) -> Unit = {},
    onToggleWeatherEffects: (Boolean) -> Unit = {},
    onToggleDamageNumbers: (Boolean) -> Unit = {},
    onToggleHealingTicks: (Boolean) -> Unit = {},
    onToggleProcNames: (Boolean) -> Unit = {},
    onToggleStatusAndBlockTicks: (Boolean) -> Unit = {},
    onToggleXpAndSkillGains: (Boolean) -> Unit = {},
    onUpdateHudLayout: (com.example.game.model.HudLayout) -> Unit = {},
    onStartHudEdit: () -> Unit = {},
    onResetHotbar: () -> Unit = {},
    onAdminSetLevel: (Int) -> Unit = {},
    onAdminGrantEquipment: (AdminEquipmentClassification) -> Unit = {},
    onToggleAdminSpectator: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val title = when (state.activePanel) {
        ActivePanel.EQUIPMENT -> stringResource(R.string.panel_equipment)
        ActivePanel.BACKPACK -> stringResource(R.string.panel_backpack)
        ActivePanel.SKILLS -> stringResource(R.string.panel_skills)
        ActivePanel.DEPOT -> stringResource(R.string.panel_depot)
        ActivePanel.SHOP -> VendorCatalog.vendor(state.activeShopId)?.title ?: stringResource(R.string.panel_shop)
        ActivePanel.HUNT_BOARD -> com.example.game.engine.HuntBoards.fromPanelId(state.activeShopId).title
        ActivePanel.BESTIARY -> "Sage Ilsa's Bestiary"
        ActivePanel.WAYSTONE -> "Waystone Travel"
        ActivePanel.FURNACE -> "Smelting Furnace"
        ActivePanel.ANVIL -> "Blacksmith Anvil"
        ActivePanel.FLETCHING_BENCH -> "Fletching Workbench"
        ActivePanel.RUNECRAFTING_TABLE -> stringResource(R.string.panel_runecrafting)
        ActivePanel.BIOME_STALL -> state.activeBiomeStall?.displayName ?: "Biome Crafting Stall"
        ActivePanel.RECIPE_CODEX -> "Biome Recipe Codex"
        ActivePanel.LOOT_CORPSE -> state.corpses.firstOrNull { it.id == state.inspectingCorpseId }?.label ?: "Corpse"
        ActivePanel.ORACLE -> "The Oracle"
        ActivePanel.WORLD_MAP -> if (state.floor == 0) "Rookvale World Map" else "Dungeon Map"
        ActivePanel.HARBOR_FERRY -> "Harbor Ferry Passage"
        ActivePanel.REAPER_TEMPLE -> stringResource(R.string.panel_reaper_temple)
        ActivePanel.SETTINGS -> stringResource(R.string.panel_settings)
        ActivePanel.ADMIN_SCROLL -> stringResource(R.string.panel_admin_scroll)
        ActivePanel.NONE -> ""
    }

    var inspectedItem by remember { mutableStateOf<InspectedItemRequest?>(null) }
    val maxPanelHeight = when (state.activePanel) {
        ActivePanel.WORLD_MAP -> 380.dp
        ActivePanel.RECIPE_CODEX -> 380.dp
        ActivePanel.BIOME_STALL -> 370.dp
        ActivePanel.ADMIN_SCROLL -> 370.dp
        ActivePanel.SETTINGS -> 360.dp
        else -> 330.dp
    }

    Surface(
        color = BasaltDark.copy(alpha = 0.96f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, StoneBorderLight),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp, max = maxPanelHeight)
            .pointerInput(Unit) { detectTapGestures { /* Consume taps on panel surface so background map doesn't walk */ } }
            .testTag("slide_up_panel_${state.activePanel.name.lowercase()}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StoneElevated)
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = TorchGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                if (state.activePanel == ActivePanel.SETTINGS) {
                    Text(
                        text = "Tier: ${displaySettings.graphicsQuality.displayName}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = TorchAmber
                    )
                } else {
                    Text(
                        text = "Cap ${formatOz(state.remainingCapOz())}/${formatOz(state.maxCapOz)} oz",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.remainingCapOz() < 20.0) HealthCrimson else ParchmentMuted
                    )
                }
                Spacer(Modifier.width(2.dp))
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("close_panel_button")
                ) {
                    Icon(Icons.Default.Close, stringResource(R.string.action_close), tint = ParchmentLight)
                }
            }
            HorizontalDivider(color = StoneBorderDark, thickness = 1.dp)

            Box(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                when (state.activePanel) {
                    ActivePanel.EQUIPMENT -> EquipmentPanelContent(
                        state = state,
                        onUnequipSlot = onUnequipSlot,
                        onInspectItem = { inspectedItem = it },
                        onAction = onNpcAction
                    )
                    ActivePanel.BACKPACK -> BackpackPanelContent(
                        state = state,
                        onUseItem = onUseItem,
                        onDropItem = onDropItem,
                        onBindRune = onBindRune,
                        onInspectItem = { inspectedItem = it }
                    )
                    ActivePanel.SKILLS -> SkillsAndTalentsContent(state = state, skills = { SkillsPanelContent(state, onNpcAction) }, onAction = onNpcAction, leaderboard = leaderboard, onLoadLeaderboard = onLoadLeaderboard)
                    ActivePanel.DEPOT -> DepotPanelContent(
                        state = state,
                        onDepositItem = onDepositItem,
                        onWithdrawItem = onWithdrawItem,
                        onDepositGold = onDepositGold,
                        onDepositAllGold = onDepositAllGold,
                        onDepositAllMaterials = onDepositAllMaterials,
                        onWithdrawGold = onWithdrawGold,
                        onWithdrawAllGold = onWithdrawAllGold
                    )
                    ActivePanel.SHOP -> ShopPanelContent(
                        state = state,
                        onBuy = onBuyItem,
                        onSell = onSellItem,
                        onInspectItem = { inspectedItem = it }
                    )
                    ActivePanel.FURNACE -> SmeltingFurnaceContent(
                        state = state,
                        onCraft = onCraftRecipe,
                        onInspectItem = { id -> inspectedItem = InspectedItemRequest(id) }
                    )
                    ActivePanel.ANVIL -> BlacksmithAnvilContent(
                        state = state,
                        onCraft = onCraftRecipe,
                        onInspectItem = { id -> inspectedItem = InspectedItemRequest(id) }
                    )
                    ActivePanel.FLETCHING_BENCH -> FletchingBenchContent(
                        state = state,
                        onCraft = onCraftRecipe,
                        onInspectItem = { id -> inspectedItem = InspectedItemRequest(id) }
                    )
                    ActivePanel.RUNECRAFTING_TABLE -> RunecraftingTableContent(
                        state = state,
                        onCraft = onCraftRecipe,
                        onInspectItem = { id -> inspectedItem = InspectedItemRequest(id) }
                    )
                    ActivePanel.BIOME_STALL -> BiomeCraftingStallContent(
                        state = state,
                        initialStation = state.activeBiomeStall,
                        isCodexBrowseMode = false,
                        onCraft = onCraftRecipe,
                        onInspectItem = { id -> inspectedItem = InspectedItemRequest(id) }
                    )
                    ActivePanel.RECIPE_CODEX -> BiomeCraftingStallContent(
                        state = state,
                        initialStation = null,
                        isCodexBrowseMode = true,
                        onCraft = onCraftRecipe,
                        onInspectItem = { id -> inspectedItem = InspectedItemRequest(id) }
                    )
                    ActivePanel.LOOT_CORPSE -> LootCorpseContent(
                        state = state,
                        corpse = state.corpses.firstOrNull { it.id == state.inspectingCorpseId },
                        onLootItem = onLootCorpseItem,
                        onLootGold = onLootCorpseGold,
                        onLootAll = onLootAll,
                        onInspectItem = { inspectedItem = it },
                        onLootNearby = { onNpcAction("loot_nearby") }
                    )
                    ActivePanel.WORLD_MAP -> RegionalWorldMapContent(
                        state = state,
                        remotePlayers = remotePlayers,
                        onWalkToTile = onWalkToTile,
                        realmOnlinePlayers = realmOnlinePlayers,
                        connectionStatus = connectionStatus,
                        onTradePlayer = onTradePlayer
                    )
                    ActivePanel.HARBOR_FERRY -> HarborFerryPanelContent(
                        state = state,
                        onBoardFerry = onBoardHarborFerry
                    )
                    ActivePanel.REAPER_TEMPLE -> ReaperTemplePanelContent(
                        state = state,
                        onBuyBackItem = onBuyBackReaperItem,
                        onBuyBackAll = onBuyBackAllReaperItems,
                        onDiscardItem = onDiscardReaperItem,
                        onInspectItem = { inspectedItem = it }
                    )
                    ActivePanel.SETTINGS -> SettingsPanelContent(
                        displaySettings = displaySettings,
                        onSelectGraphicsQuality = onSelectGraphicsQuality,
                        onToggleMinimap = onToggleMinimapSetting,
                        onToggleFpsCounter = onToggleFpsCounter,
                        onSetFpsCap = onSetFpsCap,
                        onToggleWeatherEffects = onToggleWeatherEffects,
                        showCombatTextSection = true,
                        onToggleDamageNumbers = onToggleDamageNumbers,
                        onToggleHealingTicks = onToggleHealingTicks,
                        onToggleProcNames = onToggleProcNames,
                        onToggleStatusAndBlockTicks = onToggleStatusAndBlockTicks,
                        onToggleXpAndSkillGains = onToggleXpAndSkillGains,
                        hudSection = {
                            HudSettingsSection(
                                hud = displaySettings.hud,
                                onUpdate = onUpdateHudLayout,
                                onStartMove = onStartHudEdit,
                                onResetHotbar = onResetHotbar
                            )
                            AutoLootSettingsSection(state = state, onAction = onNpcAction)
                        }
                    )
                    ActivePanel.ADMIN_SCROLL -> AdminScrollPanelContent(
                        state = state,
                        onSetLevel = onAdminSetLevel,
                        onGrantEquipment = onAdminGrantEquipment,
                        onToggleSpectator = onToggleAdminSpectator
                    )
                    ActivePanel.HUNT_BOARD -> HuntBoardContent(state = state, onAction = onNpcAction)
                    ActivePanel.BESTIARY -> BestiaryContent(state = state, onAction = onNpcAction)
                    ActivePanel.WAYSTONE -> WaystoneContent(state = state, onAction = onNpcAction)
                    ActivePanel.ORACLE, ActivePanel.NONE -> Unit
                }
            }
        }
    }

    inspectedItem?.let { req ->
        ItemInspectionDialog(
            state = state,
            itemId = req.itemId,
            equippedSlot = req.equippedSlot,
            primaryActionLabel = req.primaryActionLabel,
            onPrimaryAction = req.onPrimaryAction,
            onDismiss = { inspectedItem = null }
        )
    }
}

@Composable
private fun EquipmentPanelContent(
    state: GameWorldState,
    onUnequipSlot: (EquipmentSlot) -> Unit,
    onInspectItem: (InspectedItemRequest) -> Unit,
    onAction: (String) -> Unit = {}
) {
    val eq = state.equipment
    val weapon = eq.weaponDef()
    val weaponAtk = (weapon?.let { eq.upgradedAttack(it) } ?: 6) + eq.totalAccessoryAttackBonus()
    val speedTxt = weapon?.speedLabel() ?: "1.0s"
    val isTwoHanded = state.isUsingTwoHandedWeapon()
    val dodgePct = (state.shieldDodgeChance(isRanged = false) * 100).toInt()
    val offVocPenalty = state.weaponOffVocationMultiplier(weapon) < 1.0
    val procChanceBonus = eq.totalProcChanceBonusPct()
    val procPowerBonus = eq.totalProcPowerBonusPct()
    val procExtraTargets = eq.totalProcExtraTargets()
    val bonusMaxHp = eq.totalBonusMaxHp()

    val inspectOrUnequip: (EquipmentSlot, String) -> Unit = { slot, id ->
        onInspectItem(
            InspectedItemRequest(
                itemId = id,
                equippedSlot = slot,
                primaryActionLabel = if (slot == EquipmentSlot.AMMO) "Clear Quiver" else "Unequip",
                onPrimaryAction = { onUnequipSlot(slot) }
            )
        )
    }

    val paperDollAppearance = remember(state.vocation, state.tunicColorIndex, state.hairColorIndex, eq) {
        PaperDollAppearance.fromEquipment(
            vocation = state.vocation,
            tunicColorIndex = state.tunicColorIndex,
            hairColorIndex = state.hairColorIndex,
            equipment = eq
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StoneSurface, RoundedCornerShape(6.dp))
                .border(1.dp, StoneBorderLight, RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("ATK $weaponAtk", style = MaterialTheme.typography.labelMedium, color = TorchGold)
            Text(speedTxt, style = MaterialTheme.typography.labelSmall, color = ParchmentLight)
            Text(
                text = if (isTwoHanded) "DODGE $dodgePct% (2H)" else "DODGE $dodgePct%",
                style = MaterialTheme.typography.labelMedium,
                color = if (isTwoHanded) TorchAmber else ManaSapphire
            )
            Text("ARM ${eq.totalArmor()}", style = MaterialTheme.typography.labelMedium, color = ExpEmerald)
        }

        if (procChanceBonus > 0 || procPowerBonus > 0 || procExtraTargets > 0 || bonusMaxHp > 0) {
            val synergyText = buildList {
                if (procChanceBonus > 0) add("+$procChanceBonus% Proc")
                if (procPowerBonus > 0) add("+$procPowerBonus% Proc DMG")
                if (procExtraTargets > 0) add("+$procExtraTargets AOE Tgt")
                if (bonusMaxHp > 0) add("+$bonusMaxHp Max HP")
            }.joinToString(" • ")
            Text(
                text = "Jewelry Synergy: $synergyText",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = TorchGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E1B2A), RoundedCornerShape(5.dp))
                    .border(1.dp, TorchGold.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("equipment_jewelry_synergy_banner")
            )
        }

        // Interactive Live Paper-Doll Stage beside Classic 3x3 Equipment Slots (including Ring slot)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = ObsidianVoid,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, TorchGold.copy(alpha = 0.72f)),
                modifier = Modifier
                    .width(104.dp)
                    .height(182.dp)
                    .testTag("equipment_paper_doll_stage")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LivePaperDollPreview(
                        appearance = paperDollAppearance,
                        interactiveRotate = true,
                        animateIdle = true,
                        contentDesc = "${state.playerName} equipped gear paper-doll",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 6.dp, bottom = 22.dp, start = 4.dp, end = 4.dp)
                            .testTag("equipment_paper_doll_preview")
                    )
                    Text(
                        text = "Tap to Turn",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                        color = TorchGold.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 5.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EquipSlotBox(EquipmentSlot.AMULET, eq.amuletId, null, null, inspectOrUnequip, Modifier.weight(1f), upgradeLevel = eq.upgradeOf(eq.amuletId))
                    EquipSlotBox(EquipmentSlot.HELMET, eq.helmetId, null, null, inspectOrUnequip, Modifier.weight(1f), upgradeLevel = eq.upgradeOf(eq.helmetId))
                    EquipSlotBox(EquipmentSlot.AMMO, eq.ammoId, state.activeAmmoCount(), null, inspectOrUnequip, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EquipSlotBox(EquipmentSlot.WEAPON, eq.weaponId, null, null, inspectOrUnequip, Modifier.weight(1f), upgradeLevel = eq.upgradeOf(eq.weaponId))
                    EquipSlotBox(EquipmentSlot.ARMOR, eq.armorId, null, null, inspectOrUnequip, Modifier.weight(1f), upgradeLevel = eq.upgradeOf(eq.armorId))
                    EquipSlotBox(
                        slot = EquipmentSlot.SHIELD,
                        itemId = eq.shieldId,
                        ammoCount = null,
                        lockedLabel = if (isTwoHanded) "2H Occupied" else null,
                        onTapEquipped = inspectOrUnequip,
                        modifier = Modifier.weight(1f),
                        upgradeLevel = eq.upgradeOf(eq.shieldId)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EquipSlotBox(EquipmentSlot.RING, eq.ringId, null, null, inspectOrUnequip, Modifier.weight(1f), upgradeLevel = eq.upgradeOf(eq.ringId))
                    EquipSlotBox(EquipmentSlot.LEGS, eq.legsId, null, null, inspectOrUnequip, Modifier.weight(1f), upgradeLevel = eq.upgradeOf(eq.legsId))
                    EquipSlotBox(EquipmentSlot.BOOTS, eq.bootsId, null, null, inspectOrUnequip, Modifier.weight(1f), upgradeLevel = eq.upgradeOf(eq.bootsId))
                }
            }
        }
        val statusHint = buildString {
            if (isTwoHanded) append("2H weapon active: Shield locked & Shielding Dodge penalized. ")
            if (offVocPenalty && weapon?.preferredVocation != null) {
                append("Off-vocation weapon (-25% DMG; ${weapon.preferredVocation.displayName} mastery). ")
            }
            if (isEmpty()) {
                append("Tap hero to turn 360°. Tap any worn item to inspect stats, procs & unequip.")
            }
        }.trim()
        Text(
            text = statusHint,
            style = MaterialTheme.typography.labelSmall,
            color = if (isTwoHanded || offVocPenalty) TorchAmber else ParchmentMuted
        )
        GearUpgradeCard(state, onAction)
        CompanionsCard(state, onAction)
    }
}

/** Mounts (faster walking) and pets (auto-loot your corpses), bought in towns. */
@Composable
private fun CompanionsCard(state: GameWorldState, onAction: (String) -> Unit) {
    val C = com.example.game.engine.Companions
    val inTown = com.example.game.engine.GearUpgrades.inTown(state)
    val rows: List<Triple<String, String, Int>> =
        C.mounts.map { Triple(it.id, "🐎 ${it.name} • +${(it.speedBonus * 100).toInt()}% walk speed", it.level) } +
            C.pets.map { Triple(it.id, "🐾 ${it.name} • loots within ${it.radius} tiles", it.level) }
    val prices = (C.mounts.map { it.id to it.price } + C.pets.map { it.id to it.price }).toMap()
    Surface(
        color = StoneSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, TorchGold.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().testTag("companions_card")
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Mounts & Pets", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TorchGold)
            Text("Mounts make you walk faster. A pet picks up loot from your kills nearby. Buy in any town.", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
            rows.forEach { (id, label, level) ->
                val owned = C.owns(state, id)
                val active = C.activeMount(state)?.id == id || C.activePet(state)?.id == id
                val price = prices.getValue(id)
                val canBuy = inTown && state.level >= level && state.gold + state.bankGold >= price
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = if (active) ExpEmerald else ParchmentLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                active -> "Active"
                                owned -> "Owned"
                                else -> "Lv $level • ${String.format(Locale.US, "%,d", price)} gp"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (owned) ExpEmerald else if (state.level >= level) ParchmentMuted else HealthCrimson
                        )
                    }
                    if (owned) {
                        OutlinedButton(onClick = { onAction("use_companion:$id") }, modifier = Modifier.height(44.dp).testTag("companion_use_$id")) {
                            Text(if (active) "Put away" else "Use", color = TorchGold)
                        }
                    } else {
                        OutlinedButton(onClick = { onAction("buy_companion:$id") }, enabled = canBuy, modifier = Modifier.height(44.dp).testTag("companion_buy_$id")) {
                            Text("Buy", color = if (canBuy) TorchGold else ParchmentMuted)
                        }
                    }
                }
            }
        }
    }
}

/** Upgrade worn gear +1..+5 for gold and ore (towns only). */
@Composable
private fun GearUpgradeCard(state: GameWorldState, onAction: (String) -> Unit) {
    val offers = com.example.game.engine.GearUpgrades.offers(state)
    val inTown = com.example.game.engine.GearUpgrades.inTown(state)
    Surface(
        color = StoneSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, TorchGold.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().testTag("gear_upgrade_card")
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Upgrade Gear", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TorchGold)
            Text(
                if (inTown) "Each + adds 8% to the item's ATK, ARM or DEF. Failed +4/+5 tries drop one level."
                else "Go to any town to upgrade. Each + adds 8% to the item's ATK, ARM or DEF.",
                style = MaterialTheme.typography.labelSmall, color = ParchmentMuted
            )
            if (offers.isEmpty()) {
                Text("Wear a weapon, shield or armor piece to upgrade it.", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
            }
            offers.forEach { o ->
                val have = com.example.game.engine.GearUpgrades.oreAvailable(state, o.oreId)
                val oreName = ItemCatalog.get(o.oreId).name
                val canPay = state.gold + state.bankGold >= o.gold && have >= o.oreCount
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (o.level > 0) "${o.def.name} +${o.level}" else o.def.name,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = ParchmentLight, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (o.maxed) "Fully upgraded (+5)"
                            else "${String.format(Locale.US, "%,d", o.gold)} gp • ${o.oreCount} $oreName ($have) • ${(o.chance * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (o.maxed) TorchGold else if (canPay) ParchmentMuted else HealthCrimson,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!o.maxed) {
                        OutlinedButton(
                            onClick = { onAction("upgrade:${o.slot.name}") },
                            enabled = inTown && canPay,
                            modifier = Modifier.height(44.dp).testTag("upgrade_${o.slot.name.lowercase()}")
                        ) { Text("+${o.level + 1}", color = if (inTown && canPay) TorchGold else ParchmentMuted) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EquipSlotBox(
    slot: EquipmentSlot,
    itemId: String?,
    ammoCount: Int?,
    lockedLabel: String?,
    onTapEquipped: (EquipmentSlot, String) -> Unit,
    modifier: Modifier = Modifier,
    upgradeLevel: Int = 0
) {
    val def = itemId?.let { ItemCatalog.get(it) }
    val isLocked = lockedLabel != null && def == null
    val hasProc = def?.proc != null
    val borderAccent = when {
        hasProc -> Color(def!!.proc!!.elementColor).copy(alpha = 0.85f)
        def != null && def.equipmentTier >= 4 -> tierBadgeColor(def.equipmentTier).copy(alpha = 0.8f)
        def != null -> TorchGold.copy(alpha = 0.65f)
        isLocked -> TorchAmber.copy(alpha = 0.55f)
        else -> StoneBorderLight
    }
    Surface(
        color = if (isLocked) ObsidianVoid.copy(alpha = 0.72f) else StoneSurface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, borderAccent),
        modifier = modifier
            .height(56.dp)
            .clickable(enabled = def != null) { if (itemId != null) onTapEquipped(slot, itemId) }
            .testTag("equip_slot_${slot.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (def != null) {
                val icon = remember(def.id) { EntitySpriteAtlas.itemIcon(def.id) }
                PixelSpritePreview(icon, Modifier.size(26.dp).background(ObsidianVoid, RoundedCornerShape(4.dp)))
                Spacer(Modifier.width(4.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        slot == EquipmentSlot.AMMO && ammoCount != null && def != null -> "Ammo x$ammoCount"
                        hasProc -> "⚡ ${slot.label}"
                        else -> slot.label
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        hasProc -> Color(def!!.proc!!.elementColor)
                        slot == EquipmentSlot.AMMO && (ammoCount ?: 0) > 0 -> TorchGold
                        isLocked -> TorchAmber
                        else -> ParchmentMuted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = def?.let { if (upgradeLevel > 0) "${it.name} +$upgradeLevel" else it.name } ?: lockedLabel ?: "Empty",
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        def != null -> ParchmentLight
                        isLocked -> TorchAmber.copy(alpha = 0.85f)
                        else -> ParchmentMuted.copy(alpha = 0.55f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BackpackPanelContent(
    state: GameWorldState,
    onUseItem: (String) -> Unit,
    onDropItem: (String) -> Unit,
    onBindRune: (String) -> Unit,
    onInspectItem: (InspectedItemRequest) -> Unit
) {
    var bagTab by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().background(StoneSurface).padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Gold: ${state.gold} gp (${formatOz(state.gold * 0.1)} oz)", style = MaterialTheme.typography.labelMedium, color = TorchGold)
            Text(
                text = "Used: ${formatOz(state.usedCapOz())} / ${formatOz(state.maxCapOz)} oz",
                style = MaterialTheme.typography.labelMedium,
                color = if (state.remainingCapOz() < 20.0) HealthCrimson else ParchmentLight
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PanelTabChip(
                text = "Main Bag (${state.backpack.size})",
                selected = bagTab == 0,
                onClick = { bagTab = 0 },
                modifier = Modifier.weight(1f).testTag("bag_tab_main")
            )
            PanelTabChip(
                text = "Tool Bag (${state.toolBag.size})",
                selected = bagTab == 1,
                onClick = { bagTab = 1 },
                modifier = Modifier.weight(1f).testTag("bag_tab_tools")
            )
        }

        if (bagTab == 0) {
            val mainBagEntries = remember(state.backpack) { state.backpack.withStableKeys("bag_main") }
            val activeBait = state.activeFishingBaitDef()
            val activeBaitCount = state.activeFishingBaitCount()
            val showBaitStrip = state.hasItem("fishing_rod") || state.carriedFishingBaitStacks().isNotEmpty()
            if (showBaitStrip) {
                val activeTier = FishingCatalog.tierForBait(activeBait?.id)
                val targetFish = activeTier?.let { ItemCatalog.get(it.fishId) }
                val baitLevelMet = activeTier == null || state.isAdmin || state.skills.fishing.level >= activeTier.requiredFishingLevel
                val bareHookPct = (FishingCatalog.bareHookCatchChance(state.skills.fishing.level) * 100.0).toInt()
                val consumeRange = activeTier?.let { FishingCatalog.baitConsumeRangePercent(state.skills.fishing.level, it) }
                val stripBorder = when {
                    activeBait == null || activeBaitCount <= 0 -> StoneBorderLight.copy(alpha = 0.7f)
                    !baitLevelMet -> HealthCrimson.copy(alpha = 0.75f)
                    else -> TorchGold.copy(alpha = 0.75f)
                }
                Surface(
                    color = StoneSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, stripBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .testTag("backpack_active_bait_strip")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (activeBait != null) {
                            val baitIcon = remember(activeBait.id) { EntitySpriteAtlas.itemIcon(activeBait.id) }
                            PixelSpritePreview(
                                bitmap = baitIcon,
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(ObsidianVoid, RoundedCornerShape(4.dp))
                                    .border(1.dp, stripBorder, RoundedCornerShape(4.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = when {
                                    activeBait == null -> "Active Bait: Bare Hook (Fishing Lv ${state.skills.fishing.level})"
                                    activeBaitCount <= 0 -> "Active Bait: ${activeBait.name} Empty — Bare Hook"
                                    else -> "Active Bait: ${activeBait.name} x$activeBaitCount (Fishing Lv ${state.skills.fishing.level})"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = when {
                                    activeBait == null || activeBaitCount <= 0 -> ParchmentMuted
                                    !baitLevelMet -> HealthCrimson
                                    else -> TorchGold
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    activeBait == null || activeBaitCount <= 0 ->
                                        "Bare hook active ($bareHookPct% small chance for Fresh Fish) • Set a worm below for higher odds & rare fish"
                                    !baitLevelMet && activeTier != null ->
                                        "Requires Fishing Lv ${activeTier.requiredFishingLevel} to catch ${targetFish?.name ?: "fish"} • Pick a lower worm or Clear"
                                    targetFish != null && consumeRange != null ->
                                        "Targets ${targetFish.name} (+${targetFish.restoreAmount} HP) • ${consumeRange.first}%–${consumeRange.last}% worm use on catch (0% on miss)"
                                    else -> "Ready to fish"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (!baitLevelMet && activeBait != null && activeBaitCount > 0) HealthCrimson else ParchmentMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (activeBait != null) {
                            OutlinedButton(
                                onClick = { onUseItem(activeBait.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                border = BorderStroke(1.dp, StoneBorderLight),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .height(30.dp)
                                    .testTag("backpack_clear_bait_btn")
                            ) {
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = ParchmentLight,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            if (mainBagEntries.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("Your main backpack is empty.", style = MaterialTheme.typography.bodyLarge, color = ParchmentMuted)
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(mainBagEntries, key = { it.key }) { entry ->
                        val stack = entry.stack
                        val def = ItemCatalog.get(stack.itemId)
                        val isCastableRune = def.category == ItemCategory.RUNE_ATTACK || def.category == ItemCategory.RUNE_HEAL
                        val isBound = (def.category == ItemCategory.RUNE_ATTACK && state.boundAttackRuneId == def.id) ||
                            (def.category == ItemCategory.RUNE_HEAL && state.boundHealRuneId == def.id)
                        val isAdminScroll = def.category == ItemCategory.ADMIN_SCROLL
                        val isFishingBait = def.category == ItemCategory.FISHING_BAIT
                        val isActiveBait = isFishingBait && state.selectedBaitId == def.id
                        val baitMeetsFishing = !isFishingBait || state.isAdmin || state.skills.fishing.level >= def.requiredFishingLevel
                        val isFood = def.category == ItemCategory.FOOD
                        val actionLabel = when {
                            isAdminScroll -> "Unseal"
                            isCastableRune -> "Cast"
                            isFishingBait -> if (isActiveBait) "Unset" else "Set Bait"
                            isFood -> "Eat"
                            def.category == ItemCategory.AMMO -> "Load"
                            def.equipSlot != null -> "Equip"
                            else -> "Use"
                        }
                        val unmet = state.unmetEquipRequirements(def)
                        val meetsReqs = unmet.isEmpty()
                        val sub = buildString {
                            if (isAdminScroll) {
                                append("Admin Relic • Level, Tier 5 Armory & Spectator • ")
                            }
                            if (isFishingBait) {
                                val targetFish = def.baitTargetFishId?.let { ItemCatalog.get(it) }
                                append("Fish Lv ${def.requiredFishingLevel}")
                                if (targetFish != null) append(" • ${targetFish.name} (+${targetFish.restoreAmount} HP)")
                                if (isActiveBait) append(" • ACTIVE BAIT")
                                append(" • ")
                            }
                            if (isFood && def.restoreAmount > 0) {
                                if (def.fishingTier > 0) append("T${def.fishingTier} Fish • ")
                                append("+${def.restoreAmount} HP")
                                val mpAmt = def.restoreAmount / 2
                                if (mpAmt > 0) append("/+$mpAmt MP")
                                append(" • ")
                            }
                            if (def.equipmentTier > 0) append("T${def.equipmentTier} • ")
                            if (def.equipSlot != null) {
                                append("Req Lv ${def.requiredLevel}")
                                def.requiredSkill?.let { (sk, lv) -> append("/${sk.displayName.take(4)} $lv") }
                                append(" • ")
                            }
                            if (isCastableRune) {
                                append("MLv ${def.requiredMagicLevel}")
                                if (isBound) append(" • BOUND")
                                append(" • ")
                            }
                            if (def.attack > 0 && def.equipSlot == EquipmentSlot.WEAPON) {
                                append("ATK ${def.attack}")
                                if (def.isTwoHanded) append(" 2H")
                                append(" • ")
                            }
                            if (def.defense > 0) append("DEF ${def.defense} • ")
                            if (def.armor > 0) append("ARM ${def.armor} • ")
                            if (def.proc != null) {
                                append("⚡ ${def.proc.name} (${def.proc.triggerChancePercent}%) • ")
                            }
                            append("${formatOz(def.weightOz * stack.count)} oz")
                        }
                        ItemActionRow(
                            stack = stack,
                            subtitleOverride = sub,
                            subtitleColor = when {
                                isAdminScroll -> TorchGold
                                isFishingBait && !baitMeetsFishing -> HealthCrimson
                                isActiveBait -> TorchGold
                                !meetsReqs && def.equipSlot != null -> HealthCrimson
                                else -> ParchmentMuted
                            },
                            accentBorderColor = when {
                                isAdminScroll -> TorchGold.copy(alpha = 0.85f)
                                isFishingBait && !baitMeetsFishing -> HealthCrimson.copy(alpha = 0.65f)
                                isActiveBait -> TorchGold.copy(alpha = 0.85f)
                                !meetsReqs && def.equipSlot != null -> HealthCrimson.copy(alpha = 0.65f)
                                def.proc != null -> Color(def.proc.elementColor).copy(alpha = 0.65f)
                                else -> null
                            },
                            primaryLabel = actionLabel,
                            primaryContainerColor = when {
                                isAdminScroll -> TorchGold
                                isActiveBait && baitMeetsFishing -> ExpEmerald
                                isFishingBait && !baitMeetsFishing -> HealthCrimson.copy(alpha = 0.78f)
                                !meetsReqs && def.equipSlot != null -> HealthCrimson.copy(alpha = 0.78f)
                                else -> TorchAmber
                            },
                            primaryContentColor = if ((!meetsReqs && def.equipSlot != null) || (isFishingBait && !baitMeetsFishing)) ParchmentLight else ObsidianVoid,
                            onPrimary = { onUseItem(stack.itemId) },
                            secondaryLabel = when {
                                def.adminOnly -> null
                                isCastableRune -> if (isBound) "Bound" else "Bind"
                                else -> "Drop"
                            },
                            onSecondary = when {
                                def.adminOnly -> null
                                isCastableRune -> ({ onBindRune(stack.itemId) })
                                else -> ({ onDropItem(stack.itemId) })
                            },
                            onInspect = {
                                onInspectItem(
                                    InspectedItemRequest(
                                        itemId = stack.itemId,
                                        primaryActionLabel = actionLabel,
                                        onPrimaryAction = { onUseItem(stack.itemId) }
                                    )
                                )
                            }
                        )
                    }
                }
            }
        } else {
            val toolBagEntries = remember(state.toolBag) { state.toolBag.withStableKeys("bag_tool") }
            Surface(
                color = StoneSurface,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, ExpEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "Strapped Tool Bag • 50% weight (${formatOz(state.toolBagWeightOz())} oz) • Kept safe on death • Auto-used for Rope, Mining, Chopping & Fishing",
                    style = MaterialTheme.typography.labelSmall,
                    color = ExpEmerald,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            if (toolBagEntries.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("No tools in your Tool Bag. Buy a Rope or forge a Pickaxe.", style = MaterialTheme.typography.bodyMedium, color = ParchmentMuted)
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(toolBagEntries, key = { it.key }) { entry ->
                        val stack = entry.stack
                        val def = ItemCatalog.get(stack.itemId)
                        val sub = buildString {
                            append("${formatOz(def.carriedWeightOz() * stack.count)} oz (50% off)")
                            if (def.pickaxeTier > 0) append(" • Tier ${def.pickaxeTier} Pickaxe")
                            append(" • ${def.description}")
                        }
                        ItemActionRow(
                            stack = stack,
                            subtitleOverride = sub,
                            primaryLabel = if (def.id == "rope") "Climb" else "Use",
                            onPrimary = { onUseItem(stack.itemId) },
                            secondaryLabel = "Drop",
                            onSecondary = { onDropItem(stack.itemId) },
                            onInspect = {
                                onInspectItem(
                                    InspectedItemRequest(
                                        itemId = stack.itemId,
                                        primaryActionLabel = if (def.id == "rope") "Climb" else "Use",
                                        onPrimaryAction = { onUseItem(stack.itemId) }
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Waystone travel list: every town, unlocked ones can be travelled to for a fee. */
@Composable
private fun WaystoneContent(state: GameWorldState, onAction: (String) -> Unit) {
    val ws = com.example.game.engine.Waystones
    val here = ws.nearby(state)
    val fee = ws.fee(state.level)
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("waystone_panel")) {
        item {
            Text(
                "${ws.unlocked(state).size}/${ws.all.size} waystones unlocked • travel costs $fee gold",
                style = MaterialTheme.typography.labelMedium, color = TorchGold
            )
            Text("Touch a town's waystone once to add it to this list.", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
        }
        ws.all.forEach { w ->
            item {
                val open = ws.isUnlocked(state, w)
                val isHere = w == here
                Surface(
                    color = StoneSurface, shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (isHere) TorchGold else if (open) ExpEmerald.copy(alpha = 0.6f) else StoneBorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.town, color = if (open) ParchmentLight else ParchmentMuted, fontWeight = FontWeight.Bold)
                            Text(if (isHere) "You are here" else if (open) "Unlocked" else "Not yet found", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                        }
                        if (open && !isHere) {
                            OutlinedButton(
                                onClick = { onAction("waystone_travel:${w.id}") },
                                enabled = here != null && state.gold >= fee,
                                modifier = Modifier.testTag("waystone_go_${w.id}")
                            ) { Text("Travel", color = TorchGold) }
                        }
                    }
                }
            }
        }
    }
}

/** Fold-out experience chart: total XP for each level around the hero's own. */
@Composable
private fun ExperienceChartSection(level: Int) {
    var open by remember { mutableStateOf(false) }
    Text(
        if (open) "Experience chart ▴" else "Experience chart ▾",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = TorchGold,
        modifier = Modifier.clickable { open = !open }.padding(vertical = 4.dp).testTag("xp_chart_toggle")
    )
    if (!open) return
    val from = (level - 2).coerceAtLeast(1)
    val rows = com.example.game.model.ExperienceChart.rows(level + 12).filter { it.first >= from }
    Column(Modifier.fillMaxWidth().testTag("xp_chart")) {
        Row(Modifier.fillMaxWidth()) {
            Text("Level", Modifier.weight(0.7f), style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
            Text("Total XP", Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
            Text("To next", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
        }
        rows.forEach { (lv, total, step) ->
            val mine = lv == level
            val color = if (mine) TorchGold else if (lv < level) ParchmentMuted.copy(alpha = 0.6f) else ParchmentLight
            Row(Modifier.fillMaxWidth().background(if (mine) TorchGold.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)) {
                Text(if (mine) "▶ $lv" else "$lv", Modifier.weight(0.7f), style = MaterialTheme.typography.labelSmall, color = color)
                Text("%,d".format(total), Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall, color = color)
                Text("%,d".format(step), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = color)
            }
        }
    }
}

/** Blessing status, with a buy button while standing next to a temple priest. */
@Composable
private fun BlessingRow(state: GameWorldState, onAction: (String) -> Unit) {
    val blessed = com.example.game.engine.TempleBlessing.isBlessed(state)
    val near = com.example.game.engine.TempleBlessing.nearPriest(state)
    val cost = com.example.game.engine.TempleBlessing.cost(state.level)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                if (blessed) "✦ Blessed" else "No blessing",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (blessed) TorchGold else ParchmentMuted
            )
            Text(
                if (blessed) "Your next death costs 5% instead of 10%." else "Buy one from any temple priest: halves your next death's loss.",
                style = MaterialTheme.typography.labelSmall, color = ParchmentMuted
            )
        }
        if (!blessed && near) {
            OutlinedButton(onClick = { onAction("buy_blessing") }, modifier = Modifier.testTag("buy_blessing")) {
                Text("Bless ($cost g)", color = TorchGold)
            }
        }
    }
}

@Composable
private fun SkillsPanelContent(state: GameWorldState, onAction: (String) -> Unit = {}) {
    val meleeMult = String.format(Locale.US, "x%.2f DMG", state.attackSkillMultiplier(state.skills.melee.level))
    val distMult = String.format(Locale.US, "x%.2f DMG", state.attackSkillMultiplier(state.skills.distance.level))
    val magicMult = String.format(Locale.US, "x%.2f MAG", state.magicSkillMultiplier())
    val dodgePct = (state.shieldDodgeChance(isRanged = false) * 100).toInt()
    val twoHanded = state.isUsingTwoHandedWeapon()
    val dodgeBadge = if (twoHanded) "$dodgePct% DODGE (2H)" else "$dodgePct% DODGE"

    LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Surface(
                color = StoneSurface,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, TorchGold.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Character Level ${state.level}", style = MaterialTheme.typography.titleMedium, color = TorchGold)
                        Text(state.vocation.displayName, style = MaterialTheme.typography.labelLarge, color = ParchmentLight)
                    }
                    Text("XP: ${"%,d".format(state.xp)} / ${"%,d".format(state.nextLevelXp())}", style = MaterialTheme.typography.labelMedium, color = ParchmentMuted)
                    LinearProgressIndicator(
                        progress = { state.levelProgressFraction() },
                        color = ExpEmerald,
                        trackColor = ObsidianVoid,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        "${"%,d".format((state.nextLevelXp() - state.xp).coerceAtLeast(0))} XP to Level ${state.level + 1}",
                        style = MaterialTheme.typography.labelSmall, color = ExpEmerald
                    )
                    ExperienceChartSection(state.level)
                    BlessingRow(state, onAction)
                    com.example.game.engine.CityQuests.activeSummaries(state).forEach { (title, progress) ->
                        Text("📜 $title", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = TorchGold, modifier = Modifier.padding(top = 4.dp))
                        Text(progress, style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                    }
                    if (state.vocation == Vocation.ADVENTURER) {
                        Text(
                            text = if (state.level >= ORACLE_MIN_LEVEL) {
                                "Vocation Ceremony ready! Speak to The Oracle in Rookvale Temple."
                            } else {
                                "The Oracle in Rookvale Temple awaits at Level $ORACLE_MIN_LEVEL (${state.level}/$ORACLE_MIN_LEVEL)."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.level >= ORACLE_MIN_LEVEL) TorchGold else ParchmentMuted
                        )
                    }
                }
            }
        }
        item {
            SkillBarRow(
                name = "Magic Level",
                progress = state.skills.magic,
                barColor = Color(0xFFB37BFF),
                hint = "Magic XP: ${state.magicXp.toInt()} / ${state.magicXpToNext().toInt()} (spend MP casting & runecrafting) • Runes: Lv 1 Dart • Lv 4 Heal • Lv 7 HMM • Lv 12 GFB • Lv 15 SD",
                badgeText = magicMult,
                badgeColor = Color(0xFFB37BFF),
                progressFractionOverride = state.skills.magic.magicProgressFraction()
            )
        }
        item { SkillBarRow("Fist Fighting", state.skills.fist, Color(0xFFE8A468), "Unarmed combat mastery (+6% DMG per level above 10)", String.format(Locale.US, "x%.2f DMG", state.attackSkillMultiplier(state.skills.fist.level)), Color(0xFFE8A468)) }
        item { SkillBarRow("Club Fighting", state.skills.club, Color(0xFFD68C45), "Clubs & cudgels mastery (+6% DMG per level above 10)", String.format(Locale.US, "x%.2f DMG", state.attackSkillMultiplier(state.skills.club.level)), Color(0xFFD68C45)) }
        item { SkillBarRow("Sword Fighting", state.skills.sword, Color(0xFFE05A47), "Blades, dirks, longswords & claymores (+6% DMG per level above 10)", String.format(Locale.US, "x%.2f DMG", state.attackSkillMultiplier(state.skills.sword.level)), Color(0xFFE05A47)) }
        item { SkillBarRow("Axe Fighting", state.skills.axe, Color(0xFFEF7B45), "Axes, halberds, glaives & hatchets (+6% DMG per level above 10)", String.format(Locale.US, "x%.2f DMG", state.attackSkillMultiplier(state.skills.axe.level)), Color(0xFFEF7B45)) }
        item { SkillBarRow("Distance Fighting", state.skills.distance, Color(0xFF47B86E), "Multiplies bow, arbalest & javelin damage (+6% per level above 10)", distMult, Color(0xFF47B86E)) }
        item {
            SkillBarRow(
                name = "Shielding",
                progress = state.skills.shielding,
                barColor = Color(0xFF5CA8FF),
                hint = if (twoHanded) "Active Dodge stat • Penalized while wielding a 2H weapon (equip 1H + Shield for full Dodge)"
                else "Active Dodge stat • Full power with a Shield equipped; halved & penalized with 2H weapons",
                badgeText = dodgeBadge,
                badgeColor = if (twoHanded) TorchAmber else Color(0xFF5CA8FF)
            )
        }
        item { SkillBarRow("Fishing", state.skills.fishing, Color(0xFF4AD2D9), "Advances per line cast at the Fishing Pier") }
        item { SkillBarRow("Mining", state.skills.mining, TorchAmber, "Advances per Ore Vein strike; boosts ore yield") }
    }
}

@Composable
private fun SkillBarRow(
    name: String,
    progress: SkillProgress,
    barColor: Color,
    hint: String,
    badgeText: String? = null,
    badgeColor: Color = TorchGold,
    progressFractionOverride: Float? = null
) {
    val frac = progressFractionOverride ?: progress.progressFraction()
    val pct = (frac * 100).toInt()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StoneSurface, RoundedCornerShape(6.dp))
            .border(1.dp, StoneBorderLight.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = ParchmentLight)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier
                            .background(badgeColor.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                            .border(1.dp, badgeColor.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text("Lvl ${progress.level} ($pct%)", style = MaterialTheme.typography.labelLarge, color = TorchGold)
            }
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { frac },
            color = barColor,
            trackColor = ObsidianVoid,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
        )
        Spacer(Modifier.height(2.dp))
        Text(hint, style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
    }
}

@Composable
private fun ShopPanelContent(
    state: GameWorldState,
    onBuy: (String, Int) -> Unit,
    onSell: (String, Int) -> Unit,
    onInspectItem: (InspectedItemRequest) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var selectedQty by remember { mutableIntStateOf(1) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PanelTabChip("Buy Supplies", tab == 0, { tab = 0 }, Modifier.weight(1f))
            PanelTabChip("Sell Loot", tab == 1, { tab = 1 }, Modifier.weight(1f))
            Text("${state.gold} gp", style = MaterialTheme.typography.labelLarge, color = TorchGold)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Qty:",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = ParchmentMuted
            )
            listOf(1, 5, 10).forEach { qty ->
                val selected = selectedQty == qty
                Surface(
                    color = if (selected) TorchGold else StoneSurface,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (selected) TorchGold else StoneBorderLight.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .clickable { selectedQty = qty }
                        .testTag("shop_qty_$qty")
                ) {
                    Text(
                        text = "x$qty",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (selected) ObsidianVoid else ParchmentLight,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = if (selectedQty > 1) "Clamps to max valid" else "Single item",
                style = MaterialTheme.typography.labelSmall,
                color = ParchmentMuted,
                maxLines = 1
            )
        }
        if (tab == 0) {
            LazyColumn(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(VendorCatalog.stockFor(state.activeShopId).map { it.itemId }, key = { it }) { itemId ->
                    val def = ItemCatalog.get(itemId)
                    val unitPrice = GameEngine.shopBuyPrice(state, itemId)
                    val wt = if (def.isTool) "${formatOz(def.carriedWeightOz())} oz (Tool Bag)" else "${formatOz(def.weightOz)} oz"
                    val isBait = def.category == ItemCategory.FISHING_BAIT
                    val baitMeetsFish = !isBait || state.isAdmin || state.skills.fishing.level >= def.requiredFishingLevel
                    val shopSubtitle = if (isBait) {
                        val targetFish = def.baitTargetFishId?.let { ItemCatalog.get(it) }
                        val targetText = targetFish?.let { "Catches ${it.name} (+${it.restoreAmount} HP)" } ?: def.description
                        "$unitPrice gp • Fish Lv ${def.requiredFishingLevel} • $targetText • $wt"
                    } else {
                        val reqNote = if (def.equipSlot != null && def.requiredLevel > 1) " • Req Lv ${def.requiredLevel}" else ""
                        "$unitPrice gp • $wt$reqNote • ${def.description}"
                    }
                    val maxCanBuy = GameEngine.maxShopBuyQuantity(state, itemId, selectedQty)
                    val displayQty = if (maxCanBuy > 0) maxCanBuy else selectedQty
                    val totalPrice = unitPrice * displayQty
                    val buyLabel = if (displayQty > 1) "Buy x$displayQty (${totalPrice}g)" else "Buy ${unitPrice}g"
                    val inspectLabel = if (displayQty > 1) "Buy x$displayQty ($totalPrice gp)" else "Buy ($unitPrice gp)"
                    ItemActionRow(
                        stack = ItemStack(itemId, 1),
                        subtitleOverride = shopSubtitle,
                        subtitleColor = if (isBait && !baitMeetsFish) HealthCrimson else ParchmentMuted,
                        primaryLabel = buyLabel,
                        onPrimary = { onBuy(itemId, selectedQty) },
                        onInspect = {
                            onInspectItem(
                                InspectedItemRequest(
                                    itemId = itemId,
                                    primaryActionLabel = inspectLabel,
                                    onPrimaryAction = { onBuy(itemId, selectedQty) }
                                )
                            )
                        }
                    )
                }
            }
        } else {
            val sellableEntries = remember(state.toolBag, state.backpack) {
                state.allCarriedItems()
                    .filter { ItemCatalog.get(it.itemId).sellPrice > 0 }
                    .sortedByDescending { VendorCatalog.isPreferred(state.activeShopId, it.itemId) }
                    .withStableKeys("shop_sell")
            }
            if (sellableEntries.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("No sellable loot in your packs.", color = ParchmentMuted)
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(sellableEntries, key = { it.key }) { entry ->
                        val stack = entry.stack
                        val def = ItemCatalog.get(stack.itemId)
                        val bagTag = if (def.isTool) "Tool Bag • " else ""
                        val ownedTotal = state.itemCount(stack.itemId)
                        val sellQty = minOf(selectedQty, ownedTotal).coerceAtLeast(1)
                        val unitSell = GameEngine.shopSellPrice(state, stack.itemId)
                        val preferredTag = if (VendorCatalog.isPreferred(state.activeShopId, stack.itemId)) "Wanted! " else ""
                        val totalGain = unitSell * sellQty
                        val sellLabel = if (sellQty > 1) "Sell x$sellQty (+${totalGain}g)" else "Sell +${unitSell}g"
                        val inspectLabel = if (sellQty > 1) "Sell x$sellQty (+$totalGain gp)" else "Sell (+$unitSell gp)"
                        ItemActionRow(
                            stack = stack,
                            subtitleOverride = "$preferredTag${bagTag}Sells for $unitSell gp • ${formatOz(def.carriedWeightOz())} oz",
                            primaryLabel = sellLabel,
                            onPrimary = { onSell(stack.itemId, selectedQty) },
                            onInspect = {
                                onInspectItem(
                                    InspectedItemRequest(
                                        itemId = stack.itemId,
                                        primaryActionLabel = inspectLabel,
                                        onPrimaryAction = { onSell(stack.itemId, selectedQty) }
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LootCorpseContent(
    state: GameWorldState,
    corpse: CorpseEntity?,
    onLootItem: (String, Int) -> Unit,
    onLootGold: (String) -> Unit,
    onLootAll: (String) -> Unit,
    onInspectItem: (InspectedItemRequest) -> Unit,
    onLootNearby: () -> Unit = {}
) {
    if (corpse == null || (corpse.gold <= 0 && corpse.items.isEmpty())) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Corpse has already been looted.", color = ParchmentMuted)
        }
        return
    }
    val remainingCap = state.remainingCapOz()
    val totalStacks = corpse.items.size + if (corpse.gold > 0) 1 else 0
    var nowUptimeMs by remember(corpse.id) { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(corpse.id, corpse.expiresAtMs, corpse.publicAtMs, corpse.isPlayerCorpse) {
        if (!corpse.isPlayerCorpse && (corpse.expiresAtMs > 0L || corpse.publicAtMs > 0L)) {
            while (true) {
                nowUptimeMs = SystemClock.uptimeMillis()
                delay(250L)
            }
        }
    }
    val remainingMs = corpse.remainingMs(nowUptimeMs)
    val expiringSoon = corpse.isExpiringSoon(nowUptimeMs)
    val ownerLockedForMe = corpse.isOwnerLockedFor(state.saveId, nowUptimeMs)
    val ownerLockSecs = ((corpse.ownerLockRemainingMs(state.saveId, nowUptimeMs) + 999L) / 1000L).coerceAtLeast(1L)
    val ownerPublicCountdownMs = corpse.publicCountdownMs(nowUptimeMs)
    val isMyOwnedLoot = !corpse.isPlayerCorpse && !corpse.ownerPlayerId.isNullOrBlank() && corpse.ownerPlayerId == state.saveId
    val isUnlockedPublicOther = !corpse.isPlayerCorpse && !corpse.ownerPlayerId.isNullOrBlank() && corpse.ownerPlayerId != state.saveId && !ownerLockedForMe

    Column(modifier = Modifier.fillMaxWidth()) {
        if (ownerLockedForMe) {
            Surface(
                color = TorchAmber.copy(alpha = 0.20f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.2.dp, TorchAmber),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("corpse_owner_lock_badge")
            ) {
                Text(
                    text = "${corpse.ownerName ?: "Owner"}'s loot — unlocks for everyone in ${ownerLockSecs}s",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TorchGold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        } else if (isUnlockedPublicOther) {
            Surface(
                color = ExpEmerald.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, ExpEmerald.copy(alpha = 0.75f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("corpse_public_loot_badge")
            ) {
                Text(
                    text = "Public loot — anyone can claim!",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = ExpEmerald,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        } else if (isMyOwnedLoot && ownerPublicCountdownMs > 0L) {
            val mySecs = ((ownerPublicCountdownMs + 999L) / 1000L).coerceAtLeast(1L)
            Surface(
                color = TorchGold.copy(alpha = 0.12f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, TorchGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Your loot — becomes public in ${mySecs}s",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = TorchGold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        if (corpse.isPlayerCorpse || remainingMs != null) {
            val badgeBg = when {
                corpse.isPlayerCorpse -> TorchGold.copy(alpha = 0.14f)
                expiringSoon -> HealthCrimson.copy(alpha = 0.24f)
                else -> StoneSurface
            }
            val badgeBorder = when {
                corpse.isPlayerCorpse -> TorchGold.copy(alpha = 0.65f)
                expiringSoon -> HealthCrimson
                else -> StoneBorderDark
            }
            val badgeTextColor = when {
                corpse.isPlayerCorpse -> TorchGold
                expiringSoon -> Color(0xFFFF7B7B)
                else -> ParchmentMuted
            }
            val labelText = when {
                corpse.isPlayerCorpse -> "Your recovery corpse — protected from auto-despawn"
                remainingMs != null -> {
                    val totalSecs = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
                    val mins = totalSecs / 60L
                    val secs = totalSecs % 60L
                    if (expiringSoon) {
                        "Corpse vanishing in ${totalSecs}s — loot quickly!"
                    } else if (mins > 0L) {
                        "Unlooted corpse vanishes in ${mins}m ${secs.toString().padStart(2, '0')}s"
                    } else {
                        "Unlooted corpse vanishes in ${totalSecs}s"
                    }
                }
                else -> ""
            }
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, badgeBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("corpse_expiry_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (expiringSoon) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "Corpse Expiring Soon",
                            tint = Color(0xFFFF7B7B),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (expiringSoon) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = badgeTextColor
                    )
                }
            }
        }
        // Scrollable list of tappable loot items (plus tappable Gold Coins row)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (corpse.gold > 0) {
                item(key = "corpse_gold_${corpse.id}") {
                    val goldWeight = corpse.gold * 0.1
                    val canTakeAnyGold = remainingCap + 1e-6 >= 0.1
                    Surface(
                        color = StoneSurface,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            if (canTakeAnyGold) TorchGold.copy(alpha = 0.75f) else HealthCrimson.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(enabled = !ownerLockedForMe) { onLootGold(corpse.id) }
                            .testTag("corpse_gold_row")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(ObsidianVoid, RoundedCornerShape(4.dp))
                                    .border(1.dp, TorchGold.copy(alpha = 0.6f), RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MonetizationOn,
                                    contentDescription = "Gold Coins",
                                    tint = TorchGold,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Gold Coins x${corpse.gold}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TorchGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatOz(goldWeight)} oz • Tap to loot",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (canTakeAnyGold) ParchmentMuted else HealthCrimson
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (!ownerLockedForMe && canTakeAnyGold) TorchGold else StoneBorderDark,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = when {
                                        ownerLockedForMe -> "${ownerLockSecs}s"
                                        canTakeAnyGold -> "Take"
                                        else -> "Heavy"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (!ownerLockedForMe && canTakeAnyGold) ObsidianVoid else ParchmentMuted
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = corpse.items,
                key = { idx, stack -> "corpse_${corpse.id}_${idx}_${stack.itemId}_${stack.count}" }
            ) { index, stack ->
                val def = ItemCatalog.get(stack.itemId)
                val icon = remember(stack.itemId) { EntitySpriteAtlas.itemIcon(stack.itemId) }
                val unitWeight = def.carriedWeightOz()
                val stackWeight = unitWeight * stack.count
                val canTakeOne = remainingCap + 1e-6 >= unitWeight
                val canTakeAll = remainingCap + 1e-6 >= stackWeight

                Surface(
                    color = StoneSurface,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(
                        1.dp,
                        when {
                            canTakeAll -> StoneBorderLight.copy(alpha = 0.85f)
                            canTakeOne -> TorchAmber.copy(alpha = 0.7f)
                            else -> HealthCrimson.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clickable(enabled = !ownerLockedForMe) { onLootItem(corpse.id, index) }
                        .testTag("corpse_item_row_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PixelSpritePreview(
                            bitmap = icon,
                            modifier = Modifier
                                .size(36.dp)
                                .background(ObsidianVoid, RoundedCornerShape(4.dp))
                                .border(
                                    1.dp,
                                    if (def.proc != null) Color(def.proc.elementColor).copy(alpha = 0.85f) else StoneBorderDark,
                                    RoundedCornerShape(4.dp)
                                )
                                .clickable {
                                    onInspectItem(
                                        InspectedItemRequest(
                                            itemId = stack.itemId,
                                            primaryActionLabel = "Take Loot",
                                            onPrimaryAction = { onLootItem(corpse.id, index) }
                                        )
                                    )
                                }
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (stack.count > 1) "${def.name} x${stack.count}" else def.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (canTakeOne) ParchmentLight else ParchmentMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${formatOz(stackWeight)} oz")
                                    if (def.isTool) append(" (Tool Bag)")
                                    append(
                                        when {
                                            canTakeAll -> " • Tap to take"
                                            canTakeOne -> " • Partial fit"
                                            else -> " • Too heavy"
                                        }
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    canTakeAll -> ParchmentMuted
                                    canTakeOne -> TorchAmber
                                    else -> HealthCrimson
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .background(
                                    if (!ownerLockedForMe && canTakeOne) TorchAmber else StoneBorderDark,
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = when {
                                    ownerLockedForMe -> "${ownerLockSecs}s"
                                    canTakeOne -> "Take"
                                    else -> "Heavy"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (!ownerLockedForMe && canTakeOne) ObsidianVoid else ParchmentMuted
                            )
                        }
                    }
                }
            }
        }

        // Sticky Footer Bar — always visible even when Fallen Backpack holds 15+ items
        HorizontalDivider(color = StoneBorderDark, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StoneElevated)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val moreHere = com.example.game.engine.LootCollection.othersOnTile(state, corpse).size
            val nearbyCount = com.example.game.engine.LootCollection.lootableNearby(state, nowUptimeMs).size
            if (nearbyCount > 1) {
                OutlinedButton(
                    onClick = onLootNearby,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(48.dp).testTag("loot_nearby_button")
                ) { Text("Nearby ($nearbyCount)", color = TorchGold, maxLines = 1) }
            }
            if (moreHere > 0) {
                Text("+$moreHere here", style = MaterialTheme.typography.labelSmall, color = ParchmentLight, maxLines = 1)
            }
            Button(
                onClick = { onLootAll(corpse.id) },
                enabled = !ownerLockedForMe,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TorchGold,
                    contentColor = ObsidianVoid,
                    disabledContainerColor = StoneSurface,
                    disabledContentColor = ParchmentMuted
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("loot_all_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Inventory2,
                    contentDescription = null,
                    tint = if (ownerLockedForMe) ParchmentMuted else ObsidianVoid,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        ownerLockedForMe -> "LOOT PROTECTED (${ownerLockSecs}s)"
                        corpse.isPlayerCorpse -> "LOOT ALL ($totalStacks) — RECOVER BACKPACK"
                        else -> "LOOT ALL ($totalStacks)"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun PanelTabChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = if (selected) TorchGold else StoneSurface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (selected) TorchGold else StoneBorderLight),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) ObsidianVoid else ParchmentLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ItemActionRow(
    stack: ItemStack,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    subtitleOverride: String? = null,
    subtitleColor: Color = ParchmentMuted,
    accentBorderColor: Color? = null,
    primaryContainerColor: Color = TorchAmber,
    primaryContentColor: Color = ObsidianVoid,
    onInspect: (() -> Unit)? = null
) {
    val def = ItemCatalog.get(stack.itemId)
    val icon = remember(stack.itemId) { EntitySpriteAtlas.itemIcon(stack.itemId) }
    Surface(
        color = StoneSurface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, accentBorderColor ?: StoneBorderLight.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onInspect != null) Modifier.clickable(onClick = onInspect) else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PixelSpritePreview(
                bitmap = icon,
                modifier = Modifier
                    .size(34.dp)
                    .background(ObsidianVoid, RoundedCornerShape(4.dp))
                    .border(
                        1.dp,
                        accentBorderColor ?: StoneBorderDark,
                        RoundedCornerShape(4.dp)
                    )
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (stack.count > 1) "${def.name} x${stack.count}" else def.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = ParchmentLight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleOverride ?: "${formatOz(def.weightOz * stack.count)} oz • ${def.description}",
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = onPrimary,
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryContainerColor,
                    contentColor = primaryContentColor
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("item_action_primary_${stack.itemId}")
            ) {
                Text(primaryLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            }
            if (secondaryLabel != null && onSecondary != null) {
                Spacer(Modifier.width(4.dp))
                OutlinedButton(
                    onClick = onSecondary,
                    border = BorderStroke(1.dp, StoneBorderLight),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(secondaryLabel, style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                }
            }
        }
    }
}

@Composable
fun DeathPenaltyDialog(report: DeathReport, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = BasaltDark,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(2.dp, HealthCrimson),
            modifier = Modifier.fillMaxWidth().testTag("death_penalty_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.WarningAmber, null, tint = HealthCrimson, modifier = Modifier.size(40.dp))
                Text("YOU ARE DEAD", style = MaterialTheme.typography.headlineMedium, color = HealthCrimson)
                Text("You awakened inside the Rookvale Temple.", style = MaterialTheme.typography.bodyLarge, color = ParchmentLight)
                Surface(color = StoneSurface, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, StoneBorderLight), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("• Penalty: -10% XP (-${report.xpLost} XP) & -10% skill progress", style = MaterialTheme.typography.labelMedium, color = HealthCrimson)
                        if (report.droppedItemsCount > 0) {
                            Text(
                                "• ${report.droppedItemsCount} lost backpack item(s) were claimed by Mortis at the Temple of Reapers (NW of Sanctuary Plaza). Buy them back for gold anytime.",
                                style = MaterialTheme.typography.labelMedium,
                                color = TorchGold
                            )
                        } else {
                            Text(
                                "• Your backpack was empty — no items were lost to the Reapers.",
                                style = MaterialTheme.typography.labelMedium,
                                color = TorchGold
                            )
                        }
                        if (report.droppedGold > 0) {
                            Text("• Carried purse gold lost: ${String.format(Locale.US, "%,d", report.droppedGold)} gp", style = MaterialTheme.typography.labelSmall, color = HealthCrimson)
                        }
                        if (report.safeBankGold > 0L) {
                            Text("• Your ${String.format(Locale.US, "%,d", report.safeBankGold)} gp in the Bank Vault stayed completely safe and can pay Mortis directly.", style = MaterialTheme.typography.labelSmall, color = ExpEmerald)
                        }
                        Text("• Your equipped gear & strapped Tool Bag (Rope, Pickaxes, Hatchet, Rod) remained safe with you.", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                    }
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = TorchGold, contentColor = ObsidianVoid),
                    modifier = Modifier.fillMaxWidth().testTag("death_respawn_continue_button")
                ) {
                    Text("RISE AT TEMPLE", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

internal data class KeyedItemStack(
    val key: String,
    val stack: ItemStack
)

/**
 * Produces an immutable list snapshot with deterministic, guaranteed-unique LazyColumn keys
 * even when duplicate non-stackable items exist or when the last item of a stack is removed.
 */
internal fun List<ItemStack>.withStableKeys(prefix: String): List<KeyedItemStack> {
    val snapshot = this.toList()
    val seenPerId = HashMap<String, Int>(snapshot.size)
    val result = ArrayList<KeyedItemStack>(snapshot.size)
    for (stack in snapshot) {
        if (stack.itemId.isBlank() || stack.count <= 0) continue
        val occurrence = seenPerId[stack.itemId] ?: 0
        seenPerId[stack.itemId] = occurrence + 1
        val defName = ItemCatalog.get(stack.itemId).name
        result.add(KeyedItemStack(key = "${prefix}_${stack.itemId}_${defName}_$occurrence", stack = stack))
    }
    return result.toList()
}

fun formatOz(value: Double): String = String.format(Locale.US, "%.1f", value)

@Composable
private fun HarborFerryPanelContent(
    state: GameWorldState,
    onBoardFerry: (String) -> Unit
) {
    val currentPort = state.activeHarborPortId?.let { com.example.game.world.WorldMaps.harborPortById(it) }
    val ports = remember { com.example.game.world.WorldMaps.harborPorts }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = currentPort?.let { "Docked at ${it.name} (${it.captainName}) — Free coastal passage across all continents:" }
                ?: "Select any coastal harbor port across Rookvale's oceans:",
            style = MaterialTheme.typography.labelMedium,
            color = ParchmentMuted
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 228.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(ports, key = { it.id }) { port ->
                val isCurrent = port.id == currentPort?.id
                val region = com.example.game.world.WorldMaps.regions[port.regionId]
                val dangerColor = when {
                    port.dangerSeverity <= 1 -> ExpEmerald
                    port.dangerSeverity == 2 -> TorchGold
                    port.dangerSeverity == 3 -> Color(0xFFFF8A3D)
                    else -> HealthCrimson
                }
                Surface(
                    color = if (isCurrent) StoneElevated else StoneSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (isCurrent) TorchGold else StoneBorderDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = port.name,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (isCurrent) TorchGold else ParchmentLight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = port.recommendedLevel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = dangerColor
                                )
                            }
                            Text(
                                text = "${region?.displayName ?: port.regionId} • ${port.description}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isCurrent) {
                            Text(
                                text = "DOCKED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = TorchGold,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        } else {
                            Button(
                                onClick = { onBoardFerry(port.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ManaSapphire,
                                    contentColor = ParchmentLight
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("ferry_sail_${port.id}")
                            ) {
                                Text("SAIL", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaperTemplePanelContent(
    state: GameWorldState,
    onBuyBackItem: (String) -> Unit,
    onBuyBackAll: () -> Unit,
    onDiscardItem: (String) -> Unit,
    onInspectItem: (InspectedItemRequest) -> Unit
) {
    val reaperAccent = Color(0xFFB388FF)
    val reaperSurface = Color(0xFF181426)
    val reaperBorder = Color(0xFF4A3770)
    val vault = state.reaperVault
    val totalFee = remember(vault) { GameEngine.reaperTotalReclaimFee(vault) }
    val combinedGold = state.gold.toLong().coerceAtLeast(0L) + state.bankGold.coerceAtLeast(0L)
    val keyedVault = remember(vault) { vault.withStableKeys("reaper") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header flavor & gold summary bar (Carried + Bank Vault — Mortis draws seamlessly from both)
        Surface(
            color = reaperSurface,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, reaperBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Mortis, Keeper of Reapers — \"Death claims what falls, yet gold restores all.\"",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = reaperAccent
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.MonetizationOn,
                                contentDescription = "Carried Gold",
                                tint = TorchGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Purse: ${String.format(Locale.US, "%,d", state.gold)} gp",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = TorchGold
                            )
                        }
                        Text(
                            text = "Bank: ${String.format(Locale.US, "%,d", state.bankGold)} gp",
                            style = MaterialTheme.typography.labelMedium,
                            color = ExpEmerald
                        )
                    }
                    if (vault.isNotEmpty()) {
                        val canAffordAll = combinedGold >= totalFee.toLong()
                        Button(
                            onClick = onBuyBackAll,
                            enabled = canAffordAll,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = reaperAccent,
                                contentColor = ObsidianVoid,
                                disabledContainerColor = StoneElevated,
                                disabledContentColor = ParchmentMuted
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reaper_buy_all_button")
                        ) {
                            Text(
                                text = "RECLAIM ALL (${String.format(Locale.US, "%,d", totalFee)} gp)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
                            )
                        }
                    }
                }
            }
        }

        if (keyedVault.isEmpty()) {
            Surface(
                color = StoneSurface,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, StoneBorderDark),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reaper_vault_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Inventory2,
                        contentDescription = "Empty Reaper Vault",
                        tint = reaperAccent.copy(alpha = 0.7f),
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = "The Soul Basin is empty",
                        style = MaterialTheme.typography.titleMedium,
                        color = ParchmentLight
                    )
                    Text(
                        text = "Items lost upon death are safely stored here across sessions for gold buyback.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ParchmentMuted
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 196.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(keyedVault, key = { it.key }) { entry ->
                    val stack = entry.stack
                    val def = ItemCatalog.get(stack.itemId)
                    val fee = GameEngine.reaperReclaimFeeForStack(stack)
                    val icon = remember(def.id) { EntitySpriteAtlas.itemIcon(def.id) }
                    val canAfford = combinedGold >= fee.toLong()
                    val weightOz = def.weightOz * stack.count

                    Surface(
                        color = StoneSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, reaperBorder.copy(alpha = 0.75f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onInspectItem(
                                        InspectedItemRequest(
                                            itemId = stack.itemId,
                                            primaryActionLabel = "Buy Back (${String.format(Locale.US, "%,d", fee)} gp)",
                                            onPrimaryAction = { onBuyBackItem(stack.itemId) }
                                        )
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PixelSpritePreview(
                                bitmap = icon,
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(ObsidianVoid, RoundedCornerShape(4.dp))
                                    .border(1.dp, reaperAccent.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (stack.count > 1) "${def.name} x${stack.count}" else def.name,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = ParchmentLight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatOz(weightOz)} oz • Fee: ${String.format(Locale.US, "%,d", fee)} gp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (canAfford) TorchGold else HealthCrimson,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onBuyBackItem(stack.itemId) },
                                enabled = canAfford,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TorchGold,
                                    contentColor = ObsidianVoid,
                                    disabledContainerColor = StoneElevated,
                                    disabledContentColor = ParchmentMuted
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("reaper_buy_${stack.itemId}")
                            ) {
                                Text(
                                    text = "${String.format(Locale.US, "%,d", fee)} gp",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
                                )
                            }
                            IconButton(
                                onClick = { onDiscardItem(stack.itemId) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("reaper_discard_${stack.itemId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Discard ${def.name}",
                                    tint = ParchmentMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}




// =========================================================================================
// Townsfolk panels
// =========================================================================================

@Composable
private fun HuntBoardContent(state: GameWorldState, onAction: (String) -> Unit) {
    val active = NpcInteractions.activeContract(state)
    val kills = NpcInteractions.huntKills(state)
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.testTag("hunt_board")
    ) {
        if (active != null) {
            item(key = "active") {
                Surface(
                    color = StoneSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.5.dp, TorchGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ACTIVE: ${active.title}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = TorchGold)
                        Text("Slay ${active.count} ${active.target.displayName} • $kills/${active.count}", style = MaterialTheme.typography.bodySmall, color = ParchmentLight)
                        LinearProgressIndicator(
                            progress = { (kills.toFloat() / active.count).coerceIn(0f, 1f) },
                            color = ExpEmerald,
                            trackColor = StoneBorderDark,
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                        Text(active.hint, style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onAction("hunt_turn_in") },
                                enabled = kills >= active.count,
                                colors = ButtonDefaults.buttonColors(containerColor = TorchGold, contentColor = ObsidianVoid),
                                modifier = Modifier.weight(1f).height(44.dp).testTag("hunt_turn_in")
                            ) { Text("Claim ${active.goldReward} gp + ${active.xpReward} XP", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            OutlinedButton(
                                onClick = { onAction("hunt_abandon") },
                                modifier = Modifier.height(44.dp).testTag("hunt_abandon")
                            ) { Text("Abandon", color = ParchmentLight) }
                        }
                    }
                }
            }
        }
        item(key = "header") {
            Text(
                "Contracts completed: ${NpcInteractions.huntsCompleted(state)}",
                style = MaterialTheme.typography.labelSmall,
                color = ParchmentMuted
            )
        }
        items(HuntContracts.forBoard(com.example.game.engine.HuntBoards.fromPanelId(state.activeShopId).id), key = { it.id }) { c ->
            val unlocked = state.level >= c.minLevel
            val isActive = active?.id == c.id
            Surface(
                color = StoneSurface.copy(alpha = if (unlocked) 1f else 0.5f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (c.target.isBoss) HealthCrimson.copy(alpha = 0.7f) else StoneBorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = if (c.target.isBoss) HealthCrimson else ParchmentLight)
                        Text(
                            "Slay ${c.count} ${c.target.displayName} • ${c.goldReward} gp + ${c.xpReward} XP • Lv ${c.minLevel}+",
                            style = MaterialTheme.typography.labelSmall,
                            color = ParchmentMuted
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onAction("hunt_accept:${c.id}") },
                        enabled = unlocked && active == null,
                        colors = ButtonDefaults.buttonColors(containerColor = ExpEmerald, contentColor = ObsidianVoid),
                        modifier = Modifier.height(40.dp).testTag("hunt_accept_${c.id}")
                    ) { Text(if (isActive) "Active" else if (unlocked) "Accept" else "Lv ${c.minLevel}") }
                }
            }
        }
    }
}

@Composable
private fun BestiaryContent(state: GameWorldState, onAction: (String) -> Unit) {
    val entries = NpcInteractions.bestiaryEntries(state)
    if (entries.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "Slay creatures and Sage Ilsa will record them. Finish an entry (${Bestiary.REGULAR_KILLS} kills, or ${Bestiary.BOSS_KILLS} for bosses) for gold and +${(Bestiary.DAMAGE_BONUS * 100).toInt()}% damage against that creature.",
                color = ParchmentMuted,
                style = MaterialTheme.typography.bodySmall
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.testTag("bestiary")
    ) {
        items(entries, key = { it.name }) { type ->
            val kills = NpcInteractions.kills(state, type)
            val needed = Bestiary.killsNeeded(type)
            val claimed = NpcInteractions.isClaimed(state, type)
            val ready = !claimed && kills >= needed
            Surface(
                color = StoneSurface,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (ready) TorchGold else StoneBorderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(type.displayName, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = if (type.isBoss) HealthCrimson else ParchmentLight)
                        Text(
                            if (claimed) "Recorded • +${(Bestiary.DAMAGE_BONUS * 100).toInt()}% damage • $kills slain" else "${kills.coerceAtMost(needed)}/$needed slain",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (claimed) ExpEmerald else ParchmentMuted
                        )
                        if (!claimed) {
                            LinearProgressIndicator(
                                progress = { (kills.toFloat() / needed).coerceIn(0f, 1f) },
                                color = TorchAmber,
                                trackColor = StoneBorderDark,
                                modifier = Modifier.fillMaxWidth().height(5.dp)
                            )
                        }
                    }
                    if (ready) {
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { onAction("bestiary_claim:${type.name}") },
                            colors = ButtonDefaults.buttonColors(containerColor = TorchGold, contentColor = ObsidianVoid),
                            modifier = Modifier.height(40.dp).testTag("bestiary_claim_${type.name}")
                        ) { Text("Record +${Bestiary.goldReward(type)}g") }
                    }
                }
            }
        }
    }
}

/** Settings drawer: how much the game picks up for you after a kill. */
@Composable
private fun AutoLootSettingsSection(state: GameWorldState, onAction: (String) -> Unit) {
    val mode = com.example.game.engine.LootCollection.mode(state)
    val remembered = com.example.game.engine.LootCollection.rememberedNames(state)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("autoloot_settings")) {
        Text("AUTO-LOOT", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = TorchGold)
        Text(
            "Picks up loot when you kill something within 2 tiles. \"Picked items\" means items you've taken by hand before.",
            style = MaterialTheme.typography.labelSmall, color = ParchmentMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            com.example.game.engine.AutoLootMode.entries.forEach { m ->
                val selected = m == mode
                OutlinedButton(
                    onClick = { onAction("autoloot_mode:${m.name}") },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) TorchGold else androidx.compose.ui.graphics.Color.Transparent,
                        contentColor = if (selected) ObsidianVoid else ParchmentLight
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.weight(1f).height(44.dp).testTag("autoloot_${m.name.lowercase()}")
                ) { Text(m.label, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelSmall) }
            }
        }
        if (remembered.isNotEmpty()) {
            Text(
                "Remembered (${remembered.size}): ${remembered.take(8).joinToString(", ")}${if (remembered.size > 8) "…" else ""}",
                style = MaterialTheme.typography.labelSmall, color = ParchmentLight, maxLines = 3, overflow = TextOverflow.Ellipsis
            )
            OutlinedButton(onClick = { onAction("autoloot_forget") }, modifier = Modifier.height(40.dp).testTag("autoloot_forget")) {
                Text("Forget remembered items", color = ParchmentLight)
            }
        }
    }
}
