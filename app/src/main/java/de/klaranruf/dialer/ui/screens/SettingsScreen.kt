package de.klaranruf.dialer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.klaranruf.dialer.audio.AudioEnforcementMode
import de.klaranruf.dialer.audio.AudioSettings
import de.klaranruf.dialer.audio.IncomingCallGesture
import de.klaranruf.dialer.telecom.DiagLog
import de.klaranruf.dialer.telecom.SystemDiagSnapshot
import de.klaranruf.dialer.ui.components.groupedCardShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AudioSettings,
    isDefaultDialer: Boolean,
    missingPermissionsCount: Int,
    diagSnapshot: SystemDiagSnapshot,
    diagEntries: List<String>,
    onBack: () -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSelectMode: (AudioEnforcementMode) -> Unit,
    onSelectIncomingGesture: (IncomingCallGesture) -> Unit,
    onToggleBluetoothReconnect: (Boolean) -> Unit,
    onToggleAllowManualOverride: (Boolean) -> Unit,
    onToggleOverrideWired: (Boolean) -> Unit,
    onToggleShowFavoritesBar: (Boolean) -> Unit,
    onToggleShowContactsTab: (Boolean) -> Unit,
    onToggleDialpadTones: (Boolean) -> Unit,
    onRefreshDiag: () -> Unit,
    onClearDiag: () -> Unit,
    onManageBlockedNumbers: () -> Unit
) {
    val context = LocalContext.current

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
                            "Alle regulären Mobilfunk-Anrufe laufen über Telefon (KlarAnruf); Audio-Erzwingung ist aktiv."
                        } else {
                            "Bitte einmalig „Telefon (KlarAnruf)“ als Standard-Telefon-App auswählen."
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

            // Section 2: Audio Enforcement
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
                subtitle = "Schaltet zurück aufs Telefon, falls sich Bluetooth oder Hörgerät während des Gesprächs verbindet.",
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
                title = "Favoriten-Leiste",
                subtitle = "Zeigt deine Favoriten oben auf der Startseite. Ein Tipp ruft direkt an.",
                checked = settings.showFavoritesBar,
                onCheckedChange = onToggleShowFavoritesBar,
                shape = groupedCardShape(0, 3)
            )
            SettingsSwitchCard(
                title = "Kontakte-Tab in unterer Leiste",
                subtitle = "Zeigt „Kontakte“ zusätzlich direkt in der unteren Navigationsleiste an (sonst im Menü ≡).",
                checked = settings.showContactsBottomTab,
                onCheckedChange = onToggleShowContactsTab,
                shape = groupedCardShape(1, 3)
            )
            SettingsSwitchCard(
                title = "Tastentöne im Wählfeld",
                subtitle = "Spielt beim Tippen auf Ziffern dezente DTMF-Töne ab.",
                checked = settings.dialpadTonesEnabled,
                onCheckedChange = onToggleDialpadTones,
                shape = groupedCardShape(2, 3)
            )

            SettingsSectionLabel("Blockierte Nummern")
            Surface(
                onClick = onManageBlockedNumbers,
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        text = "Sperrliste verwalten",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Gesperrte Nummern ansehen, hinzufügen oder wieder freigeben.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Section 5: Built-in Live Telecom Diagnostics
            SettingsSectionLabel("Diagnose (Telecom & Audio-Routing)")
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "ROLE_DIALER aktiv: ${if (diagSnapshot.roleDialerHeld) "JA" else "NEIN"}\n" +
                            "Telecom Standard-App: ${diagSnapshot.telecomDefaultDialer}\n" +
                            "UI-Modus: ${diagSnapshot.uiModeType}\n" +
                            "Gerät: ${diagSnapshot.deviceModel} (API ${diagSnapshot.androidSdk})",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (diagEntries.isEmpty()) {
                            "(Noch keine Anruf-Ereignisse – starte einen kurzen Testanruf und komm hierher zurück.)"
                        } else {
                            diagEntries.takeLast(14).joinToString("\n")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onRefreshDiag) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Aktualisieren")
                        }
                        TextButton(onClick = onClearDiag) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Leeren")
                        }
                        TextButton(
                            onClick = {
                                val report = DiagLog.formatFullReport(context)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("KlarAnruf Diagnose", report))
                                Toast.makeText(context, "Diagnose in Zwischenablage kopiert", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Kopieren")
                        }
                    }
                }
            }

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
