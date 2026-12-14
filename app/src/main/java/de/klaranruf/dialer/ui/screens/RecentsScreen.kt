package de.klaranruf.dialer.ui.screens

import android.provider.CallLog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.klaranruf.dialer.data.CallLogEntry
import de.klaranruf.dialer.ui.components.InitialsAvatar
import de.klaranruf.dialer.ui.viewmodel.CallLogFilter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecentsScreen(
    entries: List<CallLogEntry>,
    selectedFilter: CallLogFilter,
    hasCallLogPermission: Boolean,
    onSelectFilter: (CallLogFilter) -> Unit,
    onRequestPermissions: () -> Unit,
    onRefresh: () -> Unit,
    onCall: (String) -> Unit,
    onOpenInDialpad: (String) -> Unit,
    onDeleteEntry: (Long) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CallLogFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Aktualisieren")
            }
        }

        if (!hasCallLogPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Anrufliste-Berechtigung fehlt",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Erlaube den Zugriff auf die Anrufliste, damit verpasste und letzte Anrufe hier angezeigt werden.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onRequestPermissions) {
                        Text("Berechtigungen erteilen")
                    }
                }
            }
            return
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Keine Anrufe in dieser Ansicht",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(entries, key = { it.id }) { entry ->
                CallLogRow(
                    entry = entry,
                    onCall = { if (entry.number.isNotBlank()) onCall(entry.number) },
                    onOpenInDialpad = { if (entry.number.isNotBlank()) onOpenInDialpad(entry.number) },
                    onDelete = { onDeleteEntry(entry.id) }
                )
            }
        }
    }
}

@Composable
private fun CallLogRow(
    entry: CallLogEntry,
    onCall: () -> Unit,
    onOpenInDialpad: () -> Unit,
    onDelete: () -> Unit
) {
    val typeIcon = when (entry.type) {
        CallLog.Calls.INCOMING_TYPE -> Icons.Rounded.CallReceived
        CallLog.Calls.OUTGOING_TYPE -> Icons.Rounded.CallMade
        else -> Icons.Rounded.CallMissed
    }
    val typeTint = when (entry.type) {
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> MaterialTheme.colorScheme.error
        CallLog.Calls.INCOMING_TYPE -> Color(0xFF14804A)
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        onClick = onCall,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InitialsAvatar(name = entry.displayTitle, size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (entry.isMissed) FontWeight.Bold else FontWeight.Medium,
                    color = if (entry.isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = null,
                        tint = typeTint,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = buildString {
                            append(formatCallTimestamp(entry.dateMillis))
                            if (entry.durationSeconds > 0) {
                                append(" • ")
                                append(formatDurationShort(entry.durationSeconds))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!entry.cachedName.isNullOrBlank() && entry.number.isNotBlank()) {
                    Text(
                        text = entry.number,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onOpenInDialpad) {
                Icon(
                    imageVector = Icons.Rounded.Dialpad,
                    contentDescription = "Ins Tastenfeld übernehmen",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Eintrag löschen",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
            IconButton(onClick = onCall) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Anrufen",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun formatCallTimestamp(millis: Long): String {
    val sdf = SimpleDateFormat("dd.MM. HH:mm", Locale.GERMANY)
    return sdf.format(Date(millis))
}

private fun formatDurationShort(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}
