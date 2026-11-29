package com.example

import com.example.game.engine.GameEngine
import com.example.game.multiplayer.PartyCoordinator
import com.example.game.multiplayer.PartySignal
import com.example.game.multiplayer.PartySignalType
import com.example.game.multiplayer.PartyState
import com.example.game.multiplayer.RemoteMonsterHitEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartyTest {
    /** Tiny in-memory "network": delivers each outbound signal to its target until quiet. */
    private class Net {
        val names = mapOf("a" to "Ann", "b" to "Bo", "c" to "Cy")
        val parties = mutableMapOf("a" to PartyState(), "b" to PartyState(), "c" to PartyState())

        fun deliver(out: List<PartySignal>) {
            var queue = out
            while (queue.isNotEmpty()) {
                val next = mutableListOf<PartySignal>()
                for (sig in queue) {
                    val res = PartyCoordinator.onSignal(parties.getValue(sig.toId), sig.toId, names.getValue(sig.toId), sig, 0L)
                    parties[sig.toId] = res.party
                    next += res.outbound
                }
                queue = next
            }
        }

        fun apply(id: String, res: PartyCoordinator.Result) {
            parties[id] = res.party
            deliver(res.outbound)
        }

        fun join(leader: String, member: String) {
            apply(leader, PartyCoordinator.invite(parties.getValue(leader), leader, names.getValue(leader), member, names.getValue(member)))
            assertNotNull(parties.getValue(member).incomingInvite)
            apply(member, PartyCoordinator.accept(parties.getValue(member), member, names.getValue(member), 0L))
        }
    }

    @Test
    fun inviteAcceptAndLeaveKeepEveryoneInSync() {
        val net = Net()
        net.join("a", "b")
        net.join("a", "c")
        for (id in listOf("a", "b", "c")) {
            assertEquals(setOf("a", "b", "c"), net.parties.getValue(id).members.keys)
            assertEquals("a", net.parties.getValue(id).leaderId)
        }
        // Only the leader may invite
        assertTrue(PartyCoordinator.invite(net.parties.getValue("b"), "b", "Bo", "x", "Xi").outbound.isEmpty())

        net.apply("c", PartyCoordinator.leave(net.parties.getValue("c"), "c", "Cy"))
        assertEquals(setOf("a", "b"), net.parties.getValue("a").members.keys)
        assertEquals(setOf("a", "b"), net.parties.getValue("b").members.keys)
        assertFalse(net.parties.getValue("c").inParty)

        // Leader leaving disbands the party
        net.apply("a", PartyCoordinator.leave(net.parties.getValue("a"), "a", "Ann"))
        assertFalse(net.parties.getValue("b").inParty)
    }

    @Test
    fun aNearbyPartyMembersKillCountsForYou() {
        val base = GameEngine.createNewWorld("Healer")
        val m = base.monsters.first { it.floor == base.floor }
        val s = base.copy(
            saveId = "me",
            partyMemberIds = setOf("pal"),
            monsters = base.monsters.map { if (it.id == m.id) it.copy(hp = 5) else it }
        )
        val kill = RemoteMonsterHitEvent(m.id, m.floor, "pal", "Pal", 50, 0, null, s.playerX + 3, s.playerY)
        val shared = GameEngine.applyRemoteMonsterHit(s, kill, "me", false, 1_000L)
        assertTrue("party kill should give XP", shared.xp > s.xp)

        val stranger = GameEngine.applyRemoteMonsterHit(s.copy(partyMemberIds = emptySet()), kill, "me", false, 1_000L)
        assertEquals(s.xp, stranger.xp)

        val farAway = kill.copy(fromX = s.playerX + 40)
        assertEquals(s.xp, GameEngine.applyRemoteMonsterHit(s, farAway, "me", false, 1_000L).xp)
    }

    @Test
    fun partyBonusGrowsWithNearbyMembers() {
        assertEquals(0.0, PartyCoordinator.bonusMultiplier(0), 1e-9)
        assertEquals(0.2, PartyCoordinator.bonusMultiplier(2), 1e-9)
        assertEquals(0.3, PartyCoordinator.bonusMultiplier(5), 1e-9)
    }
}
