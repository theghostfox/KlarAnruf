package de.klaranruf.dialer.ui.screens

import android.provider.CallLog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.klaranruf.dialer.data.CallLogEntry
import de.klaranruf.dialer.data.ContactEntry
import de.klaranruf.dialer.data.FavoriteContact
import de.klaranruf.dialer.ui.components.ContactAvatar
import de.klaranruf.dialer.ui.components.groupedCardShape
import de.klaranruf.dialer.ui.viewmodel.CallLogFilter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class CallLogSection(
    val title: String,
    val items: List<CallLogEntry>
)

@Composable
fun HomeScreen(
    callLogs: List<CallLogEntry>,
    favorites: List<FavoriteContact>,
    canBlockNumbers: Boolean,
    searchContacts: List<ContactEntry>,
    searchQuery: String,
    selectedFilter: CallLogFilter,
    hasCallLogPermission: Boolean,
    onSelectFilter: (CallLogFilter) -> Unit,
    onRequestPermissions: () -> Unit,
    onCall: (String) -> Unit,
    onOpenInDialpad: (String) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onBlockNumber: (String) -> Unit
) {
    var expandedEntryId by remember { mutableStateOf<Long?>(null) }

    // When user types in the top search bar, show matching contacts and logs
    if (searchQuery.isNotBlank()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (searchContacts.isNotEmpty()) {
                item(key = "search_contacts_hdr") {
                    Text(
                        text = "Kontakte",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp)
                    )
                }
                itemsIndexed(
                    searchContacts.take(20),
                    key = { _, c -> "sc_${c.id}_${c.normalizedNumber}" }
                ) { idx, contact ->
                    val shape = groupedCardShape(idx, minOf(searchContacts.size, 20))
                    Surface(
                        onClick = { onCall(contact.number) },
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ContactAvatar(name = contact.name, photoUri = contact.photoUri, size = 44.dp)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${contact.label} • ${contact.number}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onCall(contact.number) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = "Anrufen",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (callLogs.isNotEmpty()) {
                item(key = "search_logs_hdr") {
                    Text(
                        text = "Anrufverlauf",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp)
                    )
                }
                itemsIndexed(callLogs.take(20), key = { _, e -> "sl_${e.id}" }) { idx, entry ->
                    CallLogExpressiveCard(
                        entry = entry,
                        shape = groupedCardShape(idx, minOf(callLogs.size, 20)),
                        isExpanded = expandedEntryId == entry.id,
                        onToggleExpand = {
                            expandedEntryId = if (expandedEntryId == entry.id) null else entry.id
                        },
                        onCall = { if (entry.number.isNotBlank()) onCall(entry.number) },
                        onOpenInDialpad = { if (entry.number.isNotBlank()) onOpenInDialpad(entry.number) },
                        onDelete = { onDeleteEntry(entry.id) },
                        onBlock = { onBlockNumber(entry.number) }.takeIf { canBlockNumbers && entry.number.isNotBlank() }
                    )
                }
            }

            if (searchContacts.isEmpty() && callLogs.isEmpty()) {
                item(key = "search_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Keine Treffer für „$searchQuery“",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        return
    }

    val sections = remember(callLogs) { groupCallLogsByDate(callLogs) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        if (favorites.isNotEmpty()) {
            item(key = "favorites") {
                FavoritesCarousel(favorites = favorites, onCall = onCall)
            }
        }

        // Material 3 Expressive filled filter chips (Alle, Verpasst, Kontakte)
        item(key = "filter_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CallLogFilter.entries.forEach { filter ->
                    val selected = selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = {
                            Text(
                                text = filter.label,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }
        }

        if (!hasCallLogPermission) {
            item(key = "no_perm") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Anrufliste noch nicht freigegeben",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Erlaube den Zugriff auf die Anrufliste, damit letzte Anrufe hier wie gewohnt erscheinen.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onRequestPermissions) {
                            Text("Berechtigungen erteilen")
                        }
                    }
                }
            }
            return@LazyColumn
        }

        if (sections.isEmpty()) {
            item(key = "empty_logs") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Keine Anrufe vorhanden",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@LazyColumn
        }

        // Date-grouped Material 3 Expressive Call Log Cards (Heute / Gestern / Älter)
        sections.forEach { section ->
            item(key = "hdr_${section.title}") {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp)
                )
            }

            itemsIndexed(section.items, key = { _, entry -> entry.id }) { idx, entry ->
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                    CallLogExpressiveCard(
                        entry = entry,
                        shape = groupedCardShape(idx, section.items.size),
                        isExpanded = expandedEntryId == entry.id,
                        onToggleExpand = {
                            expandedEntryId = if (expandedEntryId == entry.id) null else entry.id
                        },
                        onCall = { if (entry.number.isNotBlank()) onCall(entry.number) },
                        onOpenInDialpad = { if (entry.number.isNotBlank()) onOpenInDialpad(entry.number) },
                        onDelete = { onDeleteEntry(entry.id) },
                        onBlock = { onBlockNumber(entry.number) }.takeIf { canBlockNumbers && entry.number.isNotBlank() }
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoritesCarousel(
    favorites: List<FavoriteContact>,
    onCall: (String) -> Unit
) {
    var numberChoice by remember { mutableStateOf<FavoriteContact?>(null) }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        items(favorites, key = { it.id }) { favorite ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(88.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClickLabel = "Anrufen") {
                        favorite.directNumber?.let(onCall) ?: run { numberChoice = favorite }
                    }
                    .padding(horizontal = 4.dp, vertical = 8.dp)
            ) {
                ContactAvatar(name = favorite.name, photoUri = favorite.photoUri, size = 64.dp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = favorite.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    numberChoice?.let { favorite ->
        AlertDialog(
            onDismissRequest = { numberChoice = null },
            title = { Text(favorite.name) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    favorite.numbers.forEach { entry ->
                        TextButton(
                            onClick = {
                                numberChoice = null
                                onCall(entry.number)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${entry.label} • ${entry.number}")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { numberChoice = null }) { Text("Abbrechen") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CallLogExpressiveCard(
    entry: CallLogEntry,
    shape: RoundedCornerShape,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCall: () -> Unit,
    onOpenInDialpad: () -> Unit,
    onDelete: () -> Unit,
    onBlock: (() -> Unit)?
) {
    val typeIcon = when (entry.type) {
        CallLog.Calls.INCOMING_TYPE -> Icons.Rounded.CallReceived
        CallLog.Calls.OUTGOING_TYPE -> Icons.Rounded.CallMade
        else -> Icons.Rounded.CallMissed
    }
    val typeTint = when (entry.type) {
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onToggleExpand,
        shape = shape,
        color = if (isExpanded) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ContactAvatar(
                    name = entry.displayTitle,
                    photoUri = entry.photoUri,
                    size = 44.dp
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.displayTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (entry.isMissed) FontWeight.SemiBold else FontWeight.Normal,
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
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = formatCallSubtitle(entry),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onCall) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Anrufen",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(onClick = onCall) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Anrufen")
                        }
                        TextButton(onClick = onOpenInDialpad) {
                            Icon(Icons.Rounded.Dialpad, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Nummer")
                        }
                        TextButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Löschen")
                        }
                        if (onBlock != null) {
                            TextButton(onClick = onBlock) {
                                Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Blockieren")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun groupCallLogsByDate(entries: List<CallLogEntry>): List<CallLogSection> {
    if (entries.isEmpty()) return emptyList()
    val todayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val startOfToday = todayCal.timeInMillis
    val startOfYesterday = startOfToday - 24L * 60L * 60L * 1000L

    val today = mutableListOf<CallLogEntry>()
    val yesterday = mutableListOf<CallLogEntry>()
    val older = mutableListOf<CallLogEntry>()

    for (entry in entries) {
        when {
            entry.dateMillis >= startOfToday -> today.add(entry)
            entry.dateMillis >= startOfYesterday -> yesterday.add(entry)
            else -> older.add(entry)
        }
    }

    return buildList {
        if (today.isNotEmpty()) add(CallLogSection("Heute", today))
        if (yesterday.isNotEmpty()) add(CallLogSection("Gestern", yesterday))
        if (older.isNotEmpty()) add(CallLogSection("Älter", older))
    }
}

private fun formatCallSubtitle(entry: CallLogEntry): String {
    val timeFmt = SimpleDateFormat("HH:mm", Locale.GERMANY)
    val dateFmt = SimpleDateFormat("dd.MM., HH:mm", Locale.GERMANY)
    val todayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val whenStr = if (entry.dateMillis >= todayCal.timeInMillis) {
        timeFmt.format(Date(entry.dateMillis))
    } else {
        dateFmt.format(Date(entry.dateMillis))
    }
    return buildString {
        append(whenStr)
        if (entry.durationSeconds > 0L) {
            val m = entry.durationSeconds / 60L
            val s = entry.durationSeconds % 60L
            append(" • ")
            append(if (m > 0L) "${m} Min. ${s} Sek." else "${s} Sek.")
        }
    }
}
