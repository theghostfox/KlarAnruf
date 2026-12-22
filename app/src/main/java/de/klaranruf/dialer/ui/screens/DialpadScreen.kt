package de.klaranruf.dialer.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.klaranruf.dialer.data.ContactEntry
import de.klaranruf.dialer.ui.components.ContactAvatar
import de.klaranruf.dialer.ui.components.groupedCardShape

private data class DialKey(
    val digit: String,
    val letters: String,
    val tone: Int,
    val longPressValue: String? = null
)

private val DialRows = listOf(
    listOf(
        DialKey("1", "∞", ToneGenerator.TONE_DTMF_1),
        DialKey("2", "ABC", ToneGenerator.TONE_DTMF_2),
        DialKey("3", "DEF", ToneGenerator.TONE_DTMF_3)
    ),
    listOf(
        DialKey("4", "GHI", ToneGenerator.TONE_DTMF_4),
        DialKey("5", "JKL", ToneGenerator.TONE_DTMF_5),
        DialKey("6", "MNO", ToneGenerator.TONE_DTMF_6)
    ),
    listOf(
        DialKey("7", "PQRS", ToneGenerator.TONE_DTMF_7),
        DialKey("8", "TUV", ToneGenerator.TONE_DTMF_8),
        DialKey("9", "WXYZ", ToneGenerator.TONE_DTMF_9)
    ),
    listOf(
        DialKey("*", "", ToneGenerator.TONE_DTMF_S),
        DialKey("0", "+", ToneGenerator.TONE_DTMF_0, longPressValue = "+"),
        DialKey("#", "", ToneGenerator.TONE_DTMF_P)
    )
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialpadScreen(
    number: String,
    matches: List<ContactEntry>,
    tonesEnabled: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCallVoicemail: () -> Unit,
    onCall: (String) -> Unit,
    onSelectContact: (ContactEntry) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val baseDensity = LocalDensity.current
    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 65) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { toneGenerator?.release() }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Upper T9 Contact Suggestions area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.BottomCenter
        ) {
            if (matches.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom)
                ) {
                    itemsIndexed(matches, key = { _, c -> "${c.id}_${c.normalizedNumber}" }) { idx, contact ->
                        Surface(
                            onClick = { onSelectContact(contact) },
                            shape = groupedCardShape(idx, matches.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ContactAvatar(
                                    name = contact.name,
                                    photoUri = contact.photoUri,
                                    size = 40.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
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
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pixel Material 3 Expressive Rounded Bottom Sheet Keypad
        // Clamp fontScale on the keypad sheet so large system font sizes never break button alignment
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = baseDensity.density,
                fontScale = baseDensity.fontScale.coerceIn(0.95f, 1.05f)
            )
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Typed Number Display + Backspace
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.width(48.dp))
                        val numberFontSize = when {
                            number.length > 16 -> 22.sp
                            number.length > 12 -> 26.sp
                            else -> 32.sp
                        }
                        Text(
                            text = number,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = numberFontSize,
                            lineHeight = numberFontSize * 1.15f,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    enabled = number.isNotEmpty(),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onBackspace()
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onClear()
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (number.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Rounded.Backspace,
                                    contentDescription = "Löschen",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    // 3x4 Pixel Pill Keypad Grid (clean spacing & crisp centering at any display/font scale)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DialRows.forEach { rowKeys ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowKeys.forEach { key ->
                                    Surface(
                                        shape = RoundedCornerShape(32.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(64.dp)
                                            .clip(RoundedCornerShape(32.dp))
                                            .combinedClickable(
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (tonesEnabled) {
                                                        runCatching { toneGenerator?.startTone(key.tone, 90) }
                                                    }
                                                    onDigit(key.digit)
                                                },
                                                onLongClick = {
                                                    if (key.longPressValue != null) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onDigit(key.longPressValue)
                                                    } else if (key.digit == "1" && number.isEmpty()) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onCallVoicemail()
                                                    }
                                                }
                                            )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(vertical = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = key.digit,
                                                style = TextStyle(
                                                    fontSize = 28.sp,
                                                    lineHeight = 30.sp,
                                                    fontWeight = FontWeight.Normal,
                                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                                ),
                                                maxLines = 1,
                                                softWrap = false,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (key.letters.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(1.dp))
                                                Text(
                                                    text = key.letters,
                                                    style = TextStyle(
                                                        fontSize = 11.sp,
                                                        lineHeight = 13.sp,
                                                        letterSpacing = 1.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                                    ),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Prominent Google Phone Pill Call Button
                    Button(
                        onClick = { if (number.isNotBlank()) onCall(number) },
                        enabled = number.isNotBlank(),
                        shape = RoundedCornerShape(30.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF146C2E),
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        ),
                        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 14.dp),
                        modifier = Modifier.heightIn(min = 58.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "Anrufen",
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Anrufen",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}
