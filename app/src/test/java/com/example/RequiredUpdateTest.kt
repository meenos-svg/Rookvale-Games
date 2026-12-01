package com.example

import com.example.game.update.GitHubUpdateChecker
import com.example.game.update.UpdateCheckState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RequiredUpdateTest {
    private fun json(min: Int) = """
        {
          "name": "Rookvale Latest Android Build",
          "html_url": "https://github.com/meenos-svg/Rookvale-Games/releases/tag/latest",
          "published_at": "2026-12-01T10:00:00Z",
          "body": "Automated Android APK build (`v1.0.95`, `versionCode 95`, `debug` signed). Oldest version allowed to play: `minBuild $min`"
        }
    """.trimIndent()

    private fun check(installed: Int, min: Int, dismissed: String? = null) = GitHubUpdateChecker.evaluateUpdateFromJson(
        rawJson = json(min),
        installedBuildTimeIso = "2026-11-01T00:00:00Z",
        dismissedReleaseIso = dismissed,
        baseState = UpdateCheckState(currentVersionLabel = "v1.0.$installed", buildCode = installed)
    )

    @Test
    fun olderThanMinimumMustUpdateEvenIfBannerWasDismissed() {
        val r = check(installed = 90, min = 92, dismissed = "2026-12-02T00:00:00Z")
        assertEquals(92, r.minBuild)
        assertTrue(r.updateRequired)
    }

    @Test
    fun atOrAboveMinimumIsOptional() {
        assertFalse(check(installed = 92, min = 92).updateRequired)
        assertTrue(check(installed = 92, min = 92).updateAvailable)
        assertFalse(check(installed = 95, min = 92).updateRequired)
        assertFalse(UpdateCheckState(buildCode = 50).updateRequired)
    }
}
