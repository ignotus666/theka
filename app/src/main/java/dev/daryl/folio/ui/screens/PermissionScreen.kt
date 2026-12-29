package dev.daryl.folio.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.daryl.folio.ui.t

@Composable
fun PermissionScreen(onGrant: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.systemBarsPadding().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(shape = RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.FolderOpen, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(56.dp)
                    )
                }
            }
            Spacer(Modifier.size(32.dp))
            Text(t("Welcome to Theka"), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.size(12.dp))
            Text(
                t(
                    "To browse, move, delete and extract files anywhere on your phone and SD card, " +
                        "Theka needs \"All files access\". No ads, no tracking — your files stay on your device."
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.size(32.dp))
            Button(onClick = onGrant, modifier = Modifier.fillMaxWidth()) {
                Text(t("Grant access"), modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }
}
