package com.example

import com.example.game.multiplayer.RemotePlayerState
import com.example.game.multiplayer.VersionCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCheckTest {
    private fun p(id: String, build: Int) = RemotePlayerState(
        playerId = id, name = id, level = 10, vocation = com.example.game.model.Vocation.ADVENTURER,
        tunicColorIndex = 0, hairColorIndex = 0, x = 0, y = 0, floor = 0, hp = 1, maxHp = 1, buildCode = build
    )

    @Test
    fun warnsOncePerPlayerAndBuild() {
        val players = listOf(p("old", 87), p("same", 90), p("new", 91), p("unknown", 0))
        val w = VersionCheck.newWarnings(90, players, emptySet())
        assertEquals(listOf("old:87", "new:91"), w.map { it.first })
        assertTrue(w[0].second.contains("older"))
        assertTrue(w[1].second.contains("newer"))
        assertTrue(VersionCheck.newWarnings(90, players, w.map { it.first }.toSet()).isEmpty())
    }
}
