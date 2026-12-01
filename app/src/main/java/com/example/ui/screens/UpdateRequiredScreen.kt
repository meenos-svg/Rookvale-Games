package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ParchmentLight
import com.example.ui.theme.ParchmentMuted
import com.example.ui.theme.StoneElevated
import com.example.ui.theme.TorchGold

/** Shown instead of the game when this build is older than the required minimum. */
@Composable
fun UpdateRequiredScreen(installedLabel: String, onDownload: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(ObsidianVoid).padding(24.dp).testTag("update_required_screen"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = StoneElevated,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, TorchGold),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Update Required", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = TorchGold)
                Text(
                    "A new version of Rookvale is out and this one can no longer play online with others. " +
                        "Download and install the update to keep playing. Your character is saved.",
                    style = MaterialTheme.typography.bodyMedium, color = ParchmentLight, textAlign = TextAlign.Center
                )
                Text("Installed: $installedLabel", style = MaterialTheme.typography.labelSmall, color = ParchmentMuted)
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColors(containerColor = TorchGold, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("update_required_download")
                ) { Text("Download Update", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
