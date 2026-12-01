package com.example.game.multiplayer

import com.example.game.model.BOSS_CORPSE_LIFETIME_MS
import com.example.game.model.CorpseEntity
import com.example.game.model.DEFAULT_REGION_ID
import com.example.game.model.ItemStack
import com.example.game.model.LOOT_OWNER_PROTECTION_MS
import com.example.game.model.REGULAR_CORPSE_LIFETIME_MS
import com.example.game.model.normalizeRegionId
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max

/**
 * Supabase Realtime WebSocket manager over OkHttp implementing Phoenix Channels v1 (Presence + Broadcast).
 * - Partitioned per floor ("realtime:rookvale:floor:<floor>") plus shared "realtime:rookvale:world" for callouts/world chat.
 * - Deterministic host election via Presence joinedAt timestamps.
 * - Automatic offline solo fallback if credentials are unset/invalid or network disconnects.
 */
class RealtimeMultiplayerManager(
    private val scope: CoroutineScope,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val animClockProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val moshi = Moshi.Builder().build()
    private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    private val _uiState = MutableStateFlow(MultiplayerUiState())
    val uiState: StateFlow<MultiplayerUiState> = _uiState.asStateFlow()

    private val _monsterSyncEvents = MutableSharedFlow<Pair<Int, List<SyncedMonsterSnapshot>>>(extraBufferCapacity = 32)
    val monsterSyncEvents: SharedFlow<Pair<Int, List<SyncedMonsterSnapshot>>> = _monsterSyncEvents.asSharedFlow()

    private val _monsterHitEvents = MutableSharedFlow<RemoteMonsterHitEvent>(extraBufferCapacity = 64)
    val monsterHitEvents: SharedFlow<RemoteMonsterHitEvent> = _monsterHitEvents.asSharedFlow()

    private val _monsterAttackEvents = MutableSharedFlow<RemoteMonsterAttackEvent>(extraBufferCapacity = 64)
    val monsterAttackEvents: SharedFlow<RemoteMonsterAttackEvent> = _monsterAttackEvents.asSharedFlow()

    private val _playerActionFxEvents = MutableSharedFlow<RemotePlayerActionFxEvent>(extraBufferCapacity = 64)
    val playerActionFxEvents: SharedFlow<RemotePlayerActionFxEvent> = _playerActionFxEvents.asSharedFlow()

    private val _lootSpawnEvents = MutableSharedFlow<SharedLootSpawnEvent>(extraBufferCapacity = 64)
    val lootSpawnEvents: SharedFlow<SharedLootSpawnEvent> = _lootSpawnEvents.asSharedFlow()

    private val _lootClaimEvents = MutableSharedFlow<SharedLootClaimEvent>(extraBufferCapacity = 64)
    val lootClaimEvents: SharedFlow<SharedLootClaimEvent> = _lootClaimEvents.asSharedFlow()

    private val _tradeSignalEvents = MutableSharedFlow<TradeSignalEvent>(extraBufferCapacity = 64)
    val tradeSignalEvents: SharedFlow<TradeSignalEvent> = _tradeSignalEvents.asSharedFlow()
    private val _partySignalEvents = MutableSharedFlow<PartySignal>(extraBufferCapacity = 32)
    val partySignalEvents: SharedFlow<PartySignal> = _partySignalEvents.asSharedFlow()

    private val refCounter = AtomicLong(1L)
    private var activeWebSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0

    @Volatile
    private var sessionActive = false
    @Volatile
    private var currentFloor = 0
    @Volatile
    private var currentRegionId = DEFAULT_REGION_ID
    @Volatile
    private var floorJoinedAtMs = 0L
    @Volatile
    private var latestLocalPayload: LocalPlayerPresencePayload? = null

    /**
     * Admins as reported by the server roster (`players.is_admin`), keyed by player id with the
     * normalized character name as value. Realtime frames are unauthenticated, so a client's own
     * `isAdmin` claim is only honored when its id AND name match a server-verified admin.
     */
    @Volatile
    private var verifiedAdmins: Map<String, String> = emptyMap()

    private fun adminNameKey(name: String?): String = name.orEmpty().trim().lowercase()

    internal fun isVerifiedAdmin(playerId: String?, name: String?): Boolean {
        val id = playerId?.trim().orEmpty()
        if (id.isEmpty()) return false
        return verifiedAdmins[id]?.let { it == adminNameKey(name) } == true
    }

    internal fun updateVerifiedAdmins(polled: List<RemotePlayerState>) {
        val next = verifiedAdmins.toMutableMap()
        for (p in polled) {
            if (p.playerId.isBlank()) continue
            if (p.isAdmin) next[p.playerId] = adminNameKey(p.name) else next.remove(p.playerId)
        }
        verifiedAdmins = next
    }
    @Volatile
    private var lastChatSentMs = 0L
    @Volatile
    private var lastPresenceTrackMs = 0L
    @Volatile
    private var lastWorldPresenceTrackMs = 0L

    private val presenceMap = LinkedHashMap<String, RemotePlayerState>()
    private val polledOnlyIds = LinkedHashSet<String>()
    private val realtimeLastRxMs = HashMap<String, Long>()
    private val realmPresenceMap = LinkedHashMap<String, RemotePlayerState>()
    private val realmPolledOnlyIds = LinkedHashSet<String>()
    private val realmRealtimeLastRxMs = HashMap<String, Long>()
    private val topicJoinRefs = HashMap<String, String>()
    private val joinedTopics = HashSet<String>()
    private val nearbyNotifiedPlayers = LinkedHashMap<String, String>()
    private val pendingHeartbeatSentMs = HashMap<String, Long>()

    companion object {
        private const val NEARBY_ENTER_TILES = 24
        private const val NEARBY_EXIT_TILES = 32
        private const val PRESENCE_RETRACK_MIN_MS = 2_500L
        private const val WORLD_PRESENCE_RETRACK_MIN_MS = 8_000L
        private const val HEARTBEAT_INTERVAL_MS = 8_000L
        private const val POLLED_STALE_MS = 65_000L
        private const val REALTIME_PRIORITY_WINDOW_MS = 8_000L
        const val MOVEMENT_BROADCAST_EVENT = "player_move"

        internal fun reconnectBackoffMs(attempt: Int): Long = when (attempt) {
            0 -> 600L
            1 -> 1_500L
            2 -> 3_000L
            else -> 6_000L
        }
    }

    enum class RetryResult {
        CONNECTING,
        ALREADY_ONLINE,
        MISSING_CREDENTIALS
    }

    fun connect(initialPayload: LocalPlayerPresencePayload) {
        sessionActive = true
        val normalized = initialPayload.copy(
            regionId = normalizeRegionId(initialPayload.regionId),
            lastSeenMs = if (initialPayload.lastSeenMs > 0L) initialPayload.lastSeenMs else nowProvider()
        )
        latestLocalPayload = normalized
        currentFloor = normalized.floor
        currentRegionId = normalized.regionId
        floorJoinedAtMs = normalized.joinedAt
        lastPresenceTrackMs = 0L
        reconnectAttempt = 0
        reconnectJob?.cancel()
        reconnectJob = null

        if (!MultiplayerConfig.isConfigured()) {
            transitionToOfflineSolo(localPlayerId = normalized.playerId)
            return
        }
        openSocket()
    }

    fun ensureConnectedOrRetry(payload: LocalPlayerPresencePayload): RetryResult {
        sessionActive = true
        val normalized = payload.copy(
            regionId = normalizeRegionId(payload.regionId),
            joinedAt = if (floorJoinedAtMs > 0L) floorJoinedAtMs else payload.joinedAt,
            lastSeenMs = nowProvider()
        )
        latestLocalPayload = normalized
        currentFloor = normalized.floor
        currentRegionId = normalized.regionId
        if (floorJoinedAtMs == 0L) floorJoinedAtMs = normalized.joinedAt

        if (!MultiplayerConfig.isConfigured()) {
            transitionToOfflineSolo(localPlayerId = normalized.playerId)
            return RetryResult.MISSING_CREDENTIALS
        }
        if (_uiState.value.status == ConnectionStatus.ONLINE && activeWebSocket != null) {
            broadcastLocalState(normalized)
            return RetryResult.ALREADY_ONLINE
        }
        reconnectAttempt = 0
        reconnectJob?.cancel()
        reconnectJob = null
        openSocket()
        return RetryResult.CONNECTING
    }

    fun disconnect() {
        sessionActive = false
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        heartbeatJob = null
        reconnectJob = null
        activeWebSocket?.close(1000, "Session ended")
        activeWebSocket = null
        synchronized(topicJoinRefs) {
            topicJoinRefs.clear()
            joinedTopics.clear()
            pendingHeartbeatSentMs.clear()
        }
        synchronized(presenceMap) {
            presenceMap.clear()
            polledOnlyIds.clear()
            realtimeLastRxMs.clear()
            realmPresenceMap.clear()
            realmPolledOnlyIds.clear()
            realmRealtimeLastRxMs.clear()
            nearbyNotifiedPlayers.clear()
        }
        val localId = latestLocalPayload?.playerId.orEmpty()
        transitionToOfflineSolo(localPlayerId = localId)
    }

    fun switchFloor(newFloor: Int, updatedPayload: LocalPlayerPresencePayload) {
        val oldFloor = currentFloor
        val normalized = updatedPayload.copy(
            floor = newFloor,
            regionId = normalizeRegionId(updatedPayload.regionId),
            lastSeenMs = nowProvider()
        )
        latestLocalPayload = normalized
        currentFloor = newFloor
        currentRegionId = normalized.regionId
        floorJoinedAtMs = normalized.joinedAt
        lastPresenceTrackMs = 0L

        synchronized(presenceMap) {
            presenceMap.clear()
            polledOnlyIds.clear()
            realtimeLastRxMs.clear()
            nearbyNotifiedPlayers.clear()
        }
        recomputePresenceAndHost()

        val ws = activeWebSocket
        if (ws != null && _uiState.value.status == ConnectionStatus.ONLINE) {
            if (oldFloor != newFloor) {
                val oldTopic = MultiplayerConfig.floorChannelTopic(oldFloor)
                sendBroadcast(
                    ws,
                    oldTopic,
                    "player_leave",
                    mapOf("playerId" to normalized.playerId, "floor" to oldFloor)
                )
                sendPhoenixFrame(ws, oldTopic, "phx_leave", emptyMap())
                synchronized(topicJoinRefs) {
                    topicJoinRefs.remove(oldTopic)
                    joinedTopics.remove(oldTopic)
                }
            }
            joinFloorChannel(ws, newFloor)
            if (!normalized.isSpectator) {
                trackWorldPresence(ws)
                sendBroadcast(ws, MultiplayerConfig.WORLD_CHANNEL_TOPIC, "player_state", playerPayloadToMap(normalized))
            }
        }
    }

    /**
     * High-frequency lightweight movement broadcast (`ack = false` on the floor channel).
     * Streams only the compact live movement/visual fields every 120ms while moving
     * (and immediately on step completion, direction change, or stop) without touching Postgres
     * or spamming Presence re-tracks.
     */
    fun broadcastMovementPacket(payload: LocalPlayerPresencePayload) {
        val now = nowProvider()
        val wasSpectator = latestLocalPayload?.isSpectator == true
        val normalized = payload.copy(
            regionId = normalizeRegionId(payload.regionId),
            joinedAt = floorJoinedAtMs,
            lastSeenMs = now
        )
        latestLocalPayload = normalized
        currentRegionId = normalized.regionId
        refreshNearbyNotifications()

        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return

        // Spectator Mode: untrack and suppress all outgoing movement packets so other players never see Admin
        if (normalized.isSpectator) {
            if (!wasSpectator) {
                untrackLocalPresenceAndNotifyLeave(ws, currentFloor, normalized.playerId)
            }
            return
        }
        if (wasSpectator) {
            trackLocalPresence(ws, currentFloor)
            trackWorldPresence(ws)
        }

        val compactBody = movementPayloadToMap(normalized)
        sendBroadcast(ws, MultiplayerConfig.floorChannelTopic(currentFloor), MOVEMENT_BROADCAST_EVENT, compactBody)
    }

    fun broadcastLocalState(payload: LocalPlayerPresencePayload) {
        val now = nowProvider()
        val wasSpectator = latestLocalPayload?.isSpectator == true
        val normalized = payload.copy(
            regionId = normalizeRegionId(payload.regionId),
            joinedAt = floorJoinedAtMs,
            lastSeenMs = now
        )
        latestLocalPayload = normalized
        currentRegionId = normalized.regionId
        refreshNearbyNotifications()

        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return

        // Spectator Mode: immediately hide from remote clients via Presence untrack + player_leave
        if (normalized.isSpectator) {
            if (!wasSpectator) {
                untrackLocalPresenceAndNotifyLeave(ws, currentFloor, normalized.playerId)
            }
            return
        }

        val body = playerPayloadToMap(normalized)
        sendBroadcast(ws, MultiplayerConfig.floorChannelTopic(currentFloor), "player_state", body)
        if (wasSpectator || now - lastPresenceTrackMs >= PRESENCE_RETRACK_MIN_MS) {
            lastPresenceTrackMs = now
            trackLocalPresence(ws, currentFloor)
        }
        if (wasSpectator || now - lastWorldPresenceTrackMs >= WORLD_PRESENCE_RETRACK_MIN_MS) {
            lastWorldPresenceTrackMs = now
            trackWorldPresence(ws)
            sendBroadcast(ws, MultiplayerConfig.WORLD_CHANNEL_TOPIC, "player_state", body)
        }
    }

    /**
     * Merges active players discovered by the 2-second REST fallback poll on `public.players`.
     * Preserves fresher Realtime Broadcast/Presence updates while keeping visibility rock-solid
     * even if WebSocket packets drop or a client is still reconnecting.
     */
    fun mergePolledPlayers(
        polled: List<RemotePlayerState>,
        localFloor: Int,
        localRegionId: String,
        localPlayerId: String,
        localPlayerName: String
    ) {
        updateVerifiedAdmins(polled)
        val normalizedRegion = normalizeRegionId(localRegionId)
        if (localFloor != currentFloor) return
        val now = nowProvider()
        val animNow = animClockProvider()
        val staleCutoff = now - POLLED_STALE_MS
        val freshPolledIds = HashSet<String>()
        val freshRealmPolledIds = HashSet<String>()

        synchronized(presenceMap) {
            for (raw in polled) {
                if (raw.isSpectator) continue
                if (!MultiplayerSanitizer.isValidFloor(raw.floor)) continue
                if (raw.lastSeenMs in 1L until staleCutoff) continue
                if (isSelfIdentity(raw.playerId, raw.name, localPlayerId, localPlayerName)) continue

                val rpRegion = normalizeRegionId(raw.regionId)
                val effectiveLastSeen = if (raw.lastSeenMs > 0L) raw.lastSeenMs else now

                // 1. Realm-wide roster: track every active online player across all valid floors
                freshRealmPolledIds.add(raw.playerId)
                val existingRealm = realmPresenceMap[raw.playerId]
                if (existingRealm == null) {
                    realmPresenceMap[raw.playerId] = raw.copy(
                        regionId = rpRegion,
                        prevX = raw.x,
                        prevY = raw.y,
                        targetX = raw.x,
                        targetY = raw.y,
                        lastMoveMs = animNow,
                        networkReceivedMs = animNow,
                        lastSeenMs = effectiveLastSeen
                    )
                    realmPolledOnlyIds.add(raw.playerId)
                } else {
                    val isRealmPolledOnly = raw.playerId in realmPolledOnlyIds
                    val lastRealmRt = realmRealtimeLastRxMs[raw.playerId]
                    val hasFreshRealmRt = lastRealmRt != null && (animNow - lastRealmRt) < REALTIME_PRIORITY_WINDOW_MS
                    if (!hasFreshRealmRt && (isRealmPolledOnly || effectiveLastSeen >= existingRealm.lastSeenMs)) {
                        realmPresenceMap[raw.playerId] = existingRealm.copy(
                            name = raw.name,
                            level = raw.level,
                            vocation = raw.vocation,
                            tunicColorIndex = raw.tunicColorIndex,
                            hairColorIndex = raw.hairColorIndex,
                            x = raw.x,
                            y = raw.y,
                            floor = raw.floor,
                            regionId = rpRegion,
                            hp = raw.hp,
                            maxHp = raw.maxHp,
                            lastSeenMs = maxOf(existingRealm.lastSeenMs, effectiveLastSeen)
                        )
                    }
                }

                // 2. Floor-local roster: strictly filter by compatible floor & region
                if (!isRegionVisible(raw.floor, rpRegion, localFloor, normalizedRegion)) continue

                freshPolledIds.add(raw.playerId)
                val existing = presenceMap[raw.playerId]
                if (existing == null) {
                    presenceMap[raw.playerId] = raw.copy(
                        regionId = rpRegion,
                        prevX = raw.x,
                        prevY = raw.y,
                        targetX = raw.x,
                        targetY = raw.y,
                        lastMoveMs = animNow,
                        networkReceivedMs = animNow,
                        lastSeenMs = effectiveLastSeen
                    )
                    polledOnlyIds.add(raw.playerId)
                } else {
                    val isPolledOnly = raw.playerId in polledOnlyIds
                    val lastRtRx = realtimeLastRxMs[raw.playerId]
                    val hasActiveRealtimeStream = lastRtRx != null && (animNow - lastRtRx) < REALTIME_PRIORITY_WINDOW_MS
                    // Never overwrite live Realtime Broadcast coordinates with stale public.players DB rows
                    if (!hasActiveRealtimeStream && (isPolledOnly || effectiveLastSeen >= existing.lastSeenMs)) {
                        val moved = existing.x != raw.x || existing.y != raw.y
                        val nextDir = if (moved) {
                            inferDirection(existing.x, existing.y, raw.x, raw.y)
                        } else {
                            raw.direction
                        }
                        presenceMap[raw.playerId] = existing.copy(
                            name = raw.name,
                            level = raw.level,
                            vocation = raw.vocation,
                            tunicColorIndex = raw.tunicColorIndex,
                            hairColorIndex = raw.hairColorIndex,
                            x = raw.x,
                            y = raw.y,
                            prevX = if (moved) existing.x else existing.prevX,
                            prevY = if (moved) existing.y else existing.prevY,
                            targetX = raw.x,
                            targetY = raw.y,
                            lastMoveMs = if (moved) animNow else existing.lastMoveMs,
                            networkReceivedMs = if (moved) animNow else existing.networkReceivedMs,
                            floor = raw.floor,
                            regionId = rpRegion,
                            hp = raw.hp,
                            maxHp = raw.maxHp,
                            direction = nextDir,
                            actionState = if (moved) PlayerActionState.WALKING else existing.actionState,
                            lastSeenMs = maxOf(existing.lastSeenMs, effectiveLastSeen),
                            weaponId = raw.weaponId,
                            offhandId = raw.offhandId,
                            armorId = raw.armorId,
                            helmetId = raw.helmetId,
                            bootsId = raw.bootsId
                        )
                    }
                }
            }

            // Expire polled-only players that are no longer active in the 65s window
            val iter = polledOnlyIds.iterator()
            while (iter.hasNext()) {
                val id = iter.next()
                val existing = presenceMap[id]
                if (id !in freshPolledIds || existing == null || existing.lastSeenMs < staleCutoff ||
                    !isRegionVisible(existing.floor, existing.regionId, localFloor, normalizedRegion)
                ) {
                    presenceMap.remove(id)
                    realtimeLastRxMs.remove(id)
                    iter.remove()
                }
            }

            val realmIter = realmPolledOnlyIds.iterator()
            while (realmIter.hasNext()) {
                val id = realmIter.next()
                val existing = realmPresenceMap[id]
                if (id !in freshRealmPolledIds || existing == null || existing.lastSeenMs < staleCutoff) {
                    realmPresenceMap.remove(id)
                    realmRealtimeLastRxMs.remove(id)
                    realmIter.remove()
                }
            }
        }
        recomputePresenceAndHost()
    }

    fun refreshNearbyNotifications() {
        val remotes = synchronized(presenceMap) { presenceMap.values.toList() }
        updateNearbyPlayerNotifications(remotes)
    }

    fun broadcastPlayerActionFx(event: LocalPlayerActionFxEvent, senderId: String) {
        if (latestLocalPayload?.isSpectator == true) return
        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return
        if (event.floor != currentFloor) return

        sendBroadcast(
            ws,
            MultiplayerConfig.floorChannelTopic(event.floor),
            "player_fx",
            mapOf(
                "pid" to senderId,
                "floor" to event.floor,
                "x" to event.x,
                "y" to event.y,
                "txt" to event.text,
                "kind" to event.floatingKindName,
                "act" to event.actionState.name,
                "proj" to event.projectileKindName,
                "tx" to event.toX,
                "ty" to event.toY
            )
        )
    }

    fun broadcastLootSpawn(corpse: CorpseEntity, nowMs: Long) {
        if (corpse.isPlayerCorpse) return
        if (corpse.gold <= 0 && corpse.items.isEmpty()) return
        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return
        if (corpse.floor != currentFloor) return
        sendBroadcast(
            ws,
            MultiplayerConfig.floorChannelTopic(corpse.floor),
            "loot_spawn",
            lootSpawnPayloadToMap(corpse, nowMs)
        )
    }

    fun broadcastLootClaim(
        corpseId: String,
        floor: Int,
        claimerId: String,
        claimerName: String,
        remainingGold: Int,
        remainingItems: List<ItemStack>,
        emptied: Boolean
    ) {
        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return
        if (floor != currentFloor) return
        sendBroadcast(
            ws,
            MultiplayerConfig.floorChannelTopic(floor),
            "loot_claim",
            lootClaimPayloadToMap(
                corpseId = corpseId,
                floor = floor,
                claimerId = claimerId,
                claimerName = claimerName,
                remainingGold = remainingGold,
                remainingItems = remainingItems,
                emptied = emptied
            )
        )
    }

    fun broadcastTradeSignal(signal: TradeSignalEvent) {
        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return
        val payload = tradeSignalPayloadToMap(signal)
        sendBroadcast(ws, MultiplayerConfig.WORLD_CHANNEL_TOPIC, "trade_signal", payload)
    }

    fun lootSpawnPayloadToMap(corpse: CorpseEntity, nowMs: Long): Map<String, Any?> {
        val lockRem = if (corpse.publicAtMs > 0L && nowMs > 0L) {
            (corpse.publicAtMs - nowMs).coerceIn(0L, LOOT_OWNER_PROTECTION_MS)
        } else {
            LOOT_OWNER_PROTECTION_MS
        }
        val lifeRem = if (corpse.expiresAtMs > 0L && nowMs > 0L) {
            (corpse.expiresAtMs - nowMs).coerceIn(5_000L, BOSS_CORPSE_LIFETIME_MS)
        } else {
            REGULAR_CORPSE_LIFETIME_MS
        }
        return mapOf(
            "cid" to corpse.id,
            "floor" to corpse.floor,
            "x" to corpse.x,
            "y" to corpse.y,
            "label" to corpse.label.take(48),
            "oid" to (corpse.ownerPlayerId ?: latestLocalPayload?.playerId ?: ""),
            "oname" to MultiplayerSanitizer.sanitizeName(corpse.ownerName ?: latestLocalPayload?.name),
            "drop" to corpse.isDroppedBag,
            "mtype" to corpse.monsterTypeName,
            "gold" to corpse.gold.coerceAtLeast(0),
            "items" to corpse.items.take(24).map { mapOf("id" to it.itemId, "c" to it.count) },
            "lockMs" to lockRem,
            "lifeMs" to lifeRem
        )
    }

    fun lootClaimPayloadToMap(
        corpseId: String,
        floor: Int,
        claimerId: String,
        claimerName: String,
        remainingGold: Int,
        remainingItems: List<ItemStack>,
        emptied: Boolean
    ): Map<String, Any?> = mapOf(
        "cid" to corpseId,
        "floor" to floor,
        "pid" to claimerId,
        "pname" to MultiplayerSanitizer.sanitizeName(claimerName),
        "gold" to remainingGold.coerceAtLeast(0),
        "items" to remainingItems.take(24).map { mapOf("id" to it.itemId, "c" to it.count) },
        "empty" to emptied
    )

    fun broadcastPartySignal(signal: PartySignal) {
        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return
        sendBroadcast(ws, MultiplayerConfig.WORLD_CHANNEL_TOPIC, "party_signal", partySignalPayloadToMap(signal))
    }

    fun partySignalPayloadToMap(signal: PartySignal): Map<String, Any?> = mapOf(
        "type" to signal.type.name,
        "pid" to signal.partyId,
        "fromId" to signal.fromId,
        "fromName" to MultiplayerSanitizer.sanitizeName(signal.fromName),
        "toId" to signal.toId,
        "members" to signal.members.take(PartyCoordinator.MAX_SIZE).map { mapOf("id" to it.first, "n" to MultiplayerSanitizer.sanitizeName(it.second)) }
    )

    private fun applyIncomingPartySignal(body: Map<String, Any?>) {
        val localId = latestLocalPayload?.playerId ?: return
        val toId = MultiplayerSanitizer.sanitizeId(body["toId"] as? String)
        val fromId = MultiplayerSanitizer.sanitizeId(body["fromId"] as? String)
        if (toId != localId || fromId.isBlank() || fromId == localId) return
        val type = runCatching { PartySignalType.valueOf((body["type"] as? String)?.uppercase().orEmpty()) }.getOrNull() ?: return
        val members = (body["members"] as? List<*>).orEmpty().take(PartyCoordinator.MAX_SIZE).mapNotNull { raw ->
            val m = raw as? Map<*, *> ?: return@mapNotNull null
            val id = MultiplayerSanitizer.sanitizeId(m["id"] as? String)
            if (id.isBlank()) null else id to MultiplayerSanitizer.sanitizeName(m["n"] as? String)
        }
        _partySignalEvents.tryEmit(
            PartySignal(
                type = type,
                partyId = MultiplayerSanitizer.sanitizeId(body["pid"] as? String),
                fromId = fromId,
                fromName = MultiplayerSanitizer.sanitizeName(body["fromName"] as? String),
                toId = toId,
                members = members
            )
        )
    }

    fun tradeSignalPayloadToMap(signal: TradeSignalEvent): Map<String, Any?> = mapOf(
        "type" to signal.type.name,
        "tid" to signal.tradeId,
        "fromId" to signal.fromPlayerId,
        "fromName" to MultiplayerSanitizer.sanitizeName(signal.fromPlayerName),
        "fromLvl" to signal.fromLevel.coerceIn(1, 999),
        "fromVoc" to signal.fromVocation.name,
        "toId" to signal.toPlayerId,
        "gold" to signal.gold.coerceAtLeast(0),
        "items" to signal.items.take(24).map { mapOf("id" to it.itemId, "c" to it.count) },
        "locked" to signal.locked,
        "confirmed" to signal.confirmed,
        "ver" to signal.offerVersion,
        "reason" to signal.reason?.take(80)
    )

    fun broadcastMonsterSync(floor: Int, monsters: List<SyncedMonsterSnapshot>) {
        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return
        if (!_uiState.value.isFloorHost || floor != currentFloor) return

        val listPayload = monsters.map { m ->
            val aoeEncoded = m.pendingAoeTiles.take(16).map { (ax, ay) -> listOf(ax, ay) }
            mapOf(
                "id" to m.id,
                "type" to m.typeName,
                "floor" to m.floor,
                "x" to m.x,
                "y" to m.y,
                "sx" to m.spawnX,
                "sy" to m.spawnY,
                "hp" to m.hp,
                "mhp" to m.maxHp,
                "tgt" to m.targetPlayerId,
                "sum" to m.isSummon,
                "aoe" to aoeEncoded
            )
        }
        sendBroadcast(
            ws,
            MultiplayerConfig.floorChannelTopic(floor),
            "monster_sync",
            mapOf(
                "hostId" to (latestLocalPayload?.playerId ?: ""),
                "floor" to floor,
                "monsters" to listPayload
            )
        )
    }

    fun broadcastMonsterHit(hit: LocalMonsterHitEvent, attackerId: String, attackerName: String) {
        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return

        sendBroadcast(
            ws,
            MultiplayerConfig.floorChannelTopic(hit.floor),
            "monster_hit",
            mapOf(
                "mid" to hit.monsterId,
                "floor" to hit.floor,
                "aid" to attackerId,
                "aname" to MultiplayerSanitizer.sanitizeName(attackerName),
                "dmg" to hit.damage,
                "hp" to hit.resultingHp,
                "proj" to hit.projectileKindName,
                "fx" to hit.fromX,
                "fy" to hit.fromY
            )
        )
    }

    fun broadcastMonsterAttack(attack: LocalMonsterAttackEvent, senderId: String) {
        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return

        val aoeEncoded = attack.aoeTiles.take(16).map { (ax, ay) -> listOf(ax, ay) }
        sendBroadcast(
            ws,
            MultiplayerConfig.floorChannelTopic(attack.floor),
            "monster_attack",
            mapOf(
                "sid" to senderId,
                "mid" to attack.monsterId,
                "floor" to attack.floor,
                "fx" to attack.fromX,
                "fy" to attack.fromY,
                "tx" to attack.toX,
                "ty" to attack.toY,
                "proj" to attack.projectileKindName,
                "aoe" to aoeEncoded,
                "tgt" to attack.targetPlayerId,
                "st" to attack.inflictedStatus
            )
        )
    }

    fun sendChatMessage(
        rawText: String,
        channel: ChatChannel,
        senderName: String,
        floor: Int,
        senderIsAdmin: Boolean = latestLocalPayload?.isAdmin == true
    ) {
        val clean = MultiplayerSanitizer.sanitizeChatText(rawText)
        if (clean.isBlank()) return
        val now = nowProvider()
        if (now - lastChatSentMs < 450L) return
        lastChatSentMs = now

        val localMsg = ChatMessage(
            id = "c_${UUID.randomUUID()}",
            senderName = MultiplayerSanitizer.sanitizeName(senderName),
            text = clean,
            channel = channel,
            floor = floor,
            timestampMs = now,
            isLocal = true,
            senderIsAdmin = senderIsAdmin
        )
        appendChatMessage(localMsg, incrementUnread = false)

        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return
        val topic = if (channel == ChatChannel.WORLD) {
            MultiplayerConfig.WORLD_CHANNEL_TOPIC
        } else {
            MultiplayerConfig.floorChannelTopic(floor)
        }
        sendBroadcast(
            ws,
            topic,
            "chat_msg",
            mapOf(
                "id" to localMsg.id,
                "sender" to localMsg.senderName,
                "sid" to latestLocalPayload?.playerId.orEmpty(),
                "senderIsAdmin" to senderIsAdmin,
                "text" to localMsg.text,
                "ch" to channel.name,
                "floor" to floor,
                "ts" to now
            )
        )
    }

    fun broadcastSystemCallout(text: String, floor: Int) {
        val clean = MultiplayerSanitizer.sanitizeChatText(text)
        if (clean.isBlank()) return
        val now = nowProvider()
        val msg = ChatMessage(
            id = "sys_${UUID.randomUUID()}",
            senderName = "Rookvale",
            text = clean,
            channel = ChatChannel.SYSTEM,
            floor = floor,
            timestampMs = now,
            isLocal = true
        )
        appendChatMessage(msg, incrementUnread = false)

        val ws = activeWebSocket ?: return
        if (_uiState.value.status != ConnectionStatus.ONLINE) return
        sendBroadcast(
            ws,
            MultiplayerConfig.WORLD_CHANNEL_TOPIC,
            "chat_msg",
            mapOf(
                "id" to msg.id,
                "sender" to "Rookvale",
                "text" to clean,
                "ch" to ChatChannel.SYSTEM.name,
                "floor" to floor,
                "ts" to now
            )
        )
    }

    fun toggleChatExpanded() {
        _uiState.update { st ->
            val nextOpen = !st.chatExpanded
            st.copy(
                chatExpanded = nextOpen,
                unreadChatCount = if (nextOpen) 0 else st.unreadChatCount
            )
        }
    }

    fun selectChatChannel(channel: ChatChannel) {
        if (channel == ChatChannel.SYSTEM) return
        _uiState.update { it.copy(activeChatChannel = channel) }
    }

    private fun openSocket() {
        val wsUrl = MultiplayerConfig.realtimeWebSocketUrl()
        if (wsUrl == null) {
            transitionToOfflineSolo(latestLocalPayload?.playerId.orEmpty())
            return
        }

        heartbeatJob?.cancel()
        activeWebSocket?.cancel()
        synchronized(topicJoinRefs) {
            topicJoinRefs.clear()
            joinedTopics.clear()
        }
        _uiState.update { it.copy(status = ConnectionStatus.CONNECTING) }

        val request = Request.Builder()
            .url(wsUrl)
            .header("apikey", MultiplayerConfig.SUPABASE_ANON_KEY)
            .header("Authorization", "Bearer ${MultiplayerConfig.SUPABASE_ANON_KEY}")
            .build()

        activeWebSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!sessionActive) {
                    webSocket.close(1000, "Inactive")
                    return
                }
                reconnectAttempt = 0
                sendHeartbeatProbe(webSocket)
                startHeartbeat(webSocket)
                joinWorldChannel(webSocket)
                joinFloorChannel(webSocket, currentFloor)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingPhoenixFrame(text, webSocket)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handleDisconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                handleDisconnect()
            }
        })
    }

    private fun handleDisconnect() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        activeWebSocket = null
        synchronized(topicJoinRefs) {
            topicJoinRefs.clear()
            joinedTopics.clear()
            pendingHeartbeatSentMs.clear()
        }
        synchronized(presenceMap) {
            // Drop WebSocket-only presence entries while keeping active polled peers intact until next poll
            val iter = presenceMap.keys.iterator()
            while (iter.hasNext()) {
                val id = iter.next()
                if (id !in polledOnlyIds) iter.remove()
            }
            val realmIter = realmPresenceMap.keys.iterator()
            while (realmIter.hasNext()) {
                val id = realmIter.next()
                if (id !in realmPolledOnlyIds) realmIter.remove()
            }
        }
        val remaining = synchronized(presenceMap) { presenceMap.values.toList() }
        val remainingRealm = synchronized(presenceMap) { realmPresenceMap.values.toList() }
        if (remaining.isEmpty() && remainingRealm.isEmpty()) {
            transitionToOfflineSolo(latestLocalPayload?.playerId.orEmpty())
        } else {
            _uiState.update { st ->
                val floorCount = 1 + remaining.size
                val realmCount = maxOf(floorCount, 1 + remainingRealm.size)
                st.copy(
                    status = ConnectionStatus.OFFLINE_SOLO,
                    isFloorHost = true,
                    hostPlayerId = latestLocalPayload?.playerId.orEmpty(),
                    floorOnlineCount = floorCount,
                    remotePlayers = remaining,
                    realmOnlineCount = realmCount,
                    realmOnlinePlayers = remainingRealm,
                    pingMs = null
                )
            }
        }

        if (sessionActive && MultiplayerConfig.isConfigured()) {
            reconnectJob?.cancel()
            val backoffMs = reconnectBackoffMs(reconnectAttempt)
            reconnectAttempt++
            reconnectJob = scope.launch(Dispatchers.IO) {
                delay(backoffMs)
                if (sessionActive) openSocket()
            }
        }
    }

    private fun transitionToOfflineSolo(localPlayerId: String) {
        _uiState.update { st ->
            st.copy(
                status = ConnectionStatus.OFFLINE_SOLO,
                isFloorHost = true,
                hostPlayerId = localPlayerId,
                floorOnlineCount = 1,
                remotePlayers = emptyList(),
                realmOnlineCount = 1,
                realmOnlinePlayers = emptyList(),
                pingMs = null
            )
        }
    }

    private fun startHeartbeat(webSocket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (sessionActive) {
                delay(HEARTBEAT_INTERVAL_MS)
                sendHeartbeatProbe(webSocket)
                val local = latestLocalPayload
                if (local != null && !local.isSpectator && _uiState.value.status == ConnectionStatus.ONLINE) {
                    val now = nowProvider()
                    if (now - lastWorldPresenceTrackMs >= WORLD_PRESENCE_RETRACK_MIN_MS) {
                        trackWorldPresence(webSocket)
                    }
                    if (now - lastPresenceTrackMs >= PRESENCE_RETRACK_MIN_MS) {
                        trackLocalPresence(webSocket, currentFloor)
                    }
                }
            }
        }
    }

    private fun sendHeartbeatProbe(webSocket: WebSocket) {
        val ref = sendPhoenixFrame(webSocket, "phoenix", "heartbeat", emptyMap())
        if (ref != null) {
            recordOutgoingHeartbeatRef(ref, animClockProvider())
        }
    }

    internal fun recordOutgoingHeartbeatRef(ref: String, sentAtAnimMs: Long) {
        synchronized(topicJoinRefs) {
            if (pendingHeartbeatSentMs.size > 16) {
                pendingHeartbeatSentMs.clear()
            }
            pendingHeartbeatSentMs[ref] = sentAtAnimMs
        }
    }

    internal fun joinWorldChannel(webSocket: WebSocket) {
        val localId = latestLocalPayload?.playerId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val payload = mapOf(
            "config" to mapOf(
                "broadcast" to mapOf("self" to false, "ack" to false),
                "presence" to mapOf("enabled" to true, "key" to localId)
            ),
            "access_token" to MultiplayerConfig.SUPABASE_ANON_KEY
        )
        sendPhoenixFrame(webSocket, MultiplayerConfig.WORLD_CHANNEL_TOPIC, "phx_join", payload, includeJoinRef = true)
    }

    internal fun joinFloorChannel(webSocket: WebSocket, floor: Int) {
        val localId = latestLocalPayload?.playerId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val payload = mapOf(
            "config" to mapOf(
                "broadcast" to mapOf("self" to false, "ack" to false),
                "presence" to mapOf("enabled" to true, "key" to localId)
            ),
            "access_token" to MultiplayerConfig.SUPABASE_ANON_KEY
        )
        sendPhoenixFrame(webSocket, MultiplayerConfig.floorChannelTopic(floor), "phx_join", payload, includeJoinRef = true)
    }

    private fun trackLocalPresence(webSocket: WebSocket, floor: Int) {
        val local = latestLocalPayload ?: return
        if (local.isSpectator) return
        val now = nowProvider()
        lastPresenceTrackMs = now
        val presencePayload = mapOf(
            "type" to "presence",
            "event" to "track",
            "payload" to playerPayloadToMap(
                local.copy(
                    floor = floor,
                    regionId = normalizeRegionId(local.regionId),
                    joinedAt = floorJoinedAtMs,
                    lastSeenMs = now
                )
            )
        )
        sendPhoenixFrame(webSocket, MultiplayerConfig.floorChannelTopic(floor), "presence", presencePayload)
    }

    private fun trackWorldPresence(webSocket: WebSocket) {
        val local = latestLocalPayload ?: return
        if (local.isSpectator) return
        val now = nowProvider()
        lastWorldPresenceTrackMs = now
        val presencePayload = mapOf(
            "type" to "presence",
            "event" to "track",
            "payload" to playerPayloadToMap(
                local.copy(
                    floor = currentFloor,
                    regionId = normalizeRegionId(local.regionId),
                    joinedAt = floorJoinedAtMs,
                    lastSeenMs = now
                )
            )
        )
        sendPhoenixFrame(webSocket, MultiplayerConfig.WORLD_CHANNEL_TOPIC, "presence", presencePayload)
    }

    private fun untrackLocalPresenceAndNotifyLeave(webSocket: WebSocket, floor: Int, playerId: String) {
        val topic = MultiplayerConfig.floorChannelTopic(floor)
        sendBroadcast(
            webSocket,
            topic,
            "player_leave",
            mapOf("playerId" to playerId, "floor" to floor)
        )
        sendBroadcast(
            webSocket,
            MultiplayerConfig.WORLD_CHANNEL_TOPIC,
            "player_leave",
            mapOf("playerId" to playerId, "floor" to floor)
        )
        val untrackPayload = mapOf(
            "type" to "presence",
            "event" to "untrack",
            "payload" to emptyMap<String, Any>()
        )
        sendPhoenixFrame(webSocket, topic, "presence", untrackPayload)
        sendPhoenixFrame(webSocket, MultiplayerConfig.WORLD_CHANNEL_TOPIC, "presence", untrackPayload)
    }

    private fun sendBroadcast(webSocket: WebSocket, topic: String, eventName: String, body: Map<String, Any?>) {
        val envelope = mapOf(
            "type" to "broadcast",
            "event" to eventName,
            "payload" to body
        )
        sendPhoenixFrame(webSocket, topic, "broadcast", envelope)
    }

    private fun sendPhoenixFrame(
        webSocket: WebSocket,
        topic: String,
        event: String,
        payload: Map<String, Any?>,
        includeJoinRef: Boolean = false
    ): String? {
        val ref = refCounter.getAndIncrement().toString()
        val frame = LinkedHashMap<String, Any?>()
        frame["topic"] = topic
        frame["event"] = event
        frame["payload"] = payload
        frame["ref"] = ref
        if (includeJoinRef) {
            synchronized(topicJoinRefs) {
                topicJoinRefs[topic] = ref
                joinedTopics.remove(topic)
            }
            frame["join_ref"] = ref
        } else if (topic != "phoenix") {
            val joinRef = synchronized(topicJoinRefs) { topicJoinRefs[topic] }
            if (joinRef != null) {
                frame["join_ref"] = joinRef
            }
        }
        val json = runCatching { mapAdapter.toJson(frame) }.getOrNull() ?: return null
        webSocket.send(json)
        return ref
    }

    internal fun handleIncomingPhoenixFrame(rawJson: String, webSocket: WebSocket? = null) {
        val frame = runCatching { mapAdapter.fromJson(rawJson) }.getOrNull() ?: return
        val topic = frame["topic"] as? String ?: return
        val event = frame["event"] as? String ?: return
        val payload = frame["payload"].asStringMap() ?: return

        val expectedFloorTopic = MultiplayerConfig.floorChannelTopic(currentFloor)
        val isWorldTopic = topic == MultiplayerConfig.WORLD_CHANNEL_TOPIC

        when (event) {
            "phx_reply" -> {
                val status = payload["status"] as? String
                val replyRef = frame["ref"]?.toString()
                if (status == "ok" && topic == "phoenix" && replyRef != null) {
                    val sentAt = synchronized(topicJoinRefs) { pendingHeartbeatSentMs.remove(replyRef) }
                    if (sentAt != null) {
                        val rawRtt = (animClockProvider() - sentAt).coerceIn(1L, 9_999L).toInt()
                        _uiState.update { st ->
                            val smoothed = st.pingMs?.let { prev ->
                                ((prev * 0.30f) + (rawRtt * 0.70f)).toInt().coerceAtLeast(1)
                            } ?: rawRtt
                            st.copy(pingMs = smoothed)
                        }
                    }
                } else if (status == "ok" && (topic == expectedFloorTopic || isWorldTopic)) {
                    // Only treat a phx_reply as a channel-join confirmation when it matches our phx_join ref
                    // (or on first ack when tests inject phx_reply directly without openSocket).
                    // This prevents presence track replies from re-triggering trackLocalPresence in an infinite loop!
                    val isJoinAck = synchronized(topicJoinRefs) {
                        val expectedJoinRef = topicJoinRefs[topic]
                        val matched = if (expectedJoinRef != null) {
                            replyRef == expectedJoinRef && topic !in joinedTopics
                        } else {
                            topic !in joinedTopics
                        }
                        if (matched) joinedTopics.add(topic)
                        matched
                    }
                    if (isJoinAck) {
                        _uiState.update { it.copy(status = ConnectionStatus.ONLINE) }
                        if (webSocket != null) {
                            if (topic == expectedFloorTopic) {
                                trackLocalPresence(webSocket, currentFloor)
                                latestLocalPayload?.let { local ->
                                    if (!local.isSpectator) {
                                        sendBroadcast(
                                            webSocket,
                                            expectedFloorTopic,
                                            "player_state",
                                            playerPayloadToMap(local.copy(joinedAt = floorJoinedAtMs, lastSeenMs = nowProvider()))
                                        )
                                    }
                                }
                            } else if (isWorldTopic) {
                                trackWorldPresence(webSocket)
                                latestLocalPayload?.let { local ->
                                    if (!local.isSpectator) {
                                        sendBroadcast(
                                            webSocket,
                                            MultiplayerConfig.WORLD_CHANNEL_TOPIC,
                                            "player_state",
                                            playerPayloadToMap(local.copy(joinedAt = floorJoinedAtMs, lastSeenMs = nowProvider()))
                                        )
                                    }
                                }
                            }
                        }
                        recomputePresenceAndHost()
                    }
                } else if (status == "error") {
                    synchronized(topicJoinRefs) {
                        val expectedJoinRef = topicJoinRefs[topic]
                        if (expectedJoinRef != null && replyRef == expectedJoinRef) {
                            joinedTopics.remove(topic)
                        }
                    }
                }
            }
            "presence_state" -> {
                when {
                    topic == expectedFloorTopic -> applyPresenceState(payload)
                    isWorldTopic -> applyWorldPresenceState(payload)
                }
            }
            "presence_diff" -> {
                when {
                    topic == expectedFloorTopic -> applyPresenceDiff(payload)
                    isWorldTopic -> applyWorldPresenceDiff(payload)
                }
            }
            "broadcast" -> {
                val innerEvent = payload["event"] as? String ?: return
                val innerBody = payload["payload"].asStringMap() ?: return
                when (innerEvent) {
                    MOVEMENT_BROADCAST_EVENT -> if (topic == expectedFloorTopic) applyRemotePlayerState(innerBody, fromWorldChannel = false, isFastMovement = true)
                    "player_state" -> {
                        if (topic == expectedFloorTopic) applyRemotePlayerState(innerBody, fromWorldChannel = false, isFastMovement = false)
                        else if (isWorldTopic) applyRemotePlayerState(innerBody, fromWorldChannel = true, isFastMovement = false)
                    }
                    "player_leave" -> {
                        if (topic == expectedFloorTopic) applyRemotePlayerLeave(innerBody, fromWorldChannel = false)
                        else if (isWorldTopic) applyRemotePlayerLeave(innerBody, fromWorldChannel = true)
                    }
                    "player_fx" -> if (topic == expectedFloorTopic) applyRemotePlayerActionFx(innerBody)
                    "loot_spawn" -> if (topic == expectedFloorTopic) applyRemoteLootSpawn(innerBody)
                    "loot_claim" -> if (topic == expectedFloorTopic) applyRemoteLootClaim(innerBody)
                    "trade_signal" -> if (isWorldTopic || topic == expectedFloorTopic) applyIncomingTradeSignal(innerBody)
                    "party_signal" -> if (isWorldTopic) applyIncomingPartySignal(innerBody)
                    "monster_sync" -> if (topic == expectedFloorTopic) applyMonsterSync(innerBody)
                    "monster_hit" -> if (topic == expectedFloorTopic) applyRemoteMonsterHit(innerBody)
                    "monster_attack" -> if (topic == expectedFloorTopic) applyRemoteMonsterAttack(innerBody)
                    "chat_msg" -> applyIncomingChat(innerBody)
                }
            }
        }
    }

    private fun applyPresenceState(stateMap: Map<String, Any?>) {
        val animNow = animClockProvider()
        val seenPresenceIds = HashSet<String>()
        synchronized(presenceMap) {
            for ((key, rawEntry) in stateMap) {
                val entry = rawEntry.asStringMap() ?: continue
                val meta = extractFirstMeta(entry) ?: continue
                val existing = presenceMap[MultiplayerSanitizer.sanitizeId(meta["playerId"] as? String ?: key)]
                val parsed = parseRemotePlayer(meta, fallbackId = key, animNow = animNow, existing = existing) ?: continue
                if (!parsed.isSpectator && !isLocalPlayer(parsed.playerId, parsed.name)) {
                    // Mirror into realm presence map so floor presence always contributes to global online count
                    realmPolledOnlyIds.remove(parsed.playerId)
                    realmPresenceMap[parsed.playerId] = parsed
                    if (isRegionVisible(parsed.floor, parsed.regionId, currentFloor, currentRegionId)) {
                        seenPresenceIds.add(parsed.playerId)
                        polledOnlyIds.remove(parsed.playerId)
                        val lastRtRx = realtimeLastRxMs[parsed.playerId]
                        val hasFreshRealtime = lastRtRx != null && (animNow - lastRtRx) < REALTIME_PRIORITY_WINDOW_MS
                        // Keep fresher broadcast coordinates if existing entry has an active Realtime movement stream
                        if (existing == null || (!hasFreshRealtime && parsed.lastSeenMs >= existing.lastSeenMs)) {
                            presenceMap[parsed.playerId] = parsed
                        }
                    }
                }
            }
            // Prune stale non-polled presence entries that are no longer in the channel presence_state
            val iter = presenceMap.keys.iterator()
            while (iter.hasNext()) {
                val id = iter.next()
                if (id !in seenPresenceIds && id !in polledOnlyIds) {
                    realtimeLastRxMs.remove(id)
                    iter.remove()
                }
            }
        }
        recomputePresenceAndHost()
    }

    private fun applyWorldPresenceState(stateMap: Map<String, Any?>) {
        val animNow = animClockProvider()
        val seenRealmIds = HashSet<String>()
        synchronized(presenceMap) {
            for ((key, rawEntry) in stateMap) {
                val entry = rawEntry.asStringMap() ?: continue
                val meta = extractFirstMeta(entry) ?: continue
                val existingRealm = realmPresenceMap[MultiplayerSanitizer.sanitizeId(meta["playerId"] as? String ?: key)]
                val parsed = parseRemotePlayer(meta, fallbackId = key, animNow = animNow, existing = existingRealm) ?: continue
                if (!parsed.isSpectator && !isLocalPlayer(parsed.playerId, parsed.name)) {
                    seenRealmIds.add(parsed.playerId)
                    realmPolledOnlyIds.remove(parsed.playerId)
                    val lastRealmRt = realmRealtimeLastRxMs[parsed.playerId]
                    val hasFreshRealmRt = lastRealmRt != null && (animNow - lastRealmRt) < REALTIME_PRIORITY_WINDOW_MS
                    if (existingRealm == null || (!hasFreshRealmRt && parsed.lastSeenMs >= existingRealm.lastSeenMs)) {
                        realmPresenceMap[parsed.playerId] = parsed
                    }
                    // If this realm peer is also on our current floor + compatible region, surface them immediately
                    if (isRegionVisible(parsed.floor, parsed.regionId, currentFloor, currentRegionId)) {
                        val existingFloor = presenceMap[parsed.playerId]
                        val lastFloorRt = realtimeLastRxMs[parsed.playerId]
                        val hasFreshFloorRt = lastFloorRt != null && (animNow - lastFloorRt) < REALTIME_PRIORITY_WINDOW_MS
                        if (existingFloor == null || (!hasFreshFloorRt && parsed.lastSeenMs >= existingFloor.lastSeenMs)) {
                            presenceMap[parsed.playerId] = parsed
                            polledOnlyIds.remove(parsed.playerId)
                        }
                    }
                }
            }
            val iter = realmPresenceMap.keys.iterator()
            while (iter.hasNext()) {
                val id = iter.next()
                if (id !in seenRealmIds && id !in realmPolledOnlyIds && id !in presenceMap) {
                    realmRealtimeLastRxMs.remove(id)
                    iter.remove()
                }
            }
        }
        recomputePresenceAndHost()
    }

    private fun applyPresenceDiff(diffMap: Map<String, Any?>) {
        val animNow = animClockProvider()
        val joins = diffMap["joins"].asStringMap()
        val leaves = diffMap["leaves"].asStringMap()
        var hasNewRemoteJoin = false

        synchronized(presenceMap) {
            leaves?.forEach { (key, rawEntry) ->
                val meta = rawEntry.asStringMap()?.let { extractFirstMeta(it) }
                val id = MultiplayerSanitizer.sanitizeId(meta?.get("playerId") as? String ?: key)
                val sanitizedKey = MultiplayerSanitizer.sanitizeId(key)
                presenceMap.remove(id)
                presenceMap.remove(sanitizedKey)
                polledOnlyIds.remove(id)
                polledOnlyIds.remove(sanitizedKey)
                realtimeLastRxMs.remove(id)
                realtimeLastRxMs.remove(sanitizedKey)
                // If the peer wasn't also tracked on the world channel (e.g., floor-only tests), prune from realm map too
                if (MultiplayerConfig.WORLD_CHANNEL_TOPIC !in joinedTopics) {
                    realmPresenceMap.remove(id)
                    realmPresenceMap.remove(sanitizedKey)
                }
            }
            joins?.forEach { (key, rawEntry) ->
                val entry = rawEntry.asStringMap() ?: return@forEach
                val meta = extractFirstMeta(entry) ?: return@forEach
                val id = MultiplayerSanitizer.sanitizeId(meta["playerId"] as? String ?: key)
                if (id.isNotBlank()) {
                    val existing = presenceMap[id]
                    val parsed = parseRemotePlayer(meta, fallbackId = id, animNow = animNow, existing = existing)
                    if (parsed != null && !parsed.isSpectator && !isLocalPlayer(parsed.playerId, parsed.name)) {
                        realmPolledOnlyIds.remove(parsed.playerId)
                        realmPresenceMap[parsed.playerId] = parsed
                        if (isRegionVisible(parsed.floor, parsed.regionId, currentFloor, currentRegionId)) {
                            polledOnlyIds.remove(parsed.playerId)
                            val lastRtRx = realtimeLastRxMs[parsed.playerId]
                            val hasFreshRealtime = lastRtRx != null && (animNow - lastRtRx) < REALTIME_PRIORITY_WINDOW_MS
                            if (existing == null || (!hasFreshRealtime && parsed.lastSeenMs >= existing.lastSeenMs)) {
                                presenceMap[parsed.playerId] = parsed
                            }
                            hasNewRemoteJoin = true
                        }
                    } else if (parsed != null && parsed.isSpectator) {
                        presenceMap.remove(parsed.playerId)
                        polledOnlyIds.remove(parsed.playerId)
                        realtimeLastRxMs.remove(parsed.playerId)
                        realmPresenceMap.remove(parsed.playerId)
                    }
                }
            }
        }
        recomputePresenceAndHost()

        // Immediately broadcast our live position so newly joined peers see us right away (unless in Spectator Mode)
        if (hasNewRemoteJoin) {
            val ws = activeWebSocket
            val local = latestLocalPayload
            if (ws != null && local != null && !local.isSpectator && _uiState.value.status == ConnectionStatus.ONLINE) {
                sendBroadcast(
                    ws,
                    MultiplayerConfig.floorChannelTopic(currentFloor),
                    "player_state",
                    playerPayloadToMap(local.copy(lastSeenMs = nowProvider()))
                )
            }
        }
    }

    private fun applyWorldPresenceDiff(diffMap: Map<String, Any?>) {
        val animNow = animClockProvider()
        val joins = diffMap["joins"].asStringMap()
        val leaves = diffMap["leaves"].asStringMap()
        var hasNewRealmJoin = false

        synchronized(presenceMap) {
            leaves?.forEach { (key, rawEntry) ->
                val meta = rawEntry.asStringMap()?.let { extractFirstMeta(it) }
                val id = MultiplayerSanitizer.sanitizeId(meta?.get("playerId") as? String ?: key)
                val sanitizedKey = MultiplayerSanitizer.sanitizeId(key)
                realmPresenceMap.remove(id)
                realmPresenceMap.remove(sanitizedKey)
                realmPolledOnlyIds.remove(id)
                realmPolledOnlyIds.remove(sanitizedKey)
                realmRealtimeLastRxMs.remove(id)
                realmRealtimeLastRxMs.remove(sanitizedKey)
                // If peer disconnected from the realm completely, also clear them from the floor map
                presenceMap.remove(id)
                presenceMap.remove(sanitizedKey)
                polledOnlyIds.remove(id)
                polledOnlyIds.remove(sanitizedKey)
                realtimeLastRxMs.remove(id)
                realtimeLastRxMs.remove(sanitizedKey)
            }
            joins?.forEach { (key, rawEntry) ->
                val entry = rawEntry.asStringMap() ?: return@forEach
                val meta = extractFirstMeta(entry) ?: return@forEach
                val id = MultiplayerSanitizer.sanitizeId(meta["playerId"] as? String ?: key)
                if (id.isNotBlank()) {
                    val existingRealm = realmPresenceMap[id]
                    val parsed = parseRemotePlayer(meta, fallbackId = id, animNow = animNow, existing = existingRealm)
                    if (parsed != null && !parsed.isSpectator && !isLocalPlayer(parsed.playerId, parsed.name)) {
                        realmPolledOnlyIds.remove(parsed.playerId)
                        val lastRealmRt = realmRealtimeLastRxMs[parsed.playerId]
                        val hasFreshRealmRt = lastRealmRt != null && (animNow - lastRealmRt) < REALTIME_PRIORITY_WINDOW_MS
                        if (existingRealm == null || (!hasFreshRealmRt && parsed.lastSeenMs >= existingRealm.lastSeenMs)) {
                            realmPresenceMap[parsed.playerId] = parsed
                        }
                        if (isRegionVisible(parsed.floor, parsed.regionId, currentFloor, currentRegionId)) {
                            val existingFloor = presenceMap[parsed.playerId]
                            val lastFloorRt = realtimeLastRxMs[parsed.playerId]
                            val hasFreshFloorRt = lastFloorRt != null && (animNow - lastFloorRt) < REALTIME_PRIORITY_WINDOW_MS
                            if (existingFloor == null || (!hasFreshFloorRt && parsed.lastSeenMs >= existingFloor.lastSeenMs)) {
                                presenceMap[parsed.playerId] = parsed
                                polledOnlyIds.remove(parsed.playerId)
                            }
                        }
                        hasNewRealmJoin = true
                    } else if (parsed != null && parsed.isSpectator) {
                        realmPresenceMap.remove(parsed.playerId)
                        presenceMap.remove(parsed.playerId)
                    }
                }
            }
        }
        recomputePresenceAndHost()

        if (hasNewRealmJoin) {
            val ws = activeWebSocket
            val local = latestLocalPayload
            if (ws != null && local != null && !local.isSpectator && _uiState.value.status == ConnectionStatus.ONLINE) {
                sendBroadcast(
                    ws,
                    MultiplayerConfig.WORLD_CHANNEL_TOPIC,
                    "player_state",
                    playerPayloadToMap(local.copy(lastSeenMs = nowProvider()))
                )
            }
        }
    }

    private fun applyRemotePlayerState(
        body: Map<String, Any?>,
        fromWorldChannel: Boolean = false,
        isFastMovement: Boolean = false
    ) {
        val id = MultiplayerSanitizer.sanitizeId(body["playerId"] as? String)
        if (id.isBlank() || isLocalPlayer(id, body["name"] as? String)) return
        val animNow = animClockProvider()

        var fastFloorRemotes: List<RemotePlayerState>? = null
        synchronized(presenceMap) {
            val existingRealm = realmPresenceMap[id]
            val existingFloor = presenceMap[id]
            val parsed = parseRemotePlayer(
                body,
                fallbackId = id,
                animNow = animNow,
                existing = if (fromWorldChannel) existingRealm else (existingFloor ?: existingRealm)
            ) ?: return

            if (parsed.isSpectator) {
                realmPresenceMap.remove(id)
                realmPolledOnlyIds.remove(id)
                realmRealtimeLastRxMs.remove(id)
                presenceMap.remove(id)
                polledOnlyIds.remove(id)
                realtimeLastRxMs.remove(id)
            } else {
                val visibleOnFloor = isRegionVisible(parsed.floor, parsed.regionId, currentFloor, currentRegionId)
                val canUseFastFloorPath = isFastMovement &&
                    !fromWorldChannel &&
                    existingFloor != null &&
                    visibleOnFloor &&
                    existingFloor.floor == parsed.floor &&
                    existingFloor.regionId == parsed.regionId &&
                    existingFloor.joinedAt == parsed.joinedAt

                realmPresenceMap[id] = parsed
                realmPolledOnlyIds.remove(id)
                realmRealtimeLastRxMs[id] = animNow
                if (!visibleOnFloor) {
                    presenceMap.remove(id)
                    polledOnlyIds.remove(id)
                    realtimeLastRxMs.remove(id)
                } else {
                    val lastFloorRt = realtimeLastRxMs[id]
                    val hasFreshFloorRt = lastFloorRt != null && (animNow - lastFloorRt) < REALTIME_PRIORITY_WINDOW_MS
                    if (!fromWorldChannel || existingFloor == null || !hasFreshFloorRt) {
                        presenceMap[id] = parsed
                        polledOnlyIds.remove(id)
                        if (!fromWorldChannel) realtimeLastRxMs[id] = animNow
                    }
                    if (canUseFastFloorPath) {
                        fastFloorRemotes = presenceMap.values
                            .filter { !it.isSpectator && isRegionVisible(it.floor, it.regionId, currentFloor, currentRegionId) }
                            .toList()
                    }
                }
            }
        }
        val fastRemotes = fastFloorRemotes
        if (fastRemotes != null) {
            // Fast path for 20 Hz movement packets: publish updated floor remotePlayers immediately
            // without sorting the entire realm roster or re-running host election.
            _uiState.update { st ->
                if (st.remotePlayers == fastRemotes) st else st.copy(remotePlayers = fastRemotes)
            }
        } else {
            recomputePresenceAndHost()
        }
    }

    private fun applyRemotePlayerLeave(body: Map<String, Any?>, fromWorldChannel: Boolean = false) {
        val id = MultiplayerSanitizer.sanitizeId(body["playerId"] as? String)
        if (id.isBlank() || isLocalPlayer(id, null)) return
        val removed = synchronized(presenceMap) {
            polledOnlyIds.remove(id)
            realtimeLastRxMs.remove(id)
            val removedFloor = presenceMap.remove(id) != null
            val removedRealm = if (fromWorldChannel || MultiplayerConfig.WORLD_CHANNEL_TOPIC !in joinedTopics) {
                realmPolledOnlyIds.remove(id)
                realmRealtimeLastRxMs.remove(id)
                realmPresenceMap.remove(id) != null
            } else {
                false
            }
            removedFloor || removedRealm
        }
        if (removed) recomputePresenceAndHost()
    }

    private fun applyRemotePlayerActionFx(body: Map<String, Any?>) {
        val localId = latestLocalPayload?.playerId
        val pid = MultiplayerSanitizer.sanitizeId((body["pid"] as? String) ?: (body["playerId"] as? String))
        if (pid.isBlank() || pid == localId) return
        val floor = body["floor"].asIntOrNull() ?: return
        if (!MultiplayerSanitizer.isValidFloor(floor) || floor != currentFloor) return
        val (cx, cy) = MultiplayerSanitizer.clampCoord(floor, body["x"].asIntOrNull() ?: 0, body["y"].asIntOrNull() ?: 0)
        val rawToX = body["tx"].asIntOrNull() ?: body["toX"].asIntOrNull()
        val rawToY = body["ty"].asIntOrNull() ?: body["toY"].asIntOrNull()
        val clampedTo = if (rawToX != null && rawToY != null) MultiplayerSanitizer.clampCoord(floor, rawToX, rawToY) else null
        val actionState = MultiplayerSanitizer.safeActionState((body["act"] as? String) ?: (body["actionState"] as? String))
        val animNow = animClockProvider()

        if (actionState != PlayerActionState.IDLE) {
            var updated = false
            synchronized(presenceMap) {
                val existing = presenceMap[pid]
                if (existing != null) {
                    presenceMap[pid] = existing.copy(actionState = actionState, lastActionMs = animNow)
                    updated = true
                }
            }
            if (updated) recomputePresenceAndHost()
        }

        _playerActionFxEvents.tryEmit(
            RemotePlayerActionFxEvent(
                playerId = pid,
                floor = floor,
                x = cx,
                y = cy,
                text = MultiplayerSanitizer.sanitizeFloatingText((body["txt"] as? String) ?: (body["text"] as? String)),
                floatingKind = MultiplayerSanitizer.safeFloatingKind((body["kind"] as? String) ?: (body["floatingKind"] as? String)),
                actionState = actionState,
                projectileKindName = (body["proj"] as? String)?.take(24),
                toX = clampedTo?.first,
                toY = clampedTo?.second
            )
        )
    }

    private fun parseItemStacks(raw: Any?): List<ItemStack> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { entry ->
            val map = entry.asStringMap() ?: return@mapNotNull null
            val id = MultiplayerSanitizer.sanitizeId((map["id"] as? String) ?: (map["itemId"] as? String))
            val count = ((map["c"] ?: map["count"]).asIntOrNull() ?: 0).coerceIn(0, 9999)
            if (id.isBlank() || count <= 0) null else ItemStack(id, count)
        }.take(24)
    }

    private fun applyRemoteLootSpawn(body: Map<String, Any?>) {
        val localId = latestLocalPayload?.playerId
        val ownerId = MultiplayerSanitizer.sanitizeId(body["oid"] as? String)
        if (ownerId.isNotBlank() && ownerId == localId) return
        val cid = MultiplayerSanitizer.sanitizeId(body["cid"] as? String)
        if (cid.isBlank()) return
        val floor = body["floor"].asIntOrNull() ?: return
        if (!MultiplayerSanitizer.isValidFloor(floor) || floor != currentFloor) return
        val (cx, cy) = MultiplayerSanitizer.clampCoord(floor, body["x"].asIntOrNull() ?: return, body["y"].asIntOrNull() ?: return)
        val gold = (body["gold"].asIntOrNull() ?: 0).coerceIn(0, 10_000_000)
        val items = parseItemStacks(body["items"])
        if (gold <= 0 && items.isEmpty()) return
        val ownerName = MultiplayerSanitizer.sanitizeName(body["oname"] as? String)
        val isDroppedBag = (body["drop"] as? Boolean) ?: false
        val rawLabel = (body["label"] as? String)?.trim()?.take(48).orEmpty()
        val label = rawLabel.ifBlank { if (isDroppedBag) "$ownerName's Dropped Bag" else "Slain Monster" }
        val lockMs = (body["lockMs"].asLongOrNull() ?: LOOT_OWNER_PROTECTION_MS).coerceIn(0L, LOOT_OWNER_PROTECTION_MS)
        val lifeMs = (body["lifeMs"].asLongOrNull() ?: REGULAR_CORPSE_LIFETIME_MS).coerceIn(5_000L, BOSS_CORPSE_LIFETIME_MS)

        _lootSpawnEvents.tryEmit(
            SharedLootSpawnEvent(
                corpseId = cid,
                floor = floor,
                x = cx,
                y = cy,
                label = label,
                ownerPlayerId = ownerId,
                ownerName = ownerName,
                isDroppedBag = isDroppedBag,
                monsterTypeName = (body["mtype"] as? String)?.take(48),
                gold = gold,
                items = items,
                lockRemainingMs = lockMs,
                lifetimeRemainingMs = lifeMs
            )
        )
    }

    private fun applyRemoteLootClaim(body: Map<String, Any?>) {
        val localId = latestLocalPayload?.playerId
        val claimerId = MultiplayerSanitizer.sanitizeId(body["pid"] as? String)
        if (claimerId.isNotBlank() && claimerId == localId) return
        val cid = MultiplayerSanitizer.sanitizeId(body["cid"] as? String)
        if (cid.isBlank()) return
        val floor = body["floor"].asIntOrNull() ?: return
        if (!MultiplayerSanitizer.isValidFloor(floor) || floor != currentFloor) return
        val remainingGold = (body["gold"].asIntOrNull() ?: 0).coerceAtLeast(0)
        val remainingItems = parseItemStacks(body["items"])
        val emptied = (body["empty"] as? Boolean) ?: (remainingGold <= 0 && remainingItems.isEmpty())
        _lootClaimEvents.tryEmit(
            SharedLootClaimEvent(
                corpseId = cid,
                floor = floor,
                claimerId = claimerId,
                claimerName = MultiplayerSanitizer.sanitizeName(body["pname"] as? String),
                remainingGold = remainingGold,
                remainingItems = remainingItems,
                emptied = emptied
            )
        )
    }

    private fun applyIncomingTradeSignal(body: Map<String, Any?>) {
        val localId = latestLocalPayload?.playerId ?: return
        val fromId = MultiplayerSanitizer.sanitizeId(body["fromId"] as? String)
        val toId = MultiplayerSanitizer.sanitizeId(body["toId"] as? String)
        if (fromId.isBlank() || toId.isBlank() || fromId == localId || toId != localId) return
        val tradeId = MultiplayerSanitizer.sanitizeId(body["tid"] as? String)
        if (tradeId.isBlank()) return
        val typeRaw = (body["type"] as? String)?.uppercase().orEmpty()
        val type = runCatching { TradeSignalType.valueOf(typeRaw) }.getOrNull() ?: return
        _tradeSignalEvents.tryEmit(
            TradeSignalEvent(
                type = type,
                tradeId = tradeId,
                fromPlayerId = fromId,
                fromPlayerName = MultiplayerSanitizer.sanitizeName(body["fromName"] as? String),
                fromLevel = (body["fromLvl"].asIntOrNull() ?: 1).coerceIn(1, 999),
                fromVocation = MultiplayerSanitizer.safeVocation(body["fromVoc"] as? String),
                toPlayerId = toId,
                gold = (body["gold"].asIntOrNull() ?: 0).coerceIn(0, 1_000_000_000),
                items = parseItemStacks(body["items"]),
                locked = (body["locked"] as? Boolean) ?: false,
                confirmed = (body["confirmed"] as? Boolean) ?: false,
                offerVersion = (body["ver"].asIntOrNull() ?: 0).coerceAtLeast(0),
                reason = (body["reason"] as? String)?.trim()?.take(80)?.ifBlank { null }
            )
        )
    }

    private fun applyMonsterSync(body: Map<String, Any?>) {
        val floor = body["floor"].asIntOrNull() ?: return
        if (!MultiplayerSanitizer.isValidFloor(floor) || floor != currentFloor) return
        // Ignore our own host broadcasts if echoed
        val hostId = MultiplayerSanitizer.sanitizeId(body["hostId"] as? String)
        if (hostId.isNotBlank() && hostId == latestLocalPayload?.playerId) return

        val rawList = body["monsters"] as? List<*> ?: return
        val snapshots = rawList.mapNotNull { item ->
            val m = item.asStringMap() ?: return@mapNotNull null
            val id = m["id"].asIntOrNull() ?: return@mapNotNull null
            val typeName = (m["type"] as? String).orEmpty()
            val rawX = m["x"].asIntOrNull() ?: return@mapNotNull null
            val rawY = m["y"].asIntOrNull() ?: return@mapNotNull null
            val rawSx = m["sx"].asIntOrNull() ?: rawX
            val rawSy = m["sy"].asIntOrNull() ?: rawY
            val (cx, cy) = MultiplayerSanitizer.clampCoord(floor, rawX, rawY)
            val (csx, csy) = MultiplayerSanitizer.clampCoord(floor, rawSx, rawSy)
            val maxHp = (m["mhp"].asIntOrNull() ?: 50).coerceIn(1, 50_000)
            val hp = (m["hp"].asIntOrNull() ?: maxHp).coerceIn(0, maxHp)
            val tgt = (m["tgt"] as? String)?.let { MultiplayerSanitizer.sanitizeId(it) }?.ifBlank { null }
            val isSummon = (m["sum"] as? Boolean) ?: false
            val aoeTiles = parseTilePairs(m["aoe"], floor)
            SyncedMonsterSnapshot(id, typeName, floor, cx, cy, csx, csy, hp, maxHp, tgt, isSummon, aoeTiles)
        }
        _monsterSyncEvents.tryEmit(floor to snapshots)
    }

    private fun applyRemoteMonsterHit(body: Map<String, Any?>) {
        val localId = latestLocalPayload?.playerId
        val attackerId = MultiplayerSanitizer.sanitizeId(body["aid"] as? String)
        if (attackerId.isBlank() || attackerId == localId) return
        val floor = body["floor"].asIntOrNull() ?: return
        if (!MultiplayerSanitizer.isValidFloor(floor) || floor != currentFloor) return
        val monsterId = body["mid"].asIntOrNull() ?: return
        val dmg = (body["dmg"].asIntOrNull() ?: return).coerceIn(1, 5000)
        val resHp = (body["hp"].asIntOrNull() ?: 0).coerceIn(0, 50_000)
        val (fx, fy) = MultiplayerSanitizer.clampCoord(
            floor,
            body["fx"].asIntOrNull() ?: 0,
            body["fy"].asIntOrNull() ?: 0
        )
        val evt = RemoteMonsterHitEvent(
            monsterId = monsterId,
            floor = floor,
            attackerId = attackerId,
            attackerName = MultiplayerSanitizer.sanitizeName(body["aname"] as? String),
            damage = dmg,
            resultingHp = resHp,
            projectileKindName = (body["proj"] as? String)?.take(24),
            fromX = fx,
            fromY = fy
        )
        _monsterHitEvents.tryEmit(evt)
    }

    private fun applyRemoteMonsterAttack(body: Map<String, Any?>) {
        val localId = latestLocalPayload?.playerId
        val senderId = MultiplayerSanitizer.sanitizeId(body["sid"] as? String)
        if (senderId.isNotBlank() && senderId == localId) return
        val floor = body["floor"].asIntOrNull() ?: return
        if (!MultiplayerSanitizer.isValidFloor(floor) || floor != currentFloor) return
        val monsterId = body["mid"].asIntOrNull() ?: return
        val (fx, fy) = MultiplayerSanitizer.clampCoord(floor, body["fx"].asIntOrNull() ?: 0, body["fy"].asIntOrNull() ?: 0)
        val (tx, ty) = MultiplayerSanitizer.clampCoord(floor, body["tx"].asIntOrNull() ?: fx, body["ty"].asIntOrNull() ?: fy)
        val proj = (body["proj"] as? String)?.take(24)
        val aoeTiles = parseTilePairs(body["aoe"], floor)
        val targetId = (body["tgt"] as? String)?.let { MultiplayerSanitizer.sanitizeId(it) }?.ifBlank { null }
        val status = (body["st"] as? String)?.uppercase()?.takeIf { it == "POISON" || it == "FIRE" || it == "BURN" }
        _monsterAttackEvents.tryEmit(
            RemoteMonsterAttackEvent(
                monsterId = monsterId,
                floor = floor,
                fromX = fx,
                fromY = fy,
                toX = tx,
                toY = ty,
                projectileKindName = proj,
                aoeTiles = aoeTiles,
                targetPlayerId = targetId,
                inflictedStatus = status
            )
        )
    }

    private fun parseTilePairs(raw: Any?, floor: Int): List<Pair<Int, Int>> {
        val list = raw as? List<*> ?: return emptyList()
        return list.take(16).mapNotNull { entry ->
            val pair = entry as? List<*> ?: return@mapNotNull null
            if (pair.size < 2) return@mapNotNull null
            val rx = pair[0].asIntOrNull() ?: return@mapNotNull null
            val ry = pair[1].asIntOrNull() ?: return@mapNotNull null
            MultiplayerSanitizer.clampCoord(floor, rx, ry)
        }
    }

    private fun applyIncomingChat(body: Map<String, Any?>) {
        val text = MultiplayerSanitizer.sanitizeChatText(body["text"] as? String)
        if (text.isBlank()) return
        val sender = MultiplayerSanitizer.sanitizeName(body["sender"] as? String)
        val chName = (body["ch"] as? String).orEmpty()
        val channel = runCatching { ChatChannel.valueOf(chName) }.getOrDefault(ChatChannel.FLOOR)
        val floor = body["floor"].asIntOrNull() ?: currentFloor
        val msgId = MultiplayerSanitizer.sanitizeId(body["id"] as? String).ifBlank { "r_${UUID.randomUUID()}" }
        val ts = body["ts"].asLongOrNull() ?: nowProvider()
        val claimsAdmin = ((body["senderIsAdmin"] as? Boolean) == true) ||
            ((body["isAdmin"] as? Boolean) == true)
        val senderId = MultiplayerSanitizer.sanitizeId(body["sid"] as? String)
        val senderIsAdmin = claimsAdmin && isVerifiedAdmin(senderId, sender)

        appendChatMessage(
            ChatMessage(
                id = msgId,
                senderName = sender,
                text = text,
                channel = channel,
                floor = floor,
                timestampMs = ts,
                isLocal = false,
                senderIsAdmin = senderIsAdmin
            ),
            incrementUnread = true
        )
    }

    private fun appendChatMessage(msg: ChatMessage, incrementUnread: Boolean) {
        _uiState.update { st ->
            if (st.chatMessages.any { it.id == msg.id }) return@update st
            val unread = if (incrementUnread && !st.chatExpanded) (st.unreadChatCount + 1).coerceAtMost(99) else st.unreadChatCount
            st.copy(
                chatMessages = (st.chatMessages + msg).takeLast(40),
                unreadChatCount = unread
            )
        }
    }

    private fun isLocalPlayer(candidateId: String, candidateName: String?): Boolean {
        val local = latestLocalPayload ?: return false
        return isSelfIdentity(candidateId, candidateName, local.playerId, local.name)
    }

    private fun isSelfIdentity(
        candidateId: String,
        candidateName: String?,
        localId: String,
        localName: String
    ): Boolean {
        if (localId.isNotBlank() && candidateId == localId) return true
        val cleanLocal = MultiplayerSanitizer.sanitizeName(localName)
        val cleanCand = candidateName?.let { MultiplayerSanitizer.sanitizeName(it) }
        return cleanLocal.isNotBlank() && !cleanCand.isNullOrBlank() &&
            cleanCand.equals(cleanLocal, ignoreCase = true)
    }

    private fun isRegionVisible(
        remoteFloor: Int,
        remoteRegionId: String,
        localFloor: Int,
        localRegionId: String
    ): Boolean {
        if (remoteFloor != localFloor) return false
        return com.example.game.model.isRegionCompatible(localFloor, localRegionId, remoteRegionId)
    }

    private fun recomputePresenceAndHost() {
        val localId = latestLocalPayload?.playerId.orEmpty()
        val (remotes, realmRemotes) = synchronized(presenceMap) {
            val floorList = presenceMap.values
                .filter { !it.isSpectator && isRegionVisible(it.floor, it.regionId, currentFloor, currentRegionId) }
                .toList()
            val realmList = realmPresenceMap.values
                .filter { !it.isSpectator && !isLocalPlayer(it.playerId, it.name) }
                .sortedWith(compareByDescending<RemotePlayerState> { it.floor == currentFloor }.thenByDescending { it.level }.thenBy { it.name })
                .toList()
            floorList to realmList
        }
        val electedHost = electFloorHost(localId, floorJoinedAtMs, remotes)
        val isHost = electedHost == localId || _uiState.value.status != ConnectionStatus.ONLINE
        _uiState.update { st ->
            val floorCount = if (st.status == ConnectionStatus.ONLINE || remotes.isNotEmpty()) {
                1 + remotes.size
            } else {
                1
            }
            val realmCount = if (st.status == ConnectionStatus.ONLINE || realmRemotes.isNotEmpty()) {
                maxOf(floorCount, 1 + realmRemotes.size)
            } else {
                1
            }
            st.copy(
                isFloorHost = isHost,
                hostPlayerId = electedHost,
                floorOnlineCount = floorCount,
                remotePlayers = remotes,
                realmOnlineCount = realmCount,
                realmOnlinePlayers = realmRemotes
            )
        }
        updateNearbyPlayerNotifications(remotes)
    }

    private fun updateNearbyPlayerNotifications(remotes: List<RemotePlayerState>) {
        val local = latestLocalPayload ?: return
        val now = nowProvider()
        val systemMessages = ArrayList<ChatMessage>()
        val remotesById = remotes.associateBy { it.playerId }

        synchronized(presenceMap) {
            // Notify when a remote player enters the nearby area
            for (rp in remotes) {
                val dist = max(abs(rp.x - local.x), abs(rp.y - local.y))
                if (dist <= NEARBY_ENTER_TILES && rp.playerId !in nearbyNotifiedPlayers) {
                    nearbyNotifiedPlayers[rp.playerId] = rp.name
                    systemMessages.add(
                        ChatMessage(
                            id = "online_in_${rp.playerId}_${now}_${refCounter.getAndIncrement()}",
                            senderName = "Online",
                            text = "[Online] ${rp.name} is nearby at (${rp.x}, ${rp.y}).",
                            channel = ChatChannel.SYSTEM,
                            floor = currentFloor,
                            timestampMs = now,
                            isLocal = false
                        )
                    )
                }
            }

            // Notify when a previously nearby player moves far away, switches floor/region, or leaves
            val iter = nearbyNotifiedPlayers.entries.iterator()
            while (iter.hasNext()) {
                val (pid, prevName) = iter.next()
                val rp = remotesById[pid]
                val dist = if (rp != null) max(abs(rp.x - local.x), abs(rp.y - local.y)) else Int.MAX_VALUE
                if (rp == null || dist > NEARBY_EXIT_TILES) {
                    iter.remove()
                    systemMessages.add(
                        ChatMessage(
                            id = "online_out_${pid}_${now}_${refCounter.getAndIncrement()}",
                            senderName = "Online",
                            text = "[Online] $prevName left the area.",
                            channel = ChatChannel.SYSTEM,
                            floor = currentFloor,
                            timestampMs = now,
                            isLocal = false
                        )
                    )
                }
            }
        }

        for (msg in systemMessages) {
            appendChatMessage(msg, incrementUnread = false)
        }
    }

    private fun parseRemotePlayer(
        meta: Map<String, Any?>,
        fallbackId: String,
        animNow: Long,
        existing: RemotePlayerState?
    ): RemotePlayerState? {
        val id = MultiplayerSanitizer.sanitizeId(meta["playerId"] as? String ?: fallbackId)
        if (id.isBlank()) return null
        val floor = meta["floor"].asIntOrNull() ?: currentFloor
        if (!MultiplayerSanitizer.isValidFloor(floor)) return null
        val regionId = MultiplayerSanitizer.sanitizeRegionId(
            (meta["regionId"] as? String) ?: existing?.regionId
        )
        val rawX = meta["x"].asIntOrNull() ?: existing?.x ?: return null
        val rawY = meta["y"].asIntOrNull() ?: existing?.y ?: return null
        val (cx, cy) = MultiplayerSanitizer.clampCoord(floor, rawX, rawY)
        val rawTargetX = meta["targetX"].asIntOrNull() ?: meta["toX"].asIntOrNull() ?: cx
        val rawTargetY = meta["targetY"].asIntOrNull() ?: meta["toY"].asIntOrNull() ?: cy
        val (tx, ty) = MultiplayerSanitizer.clampCoord(floor, rawTargetX, rawTargetY)
        val rawFromX = meta["fromX"].asIntOrNull()
        val rawFromY = meta["fromY"].asIntOrNull()
        val parsedMoveSpeed = (meta["speed"].asFloatOrNull() ?: existing?.moveSpeed ?: RemotePlayerInterpolator.WALK_SPEED_TILES_PER_SEC)
            .coerceIn(2.5f, 8.5f)
        val moved = existing != null && (existing.x != cx || existing.y != cy)
        val hasTargetLead = tx != cx || ty != cy
        val maxHp = (meta["maxHp"].asIntOrNull() ?: existing?.maxHp ?: 150).coerceIn(1, 50_000)
        val hp = (meta["hp"].asIntOrNull() ?: existing?.hp ?: maxHp).coerceIn(0, maxHp)
        val joinedAt = meta["joinedAt"].asLongOrNull() ?: existing?.joinedAt ?: nowProvider()
        val lastSeenMs = meta["lastSeen"].asLongOrNull()
            ?: meta["lastSeenMs"].asLongOrNull()
            ?: nowProvider()

        val outfitMap = meta["outfitColors"].asStringMap()
        val rawTunic = outfitMap?.get("tunic").asIntOrNull() ?: meta["tunicColorIndex"].asIntOrNull() ?: existing?.tunicColorIndex ?: 0
        val rawHair = outfitMap?.get("hair").asIntOrNull() ?: meta["hairColorIndex"].asIntOrNull() ?: existing?.hairColorIndex ?: 0
        val rawFacing = (meta["facing"] as? String) ?: (meta["direction"] as? String)
        val parsedDir = rawFacing?.let { MultiplayerSanitizer.safeDirection(it) }
            ?: when {
                hasTargetLead -> inferDirection(cx, cy, tx, ty)
                moved -> inferDirection(existing.x, existing.y, cx, cy)
                else -> existing?.direction ?: com.example.game.model.Direction.SOUTH
            }
        val parsedAction = (meta["actionState"] as? String)?.let { MultiplayerSanitizer.safeActionState(it) }
            ?: if (moved || hasTargetLead) PlayerActionState.WALKING else (existing?.actionState ?: PlayerActionState.IDLE)
        val actionTriggered = parsedAction == PlayerActionState.ATTACKING ||
            parsedAction == PlayerActionState.CASTING ||
            parsedAction == PlayerActionState.HEALING

        fun parseGearId(primaryKey: String, altKey: String?, existingVal: String?): String? {
            val hasKey = meta.containsKey(primaryKey) || (altKey != null && meta.containsKey(altKey))
            if (!hasKey) return existingVal
            val raw = (meta[primaryKey] as? String) ?: altKey?.let { meta[it] as? String }
            return raw?.trim()?.take(40)?.filter { it.isLetterOrDigit() || it == '_' }?.takeIf { it.isNotEmpty() }
        }

        val parsedWeaponId = parseGearId("weaponId", null, existing?.weaponId)
        val parsedOffhandId = parseGearId("offhandId", "shieldId", existing?.offhandId)
        val parsedArmorId = parseGearId("armorId", null, existing?.armorId)
        val parsedHelmetId = parseGearId("helmetId", null, existing?.helmetId)
        val parsedBootsId = parseGearId("bootsId", null, existing?.bootsId)

        val parsedIsAdmin = isVerifiedAdmin(id, (meta["name"] as? String) ?: existing?.name)
        val parsedIsSpectator = (meta["isSpectator"] as? Boolean) ?: false

        return RemotePlayerState(
            playerId = id,
            name = MultiplayerSanitizer.sanitizeName(meta["name"] as? String ?: existing?.name),
            level = (meta["level"].asIntOrNull() ?: existing?.level ?: 1).coerceIn(1, 999),
            vocation = MultiplayerSanitizer.safeVocation(meta["vocation"] as? String ?: existing?.vocation?.name),
            tunicColorIndex = MultiplayerSanitizer.clampTunicIndex(rawTunic),
            hairColorIndex = MultiplayerSanitizer.clampHairIndex(rawHair),
            x = cx,
            y = cy,
            prevX = when {
                moved -> existing.x
                rawFromX != null -> MultiplayerSanitizer.clampCoord(floor, rawFromX, rawFromY ?: cy).first
                else -> cx
            },
            prevY = when {
                moved -> existing.y
                rawFromY != null -> MultiplayerSanitizer.clampCoord(floor, rawFromX ?: cx, rawFromY).second
                else -> cy
            },
            targetX = tx,
            targetY = ty,
            moveSpeed = parsedMoveSpeed,
            lastMoveMs = if (moved || hasTargetLead) animNow else (existing?.lastMoveMs ?: animNow),
            networkReceivedMs = animNow,
            floor = floor,
            hp = hp,
            maxHp = maxHp,
            joinedAt = joinedAt,
            isPoisoned = (meta["psn"] as? Boolean) ?: existing?.isPoisoned ?: false,
            isBurning = (meta["brn"] as? Boolean) ?: existing?.isBurning ?: false,
            direction = parsedDir,
            actionState = parsedAction,
            lastActionMs = if (actionTriggered) animNow else (existing?.lastActionMs ?: 0L),
            regionId = regionId,
            lastSeenMs = lastSeenMs,
            weaponId = parsedWeaponId,
            offhandId = parsedOffhandId,
            armorId = parsedArmorId,
            helmetId = parsedHelmetId,
            bootsId = parsedBootsId,
            isAdmin = parsedIsAdmin,
            isSpectator = parsedIsSpectator,
            buildCode = (meta["bc"].asIntOrNull() ?: existing?.buildCode ?: 0).coerceIn(0, 1_000_000)
        )
    }

    private fun inferDirection(fromX: Int, fromY: Int, toX: Int, toY: Int): com.example.game.model.Direction {
        val dx = toX - fromX
        val dy = toY - fromY
        return when {
            abs(dx) >= abs(dy) ->
                if (dx >= 0) com.example.game.model.Direction.EAST else com.example.game.model.Direction.WEST
            dy >= 0 -> com.example.game.model.Direction.SOUTH
            else -> com.example.game.model.Direction.NORTH
        }
    }

    private fun extractFirstMeta(entry: Map<String, Any?>): Map<String, Any?>? {
        val metas = entry["metas"] as? List<*> ?: return entry
        return metas.firstOrNull().asStringMap()
    }

    internal fun movementPayloadToMap(p: LocalPlayerPresencePayload): Map<String, Any?> = mapOf(
        "playerId" to p.playerId,
        "name" to MultiplayerSanitizer.sanitizeName(p.name),
        "x" to p.x,
        "y" to p.y,
        "fromX" to p.fromX,
        "fromY" to p.fromY,
        "targetX" to p.targetX,
        "targetY" to p.targetY,
        "toX" to p.targetX,
        "toY" to p.targetY,
        "speed" to p.moveSpeed,
        "ts" to (if (p.lastSeenMs > 0L) p.lastSeenMs else nowProvider()),
        "floor" to p.floor,
        "regionId" to normalizeRegionId(p.regionId),
        "facing" to p.direction.name,
        "actionState" to p.actionState.name,
        "hp" to p.hp,
        "maxHp" to p.maxHp,
        "weaponId" to (p.weaponId ?: ""),
        "offhandId" to (p.offhandId ?: ""),
        "armorId" to (p.armorId ?: ""),
        "helmetId" to (p.helmetId ?: ""),
        "isAdmin" to p.isAdmin,
        "isSpectator" to p.isSpectator,
        "bc" to p.buildCode
    )

    private fun playerPayloadToMap(p: LocalPlayerPresencePayload): Map<String, Any?> = mapOf(
        "playerId" to p.playerId,
        "joinedAt" to p.joinedAt,
        "lastSeen" to (if (p.lastSeenMs > 0L) p.lastSeenMs else nowProvider()),
        "name" to MultiplayerSanitizer.sanitizeName(p.name),
        "level" to p.level,
        "vocation" to p.vocation.name,
        "tunicColorIndex" to p.tunicColorIndex,
        "hairColorIndex" to p.hairColorIndex,
        "outfitColors" to mapOf(
            "tunic" to p.tunicColorIndex,
            "hair" to p.hairColorIndex
        ),
        "x" to p.x,
        "y" to p.y,
        "fromX" to p.fromX,
        "fromY" to p.fromY,
        "targetX" to p.targetX,
        "targetY" to p.targetY,
        "speed" to p.moveSpeed,
        "floor" to p.floor,
        "regionId" to normalizeRegionId(p.regionId),
        "facing" to p.direction.name,
        "direction" to p.direction.name,
        "actionState" to p.actionState.name,
        "hp" to p.hp,
        "maxHp" to p.maxHp,
        "psn" to p.isPoisoned,
        "brn" to p.isBurning,
        "weaponId" to (p.weaponId ?: ""),
        "offhandId" to (p.offhandId ?: ""),
        "armorId" to (p.armorId ?: ""),
        "helmetId" to (p.helmetId ?: ""),
        "bootsId" to (p.bootsId ?: ""),
        "isAdmin" to p.isAdmin,
        "isSpectator" to p.isSpectator,
        "bc" to p.buildCode
    )

    @Suppress("UNCHECKED_CAST")
    private fun Any?.asStringMap(): Map<String, Any?>? = this as? Map<String, Any?>

    private fun Any?.asIntOrNull(): Int? = when (this) {
        is Number -> this.toInt()
        is String -> this.toIntOrNull()
        else -> null
    }

    private fun Any?.asLongOrNull(): Long? = when (this) {
        is Number -> this.toLong()
        is String -> this.toLongOrNull()
        else -> null
    }

    private fun Any?.asFloatOrNull(): Float? = when (this) {
        is Number -> this.toFloat()
        is String -> this.toFloatOrNull()
        else -> null
    }
}
