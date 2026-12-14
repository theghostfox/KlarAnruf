package de.klaranruf.dialer.ui.screens

import android.telecom.Call
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.klaranruf.dialer.audio.AudioEndpointKind
import de.klaranruf.dialer.audio.AudioEndpointOption
import de.klaranruf.dialer.audio.AudioEnforcementMode
import de.klaranruf.dialer.telecom.CallItemUi
import de.klaranruf.dialer.telecom.InCallUiState
import de.klaranruf.dialer.ui.components.InitialsAvatar
import de.klaranruf.dialer.ui.components.endpointIconFor
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InCallScreen(
    uiState: InCallUiState,
    onAnswer: (forceSpeaker: Boolean) -> Unit,
    onHangup: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onSwapCalls: () -> Unit,
    onSelectEndpoint: (AudioEndpointOption) -> Unit,
    onReEnforcePhoneAudio: () -> Unit,
    onSendDtmf: (Char) -> Unit
) {
    val primary = uiState.primaryCall
    var showAudioSheet by remember { mutableStateOf(false) }
    var showInCallKeypad by remember { mutableStateOf(false) }
    var dtmfBuffer by remember { mutableStateOf("") }

    // Live ticking duration timer when call is connected
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(primary?.id, primary?.state, primary?.connectTimeMillis) {
        while (primary != null && primary.state == Call.STATE_ACTIVE && primary.connectTimeMillis > 0L) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0B241E),
            Color(0xFF0E1B18),
            Color(0xFF090E0D)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (primary == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Anruf beendet",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Secondary held call strip (if 2 calls exist)
            uiState.secondaryCall?.let { second ->
                Surface(
                    onClick = onSwapCalls,
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.SwapCalls, contentDescription = null, tint = Color(0xFFA7F3D0))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "${second.displayName} • ${second.stateLabel} (Tippen zum Wechseln)",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Live Audio Status Pill
            AudioRoutingStatusPill(
                activeEndpoint = uiState.activeEndpoint,
                enforcementMode = uiState.enforcementMode,
                isManuallyOverridden = uiState.isManuallyOverridden,
                statusText = uiState.enforcementStatusText,
                onClick = { showAudioSheet = true }
            )

            Spacer(modifier = Modifier.height(28.dp))

            // Caller Info
            InitialsAvatar(name = primary.displayName, size = 86.dp)
            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = primary.displayName,
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (primary.number.isNotBlank() && primary.number != primary.displayName) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = primary.number,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val durationText = if (primary.state == Call.STATE_ACTIVE && primary.connectTimeMillis > 0L) {
                formatCallElapsed(((nowMillis - primary.connectTimeMillis).coerceAtLeast(0L)) / 1000L)
            } else {
                primary.stateLabel
            }
            Text(
                text = durationText,
                color = Color(0xFFA7F3D0),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.weight(1f))

            if (primary.isIncoming) {
                IncomingCallControls(
                    enforcementMode = uiState.enforcementMode,
                    onAnswer = { onAnswer(false) },
                    onAnswerSpeaker = { onAnswer(true) },
                    onDecline = onHangup
                )
            } else if (showInCallKeypad) {
                InCallDtmfPanel(
                    typedDigits = dtmfBuffer,
                    onDigit = { digit ->
                        dtmfBuffer += digit
                        onSendDtmf(digit)
                    },
                    onClose = { showInCallKeypad = false },
                    onHangup = onHangup
                )
            } else {
                OngoingCallControls(
                    primary = primary,
                    uiState = uiState,
                    onToggleMute = onToggleMute,
                    onOpenKeypad = { showInCallKeypad = true },
                    onToggleSpeaker = onToggleSpeaker,
                    onOpenAudioPicker = { showAudioSheet = true },
                    onToggleHold = onToggleHold,
                    onReEnforcePhoneAudio = onReEnforcePhoneAudio,
                    onHangup = onHangup
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        // Audio Endpoint Selection Sheet
        if (showAudioSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAudioSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .navigationBarsPadding()
                ) {
                    Text(
                        text = "Audioausgabe wählen",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Aktuelle Regel: ${uiState.enforcementMode.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    uiState.availableEndpoints.forEach { option ->
                        Surface(
                            onClick = {
                                onSelectEndpoint(option)
                                showAudioSheet = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (option.isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = endpointIconFor(option.kind),
                                    contentDescription = null,
                                    tint = if (option.isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = option.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (option.isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (option.isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Aktiv",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.enforcementMode != AudioEnforcementMode.SYSTEM_DEFAULT && uiState.isManuallyOverridden) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                onReEnforcePhoneAudio()
                                showAudioSheet = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Telefonaudio wieder erzwingen")
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AudioRoutingStatusPill(
    activeEndpoint: AudioEndpointOption?,
    enforcementMode: AudioEnforcementMode,
    isManuallyOverridden: Boolean,
    statusText: String,
    onClick: () -> Unit
) {
    val activeKind = activeEndpoint?.kind ?: AudioEndpointKind.EARPIECE
    val isBluetooth = activeKind == AudioEndpointKind.BLUETOOTH
    val bgColor = when {
        isBluetooth && enforcementMode != AudioEnforcementMode.SYSTEM_DEFAULT && !isManuallyOverridden ->
            Color(0xFF7A4B00).copy(alpha = 0.75f)
        enforcementMode != AudioEnforcementMode.SYSTEM_DEFAULT && !isManuallyOverridden ->
            Color(0xFF0E6B53).copy(alpha = 0.85f)
        else -> Color.White.copy(alpha = 0.14f)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = endpointIconFor(activeKind),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = activeEndpoint?.displayName ?: statusText.ifBlank { enforcementMode.shortLabel },
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (enforcementMode != AudioEnforcementMode.SYSTEM_DEFAULT && !isManuallyOverridden) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Erzwungen",
                    tint = Color(0xFFA7F3D0),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun IncomingCallControls(
    enforcementMode: AudioEnforcementMode,
    onAnswer: () -> Unit,
    onAnswerSpeaker: () -> Unit,
    onDecline: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when (enforcementMode) {
                AudioEnforcementMode.FORCE_EARPIECE -> "Nach Annahme automatisch: Ohrmuschel (kein Bluetooth)"
                AudioEnforcementMode.FORCE_SPEAKER -> "Nach Annahme automatisch: Telefonlautsprecher"
                AudioEnforcementMode.SYSTEM_DEFAULT -> "Audio-Modus: Systemstandard"
            },
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(22.dp))

        if (enforcementMode != AudioEnforcementMode.FORCE_SPEAKER) {
            Surface(
                onClick = onAnswerSpeaker,
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Direkt mit Lautsprecher annehmen",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Spacer(modifier = Modifier.height(26.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledIconButton(
                    onClick = onDecline,
                    modifier = Modifier.size(74.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color(0xFFD93025),
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = "Ablehnen", modifier = Modifier.size(34.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Ablehnen", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledIconButton(
                    onClick = onAnswer,
                    modifier = Modifier.size(74.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color(0xFF188038),
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "Annehmen", modifier = Modifier.size(34.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Annehmen", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun OngoingCallControls(
    primary: CallItemUi,
    uiState: InCallUiState,
    onToggleMute: () -> Unit,
    onOpenKeypad: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onOpenAudioPicker: () -> Unit,
    onToggleHold: () -> Unit,
    onReEnforcePhoneAudio: () -> Unit,
    onHangup: () -> Unit
) {
    val isSpeakerActive = uiState.activeEndpoint?.kind == AudioEndpointKind.SPEAKER
    val isBluetoothActive = uiState.activeEndpoint?.kind == AudioEndpointKind.BLUETOOTH

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (uiState.enforcementStatusText.isNotBlank()) {
            Text(
                text = uiState.enforcementStatusText,
                color = Color.White.copy(alpha = 0.65f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Row 1: Mute, Keypad, Speaker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            CallControlTile(
                icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                label = if (uiState.isMuted) "Stumm aktiv" else "Stumm",
                selected = uiState.isMuted,
                onClick = onToggleMute
            )
            CallControlTile(
                icon = Icons.Rounded.Dialpad,
                label = "Tastenfeld",
                selected = false,
                onClick = onOpenKeypad
            )
            CallControlTile(
                icon = Icons.Rounded.VolumeUp,
                label = "Lautsprecher",
                selected = isSpeakerActive,
                onClick = onToggleSpeaker
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Row 2: Audio Picker, Hold, Force Phone Audio
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            CallControlTile(
                icon = Icons.Rounded.Tune,
                label = "Audio-Quelle",
                selected = isBluetoothActive,
                onClick = onOpenAudioPicker
            )
            CallControlTile(
                icon = if (primary.isHolding) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                label = if (primary.isHolding) "Fortsetzen" else "Halten",
                selected = primary.isHolding,
                enabled = primary.canHold || primary.isHolding,
                onClick = onToggleHold
            )
            CallControlTile(
                icon = Icons.Rounded.Hearing,
                label = "Telefon-Audio",
                selected = !isBluetoothActive && !uiState.isManuallyOverridden &&
                    uiState.enforcementMode != AudioEnforcementMode.SYSTEM_DEFAULT,
                onClick = onReEnforcePhoneAudio
            )
        }

        Spacer(modifier = Modifier.height(34.dp))

        // Hangup button
        FilledIconButton(
            onClick = onHangup,
            modifier = Modifier.size(width = 92.dp, height = 70.dp),
            shape = RoundedCornerShape(36.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Color(0xFFD93025),
                contentColor = Color.White
            )
        ) {
            Icon(Icons.Rounded.CallEnd, contentDescription = "Auflegen", modifier = Modifier.size(34.dp))
        }
    }
}

@Composable
private fun CallControlTile(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> Color.White.copy(alpha = 0.06f)
        selected -> Color.White
        else -> Color.White.copy(alpha = 0.14f)
    }
    val fg = when {
        !enabled -> Color.White.copy(alpha = 0.3f)
        selected -> Color(0xFF0E1B18)
        else -> Color.White
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(96.dp)
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            color = if (enabled) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.4f),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InCallDtmfPanel(
    typedDigits: String,
    onDigit: (Char) -> Unit,
    onClose: () -> Unit,
    onHangup: () -> Unit
) {
    val rows = listOf(
        listOf('1', '2', '3'),
        listOf('4', '5', '6'),
        listOf('7', '8', '9'),
        listOf('*', '0', '#')
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = typedDigits.ifEmpty { "Tastenfeld" },
            color = Color.White,
            fontSize = 22.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(12.dp))

        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { ch ->
                    Surface(
                        onClick = { onDigit(ch) },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.size(62.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = ch.toString(),
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onClose,
                shape = RoundedCornerShape(28.dp),
                color = Color.White.copy(alpha = 0.16f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ausblenden", color = Color.White)
                }
            }
            FilledIconButton(
                onClick = onHangup,
                modifier = Modifier.size(64.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color(0xFFD93025),
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Rounded.CallEnd, contentDescription = "Auflegen", modifier = Modifier.size(30.dp))
            }
        }
    }
}

private fun formatCallElapsed(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
