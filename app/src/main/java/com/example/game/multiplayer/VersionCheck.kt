package com.example.game.multiplayer

/**
 * Spots other online players running a different app build. Different builds can number monsters
 * differently, which makes monsters show the wrong level or position, so players are told once.
 */
object VersionCheck {
    /** Warnings to show now, keyed "playerId:build" so each is shown once per session. */
    fun newWarnings(localBuild: Int, players: List<RemotePlayerState>, alreadyWarned: Set<String>): List<Pair<String, String>> =
        players
            .filter { it.buildCode > 0 && localBuild > 0 && it.buildCode != localBuild }
            .distinctBy { it.playerId }
            .mapNotNull { p ->
                val key = "${p.playerId}:${p.buildCode}"
                if (key in alreadyWarned) return@mapNotNull null
                val msg = if (p.buildCode < localBuild) {
                    "${p.name} is on an older version (v1.0.${p.buildCode}). Monsters can look wrong until they update."
                } else {
                    "${p.name} has a newer version (v1.0.${p.buildCode}). Update your game so monsters match."
                }
                key to msg
            }
}
