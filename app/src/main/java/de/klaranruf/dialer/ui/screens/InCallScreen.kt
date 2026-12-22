package de.klaranruf.dialer.ui.screens

import android.telecom.Call
import android.telecom.PhoneAccountHandle
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.klaranruf.dialer.audio.AudioEndpointKind
import de.klaranruf.dialer.audio.AudioEndpointOption
import de.klaranruf.dialer.audio.IncomingCallGesture
import de.klaranruf.dialer.telecom.CallItemUi
import de.klaranruf.dialer.telecom.InCallUiState
import de.klaranruf.dialer.telecom.PhoneAccountOption
import de.klaranruf.dialer.ui.components.ContactAvatar
import de.klaranruf.dialer.ui.components.ExpressiveScallopShape
import de.klaranruf.dialer.ui.components.endpointIconFor
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val PixelCallCanvas = Color(0xFF111318)
private val PixelCallSheet = Color(0xFF1D2026)
private val PixelCallTileDefault = Color(0xFF2B2F38)
private val PixelEndCallRed = Color(0xFFD93025)
private val PixelAnswerGreen = Color(0xFF1E8E3E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InCallScreen(
    uiState: InCallUiState,
    incomingGesture: IncomingCallGesture,
    onAnswer: () -> Unit,
    onHangup: () -> Unit,
    onRejectWithMessage: (String) -> Unit,
    onSelectPhoneAccount: (PhoneAccountHandle) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onSwapCalls: () -> Unit,
    onSelectEndpoint: (AudioEndpointOption) -> Unit,
    onSendDtmf: (Char) -> Unit
) {
    val primary = uiState.primaryCall
    var showAudioSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    // An die Anruf-ID gebunden, damit die Auswahl nicht beim nächsten Anrufer offen bleibt
    var showMessageDialog by remember(primary?.id) { mutableStateOf(false) }
    var showInCallKeypad by remember { mutableStateOf(false) }
    var dtmfBuffer by remember { mutableStateOf("") }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(primary?.id, primary?.state, primary?.connectTimeMillis) {
        while (primary != null && primary.state == Call.STATE_ACTIVE && primary.connectTimeMillis > 0L) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PixelCallCanvas)
            .statusBarsPadding()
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
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top area: Call duration / state (Google Phone M3 Expressive puts timer cleanly at top)
            Spacer(modifier = Modifier.height(20.dp))

            val topStatusText = if (primary.state == Call.STATE_ACTIVE && primary.connectTimeMillis > 0L) {
                formatCallElapsed(((nowMillis - primary.connectTimeMillis).coerceAtLeast(0L)) / 1000L)
            } else {
                primary.stateLabel
            }

            Text(
                text = topStatusText,
                color = Color(0xFFC4C6D0),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )

            // Secondary held call banner if a 2nd call exists
            uiState.secondaryCall?.let { second ->
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    onClick = onSwapCalls,
                    shape = RoundedCornerShape(50),
                    color = PixelCallTileDefault,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapCalls,
                            contentDescription = null,
                            tint = Color(0xFFA8C7FA),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${second.displayName} • ${second.stateLabel}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Huge Pixel Caller Name + Number
            Text(
                text = primary.displayName,
                color = Color.White,
                fontSize = 34.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            if (primary.number.isNotBlank() && primary.number != primary.displayName) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = primary.number,
                    color = Color(0xFFC4C6D0),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Normal
                )
            }

            // Center Contact Photo / Avatar (rotating M3 Expressive scallop while ringing!)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (primary.isIncoming) {
                    RotatingExpressiveCallerAvatar(
                        name = primary.displayName,
                        photoUri = primary.photoUri
                    )
                } else {
                    ContactAvatar(
                        name = primary.displayName,
                        photoUri = primary.photoUri,
                        size = 144.dp
                    )
                }
            }

            // Bottom Controls Area
            if (primary.state == Call.STATE_SELECT_PHONE_ACCOUNT) {
                PhoneAccountPicker(
                    options = primary.phoneAccountOptions,
                    onSelect = onSelectPhoneAccount,
                    onCancel = onHangup
                )
            } else if (primary.isIncoming) {
                if (primary.canRespondViaText) {
                    TextButton(onClick = { showMessageDialog = true }) {
                        Icon(Icons.Rounded.Sms, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Mit Nachricht ablehnen", color = Color.White)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 28.dp)
                ) {
                    when (incomingGesture) {
                        IncomingCallGesture.HORIZONTAL_SWIPE -> {
                            PixelHorizontalSwipeAnswerBar(
                                onAnswer = onAnswer,
                                onDecline = onHangup
                            )
                        }
                        IncomingCallGesture.SINGLE_TAP -> {
                            PixelSingleTapAnswerButtons(
                                onAnswer = onAnswer,
                                onDecline = onHangup
                            )
                        }
                    }
                }
            } else {
                // Iconic Google Phone M3 Expressive Bottom Rounded Control Sheet
                Surface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    color = PixelCallSheet,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (showInCallKeypad) {
                            PixelInCallDtmfPanel(
                                typedDigits = dtmfBuffer,
                                onDigit = { digit ->
                                    dtmfBuffer += digit
                                    onSendDtmf(digit)
                                },
                                onClose = { showInCallKeypad = false },
                                onHangup = onHangup
                            )
                        } else {
                            PixelOngoingCallControlRow(
                                uiState = uiState,
                                onOpenKeypad = { showInCallKeypad = true },
                                onToggleMute = onToggleMute,
                                onToggleSpeaker = onToggleSpeaker,
                                onOpenMore = { showMoreSheet = true }
                            )

                            Spacer(modifier = Modifier.height(24.dp))

                            // Prominent wide Material 3 Expressive Red End-Call Pill
                            Button(
                                onClick = onHangup,
                                shape = RoundedCornerShape(36.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PixelEndCallRed,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(vertical = 18.dp),
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .height(68.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CallEnd,
                                    contentDescription = "Auflegen",
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showMessageDialog && primary.isIncoming) {
            AlertDialog(
                onDismissRequest = { showMessageDialog = false },
                title = { Text("Mit Nachricht ablehnen") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        RejectMessages.forEach { message ->
                            TextButton(
                                onClick = {
                                    showMessageDialog = false
                                    onRejectWithMessage(message)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(message)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showMessageDialog = false }) { Text("Abbrechen") }
                }
            )
        }

        // Audio Source Selection Sheet (clean Google Phone style)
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
                        text = "Audio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    uiState.availableEndpoints.forEach { option ->
                        Surface(
                            onClick = {
                                onSelectEndpoint(option)
                                showAudioSheet = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (option.isSelected) {
                                MaterialTheme.colorScheme.secondaryContainer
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
                                        MaterialTheme.colorScheme.onSecondaryContainer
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
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        // More Sheet (Hold / Audio / Swap Calls — matches Google Phone M3E "Mehr" button)
        if (showMoreSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .navigationBarsPadding()
                ) {
                    Text(
                        text = "Mehr",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (primary.canHold || primary.isHolding) {
                        MoreSheetRow(
                            icon = if (primary.isHolding) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            label = if (primary.isHolding) "Anruf fortsetzen" else "Halten",
                            onClick = {
                                onToggleHold()
                                showMoreSheet = false
                            }
                        )
                    }

                    if (uiState.secondaryCall != null) {
                        MoreSheetRow(
                            icon = Icons.Rounded.SwapCalls,
                            label = "Zwischen Anrufen wechseln",
                            onClick = {
                                onSwapCalls()
                                showMoreSheet = false
                            }
                        )
                    }

                    MoreSheetRow(
                        icon = Icons.Rounded.VolumeUp,
                        label = "Audioausgabe wählen",
                        onClick = {
                            showMoreSheet = false
                            showAudioSheet = true
                        }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

private val RejectMessages = listOf(
    "Ich kann gerade nicht sprechen. Worum geht es?",
    "Ich rufe gleich zurück.",
    "Ich melde mich später.",
    "Ich bin gerade unterwegs."
)

@Composable
private fun PhoneAccountPicker(
    options: List<PhoneAccountOption>,
    onSelect: (PhoneAccountHandle) -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (options.isEmpty()) "Keine SIM-Karte verfügbar" else "Mit welcher SIM anrufen?",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium
        )
        options.forEach { option ->
            Button(
                onClick = { onSelect(option.handle) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PixelCallTileDefault,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
            ) {
                Text(option.label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
        }
        Button(
            onClick = onCancel,
            colors = ButtonDefaults.buttonColors(
                containerColor = PixelEndCallRed,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
        ) {
            Text("Abbrechen", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun RotatingExpressiveCallerAvatar(
    name: String,
    photoUri: String?
) {
    val infiniteTransition = rememberInfiniteTransition(label = "scallop_spin")
    val angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scallop_rotation"
    )
    val scallopShape = remember { ExpressiveScallopShape(lobes = 12, amplitudeRatio = 0.055f) }

    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(182.dp)
                .graphicsLayer { rotationZ = angle }
                .clip(scallopShape)
                .background(Color(0xFF28354E))
        )
        ContactAvatar(
            name = name,
            photoUri = photoUri,
            size = 148.dp,
            shape = CircleShape
        )
    }
}

@Composable
private fun PixelHorizontalSwipeAnswerBar(
    onAnswer: () -> Unit,
    onDecline: () -> Unit
) {
    var rawDragPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .clip(RoundedCornerShape(39.dp))
            .background(PixelCallSheet),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val handleSize = 66.dp
        val maxOffsetPx = with(density) { ((maxWidth - handleSize - 12.dp) / 2f).toPx().coerceAtLeast(1f) }
        val thresholdPx = maxOffsetPx * 0.68f

        val animatedOffset by animateFloatAsState(
            targetValue = if (isDragging) rawDragPx else 0f,
            animationSpec = spring(stiffness = 500f),
            label = "swipe_handle_offset"
        )
        val displayOffset = if (isDragging) rawDragPx else animatedOffset

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ablehnen",
                color = Color(0xFFF2B8B5),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Annehmen",
                color = Color(0xFF81C995),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
        }

        val handleColor = when {
            displayOffset > thresholdPx * 0.45f -> PixelAnswerGreen
            displayOffset < -thresholdPx * 0.45f -> PixelEndCallRed
            else -> Color.White
        }
        val iconTint = if (handleColor == Color.White) PixelCallCanvas else Color.White

        Box(
            modifier = Modifier
                .offset { IntOffset(displayOffset.roundToInt(), 0) }
                .size(handleSize)
                .clip(CircleShape)
                .background(handleColor)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        rawDragPx = (rawDragPx + delta).coerceIn(-maxOffsetPx, maxOffsetPx)
                    },
                    onDragStarted = { isDragging = true },
                    onDragStopped = {
                        when {
                            rawDragPx >= thresholdPx -> onAnswer()
                            rawDragPx <= -thresholdPx -> onDecline()
                        }
                        isDragging = false
                        rawDragPx = 0f
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (displayOffset < -thresholdPx * 0.45f) Icons.Rounded.CallEnd else Icons.Rounded.Call,
                contentDescription = "Wischen zum Annehmen oder Ablehnen",
                tint = iconTint,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun PixelSingleTapAnswerButtons(
    onAnswer: () -> Unit,
    onDecline: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Button(
            onClick = onDecline,
            shape = RoundedCornerShape(36.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PixelEndCallRed,
                contentColor = Color.White
            ),
            modifier = Modifier
                .weight(1f)
                .height(72.dp)
        ) {
            Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Ablehnen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        }

        Button(
            onClick = onAnswer,
            shape = RoundedCornerShape(36.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PixelAnswerGreen,
                contentColor = Color.White
            ),
            modifier = Modifier
                .weight(1f)
                .height(72.dp)
        ) {
            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Annehmen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun PixelOngoingCallControlRow(
    uiState: InCallUiState,
    onOpenKeypad: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onOpenMore: () -> Unit
) {
    val isSpeaker = uiState.activeEndpoint?.kind == AudioEndpointKind.SPEAKER
    val baseDensity = LocalDensity.current

    CompositionLocalProvider(
        LocalDensity provides Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale.coerceIn(0.95f, 1.1f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            ExpressiveCallControlButton(
                icon = Icons.Rounded.Dialpad,
                label = "Tastenfeld",
                selected = false,
                onClick = onOpenKeypad
            )
            ExpressiveCallControlButton(
                icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                label = "Stumm",
                selected = uiState.isMuted,
                onClick = onToggleMute
            )
            ExpressiveCallControlButton(
                icon = Icons.Rounded.VolumeUp,
                label = "Lautsprecher",
                selected = isSpeaker,
                onClick = onToggleSpeaker
            )
            ExpressiveCallControlButton(
                icon = Icons.Rounded.MoreVert,
                label = "Mehr",
                selected = false,
                onClick = onOpenMore
            )
        }
    }
}

@Composable
private fun ExpressiveCallControlButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    // Material 3 Expressive shape morph: pill (34dp) when idle -> rounded square (18dp) when active
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 18.dp else 34.dp,
        animationSpec = spring(stiffness = 450f),
        label = "m3e_button_morph"
    )
    val bgColor = if (selected) Color.White else PixelCallTileDefault
    val fgColor = if (selected) PixelCallCanvas else Color.White

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(82.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 74.dp, height = 58.dp)
                .clip(RoundedCornerShape(cornerRadius))
                .background(bgColor)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgColor,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = label,
            color = Color(0xFFE2E2E9),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MoreSheetRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.width(14.dp))
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PixelInCallDtmfPanel(
    typedDigits: String,
    onDigit: (Char) -> Unit,
    onClose: () -> Unit,
    onHangup: () -> Unit
) {
    val baseDensity = LocalDensity.current
    val rows = listOf(
        listOf('1', '2', '3'),
        listOf('4', '5', '6'),
        listOf('7', '8', '9'),
        listOf('*', '0', '#')
    )
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale.coerceIn(0.95f, 1.05f)
        )
    ) {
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
        Spacer(modifier = Modifier.height(10.dp))

        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { ch ->
                    Surface(
                        onClick = { onDigit(ch) },
                        shape = RoundedCornerShape(28.dp),
                        color = PixelCallTileDefault,
                        modifier = Modifier.size(width = 86.dp, height = 52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = ch.toString(),
                                color = Color.White,
                                style = TextStyle(
                                    fontSize = 24.sp,
                                    lineHeight = 26.sp,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onClose,
                shape = RoundedCornerShape(28.dp),
                color = PixelCallTileDefault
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
            Button(
                onClick = onHangup,
                shape = RoundedCornerShape(32.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PixelEndCallRed,
                    contentColor = Color.White
                ),
                modifier = Modifier.height(54.dp)
            ) {
                Icon(Icons.Rounded.CallEnd, contentDescription = "Auflegen", modifier = Modifier.size(28.dp))
            }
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
