package com.example.game.multiplayer

enum class PartySignalType { INVITE, ACCEPT, DECLINE, ROSTER, LEAVE }

/** One party message sent over the world channel to a single player ([toId]). */
data class PartySignal(
    val type: PartySignalType,
    val partyId: String,
    val fromId: String,
    val fromName: String,
    val toId: String,
    /** Full member list (id to name), sent by the leader with ROSTER. */
    val members: List<Pair<String, String>> = emptyList()
)

data class PartyInvite(val leaderId: String, val fromId: String, val fromName: String, val expiresAtMs: Long)

/**
 * The local player's party. [members] includes the local player; the party id is the leader's id.
 * Not saved: parties end when the app closes.
 */
data class PartyState(
    val leaderId: String? = null,
    val members: Map<String, String> = emptyMap(),
    val incomingInvite: PartyInvite? = null,
    /** Leader whose invite we just accepted; their roster puts us in the party. */
    val joiningLeaderId: String? = null
) {
    val inParty: Boolean get() = leaderId != null && members.size >= 2
    fun isLeader(selfId: String): Boolean = leaderId == selfId
    fun otherIds(selfId: String): Set<String> = members.keys - selfId
}

/**
 * Pure party rules: invites, joining, leaving and keeping every member's roster in sync. The leader
 * owns the roster and re-sends it to everyone whenever it changes.
 */
object PartyCoordinator {
    const val MAX_SIZE = 4
    const val INVITE_TIMEOUT_MS = 30_000L
    /** Party members within this many tiles (same floor) share kill credit and the party bonus. */
    const val SHARE_RANGE = 15
    /** Extra XP per nearby party member, up to 3 members (+30%). */
    const val BONUS_PER_MEMBER = 0.10

    data class Result(val party: PartyState, val outbound: List<PartySignal> = emptyList(), val log: String? = null)

    fun bonusMultiplier(nearbyMembers: Int): Double = BONUS_PER_MEMBER * nearbyMembers.coerceIn(0, MAX_SIZE - 1)

    fun invite(party: PartyState, selfId: String, selfName: String, targetId: String, targetName: String): Result {
        if (targetId.isBlank() || targetId == selfId) return Result(party, log = "You can't invite yourself.")
        if (party.inParty && !party.isLeader(selfId)) return Result(party, log = "Only the party leader can invite.")
        if (targetId in party.members) return Result(party, log = "$targetName is already in your party.")
        if (party.members.size >= MAX_SIZE) return Result(party, log = "Your party is full ($MAX_SIZE players).")
        val partyId = party.leaderId ?: selfId
        return Result(
            party,
            listOf(PartySignal(PartySignalType.INVITE, partyId, selfId, selfName, targetId)),
            "Party invite sent to $targetName."
        )
    }

    fun accept(party: PartyState, selfId: String, selfName: String, nowMs: Long): Result {
        val inv = party.incomingInvite ?: return Result(party)
        if (nowMs > inv.expiresAtMs) return Result(party.copy(incomingInvite = null), log = "That party invite expired.")
        if (party.inParty) return Result(party.copy(incomingInvite = null), log = "Leave your party first.")
        return Result(
            party.copy(incomingInvite = null, joiningLeaderId = inv.leaderId),
            listOf(PartySignal(PartySignalType.ACCEPT, inv.leaderId, selfId, selfName, inv.fromId)),
            "Joining ${inv.fromName}'s party..."
        )
    }

    fun decline(party: PartyState, selfId: String, selfName: String): Result {
        val inv = party.incomingInvite ?: return Result(party)
        return Result(
            party.copy(incomingInvite = null),
            listOf(PartySignal(PartySignalType.DECLINE, inv.leaderId, selfId, selfName, inv.fromId))
        )
    }

    fun leave(party: PartyState, selfId: String, selfName: String): Result {
        if (!party.inParty) return Result(PartyState(incomingInvite = party.incomingInvite))
        val leaderId = party.leaderId!!
        val outbound = if (party.isLeader(selfId)) {
            // Leader leaving ends the party for everyone
            party.otherIds(selfId).map { PartySignal(PartySignalType.LEAVE, leaderId, selfId, selfName, it) }
        } else {
            listOf(PartySignal(PartySignalType.LEAVE, leaderId, selfId, selfName, leaderId))
        }
        return Result(PartyState(incomingInvite = party.incomingInvite), outbound, "You left the party.")
    }

    private fun rosterSignals(leaderId: String, leaderName: String, members: Map<String, String>): List<PartySignal> {
        val list = members.entries.map { it.key to it.value }
        return members.keys.filter { it != leaderId }.map {
            PartySignal(PartySignalType.ROSTER, leaderId, leaderId, leaderName, it, list)
        }
    }

    fun onSignal(party: PartyState, selfId: String, selfName: String, sig: PartySignal, nowMs: Long): Result {
        if (sig.toId != selfId || sig.fromId == selfId) return Result(party)
        return when (sig.type) {
            PartySignalType.INVITE -> {
                if (party.inParty) {
                    Result(party, listOf(PartySignal(PartySignalType.DECLINE, sig.partyId, selfId, selfName, sig.fromId)))
                } else {
                    Result(
                        party.copy(incomingInvite = PartyInvite(sig.partyId, sig.fromId, sig.fromName, nowMs + INVITE_TIMEOUT_MS)),
                        log = "${sig.fromName} invited you to a party."
                    )
                }
            }
            PartySignalType.DECLINE -> Result(party, log = "${sig.fromName} declined the party invite.")
            PartySignalType.ACCEPT -> {
                val leading = !party.inParty || party.isLeader(selfId)
                if (!leading || sig.partyId != (party.leaderId ?: selfId)) return Result(party)
                val current = if (party.inParty) party.members else mapOf(selfId to selfName)
                if (current.size >= MAX_SIZE) {
                    return Result(party, listOf(PartySignal(PartySignalType.LEAVE, selfId, selfId, selfName, sig.fromId)), "Party is full.")
                }
                val members = current + (sig.fromId to sig.fromName)
                Result(
                    party.copy(leaderId = selfId, members = members, joiningLeaderId = null),
                    rosterSignals(selfId, selfName, members),
                    "${sig.fromName} joined your party."
                )
            }
            PartySignalType.ROSTER -> {
                // Only the leader sends rosters: accept ours, or the one we're joining
                val ours = party.inParty && party.leaderId == sig.fromId
                val joining = party.joiningLeaderId == sig.fromId
                if (sig.partyId != sig.fromId || (!ours && !joining)) return Result(party)
                val members = sig.members.toMap()
                if (selfId !in members || members.size < 2) {
                    return Result(PartyState(incomingInvite = party.incomingInvite), log = "You are no longer in a party.")
                }
                val log = if (joining && !ours) "You joined ${sig.fromName}'s party." else null
                Result(party.copy(leaderId = sig.fromId, members = members, joiningLeaderId = null), log = log)
            }
            PartySignalType.LEAVE -> {
                if (!party.inParty) {
                    // A full party turned down our join
                    return if (party.joiningLeaderId == sig.fromId) Result(party.copy(joiningLeaderId = null), log = "That party is full.") else Result(party)
                }
                when {
                    sig.fromId == party.leaderId -> Result(PartyState(incomingInvite = party.incomingInvite), log = "The party was disbanded.")
                    party.isLeader(selfId) && sig.fromId in party.members -> {
                        val members = party.members - sig.fromId
                        if (members.size < 2) {
                            Result(PartyState(incomingInvite = party.incomingInvite), log = "${sig.fromName} left. The party is over.")
                        } else {
                            Result(party.copy(members = members), rosterSignals(selfId, selfName, members), "${sig.fromName} left the party.")
                        }
                    }
                    else -> Result(party)
                }
            }
        }
    }
}
