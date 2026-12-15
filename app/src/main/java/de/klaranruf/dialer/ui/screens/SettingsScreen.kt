package de.klaranruf.dialer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.klaranruf.dialer.audio.AudioEnforcementMode
import de.klaranruf.dialer.audio.AudioSettings
import de.klaranruf.dialer.audio.IncomingCallGesture
import de.klaranruf.dialer.ui.components.groupedCardShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AudioSettings,
    isDefaultDialer: Boolean,
    missingPermissionsCount: Int,
    onBack: () -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSelectMode: (AudioEnforcementMode) -> Unit,
    onSelectIncomingGesture: (IncomingCallGesture) -> Unit,
    onToggleBluetoothReconnect: (Boolean) -> Unit,
    onToggleAllowManualOverride: (Boolean) -> Unit,
    onToggleOverrideWired: (Boolean) -> Unit,
    onToggleShowContactsTab: (Boolean) -> Unit,
    onToggleDialpadTones: (Boolean) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Zurück"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Section 1: Setup Status
            SettingsSectionLabel("Einrichtung")
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = if (isDefaultDialer) {
                    MaterialTheme.colorScheme.surfaceContainerLow
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isDefaultDialer) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (isDefaultDialer) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isDefaultDialer) {
                                "Als Standard-Telefon-App aktiv"
                            } else {
                                "Noch nicht als Standard-Telefon-App aktiv"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isDefaultDialer) {
                            "Alle regulären Mobilfunk-Anrufe laufen über diese App; Audio-Erzwingung ist im Hintergrund aktiv."
                        } else {
                            "Bitte einmalig als Standard-Telefon-App festlegen, damit Audio automatisch aufs Telefon umgeleitet wird."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isDefaultDialer) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onRequestDefaultDialer, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Als Standard-Telefon-App festlegen")
                        }
                    }
                    if (missingPermissionsCount > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                            Text("$missingPermissionsCount fehlende Berechtigung(en) freigeben")
                        }
                    }
                }
            }

            // Section 2: Audio Enforcement (Our core addition!)
            SettingsSectionLabel("Audioausgabe bei Anrufen (Bluetooth-Schutz)")
            AudioEnforcementMode.entries.forEachIndexed { idx, mode ->
                Surface(
                    shape = groupedCardShape(idx, AudioEnforcementMode.entries.size),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.mode == mode,
                            onClick = { onSelectMode(mode) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            SettingsSwitchCard(
                title = "Bluetooth-Neuverbindung abfangen",
                subtitle = "Schaltet zurück aufs Telefon, falls sich Bluetooth während des Gesprächs verbindet.",
                checked = settings.enforceOnBluetoothReconnect,
                onCheckedChange = onToggleBluetoothReconnect,
                shape = groupedCardShape(0, 3)
            )
            SettingsSwitchCard(
                title = "Manuellen Wechsel im Gespräch erlauben",
                subtitle = "Bewusstes Tippen auf Lautsprecher/Bluetooth während des Anrufs bleibt für diesen Anruf aktiv.",
                checked = settings.allowManualOverridePerCall,
                onCheckedChange = onToggleAllowManualOverride,
                shape = groupedCardShape(1, 3)
            )
            SettingsSwitchCard(
                title = "Auch Kabel-Headsets überschreiben",
                subtitle = "Auslassen, damit eingesteckte USB-C-Headsets normal funktionieren.",
                checked = settings.overrideWiredHeadset,
                onCheckedChange = onToggleOverrideWired,
                shape = groupedCardShape(2, 3)
            )

            // Section 3: Pixel Incoming Call Gesture
            SettingsSectionLabel("Geste für eingehende Anrufe")
            IncomingCallGesture.entries.forEachIndexed { idx, gesture ->
                Surface(
                    shape = groupedCardShape(idx, IncomingCallGesture.entries.size),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectIncomingGesture(gesture) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.incomingCallGesture == gesture,
                            onClick = { onSelectIncomingGesture(gesture) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = gesture.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = gesture.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Section 4: Display & Sounds
            SettingsSectionLabel("Darstellung & Töne")
            SettingsSwitchCard(
                title = "Kontakte-Tab in unterer Leiste",
                subtitle = "Zeigt „Kontakte“ zusätzlich direkt in der unteren Navigationsleiste an (sonst im Menü ≡).",
                checked = settings.showContactsBottomTab,
                onCheckedChange = onToggleShowContactsTab,
                shape = groupedCardShape(0, 2)
            )
            SettingsSwitchCard(
                title = "Tastentöne im Wählfeld",
                subtitle = "Spielt beim Tippen auf Ziffern dezente DTMF-Töne ab.",
                checked = settings.dialpadTonesEnabled,
                onCheckedChange = onToggleDialpadTones,
                shape = groupedCardShape(1, 2)
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Hinweis: Notrufe (110 / 112) übergibt Android aus Sicherheitsgründen automatisch an den vorinstallierten System-Dialer.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: RoundedCornerShape
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
