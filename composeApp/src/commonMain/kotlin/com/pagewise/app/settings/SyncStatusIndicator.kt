package com.pagewise.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pagewise.app.theme.*
import com.pagewise.sync.SyncState
import com.pagewise.sync.SyncStatus

/**
 * Sync status indicator (PW-039): shows synced / pending / offline /
 * failed / disabled and offers the manual retry action when one helps.
 */
@Composable
fun SyncStatusIndicator(status: SyncStatus, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val (dot, label) = when (status.state) {
        SyncState.DISABLED -> InkSecondary to "Not signed in"
        SyncState.SYNCED -> Color(0xFF3F7E4F) to "Synced"
        SyncState.SYNCING -> Terracotta to "Syncing…"
        SyncState.PENDING -> MutedGold to "${status.pendingCount} change(s) waiting to sync"
        SyncState.OFFLINE -> InkSecondary to "Offline — will retry when back online"
        SyncState.FAILED -> Color(0xFFB3261E) to "Sync failed"
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(dot, CircleShape))
        Spacer(Modifier.width(Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = Ink)
            status.lastError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            }
        }
        if (status.state == SyncState.FAILED || status.state == SyncState.PENDING) {
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}
