package de.klaranruf.dialer

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.klaranruf.dialer.audio.AudioPreferences
import de.klaranruf.dialer.data.PhoneRepository
import de.klaranruf.dialer.telecom.CallManager
import de.klaranruf.dialer.telecom.DiagLog
import de.klaranruf.dialer.ui.components.ActiveCallReturnBanner
import de.klaranruf.dialer.ui.components.GoogleTopSearchBar
import de.klaranruf.dialer.ui.components.SetupRequiredBanner
import de.klaranruf.dialer.ui.screens.ContactsScreen
import de.klaranruf.dialer.ui.screens.DialpadScreen
import de.klaranruf.dialer.ui.screens.HomeScreen
import de.klaranruf.dialer.ui.screens.SettingsScreen
import de.klaranruf.dialer.ui.theme.KlarAnrufTheme
import de.klaranruf.dialer.ui.viewmodel.MainViewModel
import de.klaranruf.dialer.ui.viewmodel.StartTarget
import kotlinx.coroutines.launch

private enum class ActiveSection {
    HOME,
    CONTACTS,
    KEYPAD,
    SETTINGS
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AudioPreferences.init(this)
        // Nach Drehen/Neuerstellung nicht erneut auswerten, sonst überschreibt der alte Link die Eingabe
        if (savedInstanceState == null) handleStartIntent(intent)

        setContent {
            KlarAnrufTheme {
                PixelPhoneRoot(
                    viewModel = viewModel,
                    onPlaceCall = { number -> PhoneRepository.placeCall(this, number) },
                    onOpenInCall = {
                        startActivity(
                            Intent(this, InCallActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                            }
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleStartIntent(intent)
    }

    private fun handleStartIntent(intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_DIAL && action != Intent.ACTION_VIEW) return
        if (intent.type == CallLog.Calls.CONTENT_TYPE) {
            viewModel.requestStart(StartTarget.CALL_LOG)
            return
        }
        val number = intent.data?.schemeSpecificPart?.trim()
        if (!number.isNullOrBlank()) {
            viewModel.setDialNumber(number)
            viewModel.requestStart(StartTarget.KEYPAD)
        } else if (action == Intent.ACTION_DIAL) {
            viewModel.requestStart(StartTarget.KEYPAD)
        }
    }
}

@Composable
private fun PixelPhoneRoot(
    viewModel: MainViewModel,
    onPlaceCall: (String) -> Unit,
    onOpenInCall: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var activeSection by rememberSaveable { mutableStateOf(ActiveSection.HOME) }
    var numberToBlock by remember { mutableStateOf<String?>(null) }
    var isDefaultDialer by remember { mutableStateOf(checkIsDefaultDialer(context)) }
    var permissionRevision by remember { mutableIntStateOf(0) }
    var diagSnapshot by remember { mutableStateOf(DiagLog.captureSnapshot(context)) }
    var showClearLogDialog by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.WRITE_CALL_LOG)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.ANSWER_PHONE_CALLS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultDialer = checkIsDefaultDialer(context)
        viewModel.refreshAll()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionRevision++
        viewModel.refreshAll()
    }

    fun requestDefaultDialerRole() {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
            !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
        ) {
            roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
        }
    }

    fun requestMissingPermissions() {
        val missing = requiredPermissions.filter { !PhoneRepository.hasPermission(context, it) }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultDialer = checkIsDefaultDialer(context)
                diagSnapshot = DiagLog.captureSnapshot(context)
                permissionRevision++
                viewModel.refreshAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshAll()
    }

    val requestedStart by viewModel.requestedStart.collectAsStateWithLifecycle()
    LaunchedEffect(requestedStart) {
        activeSection = when (requestedStart) {
            StartTarget.KEYPAD -> ActiveSection.KEYPAD
            StartTarget.CALL_LOG -> ActiveSection.HOME
            null -> return@LaunchedEffect
        }
        viewModel.consumeRequestedStart()
    }

    // Wer den Anrufverlauf sieht, hat die verpassten Anrufe gesehen
    LaunchedEffect(activeSection, isDefaultDialer, permissionRevision) {
        if (activeSection == ActiveSection.HOME && isDefaultDialer) {
            PhoneRepository.markMissedCallsSeen(context)
        }
    }

    val audioSettings by AudioPreferences.settings.collectAsStateWithLifecycle()
    val diagEntries by DiagLog.entries.collectAsStateWithLifecycle()
    val callUiState by CallManager.uiState.collectAsStateWithLifecycle()
    val dialNumber by viewModel.dialNumber.collectAsStateWithLifecycle()
    val dialpadMatches by viewModel.dialpadMatches.collectAsStateWithLifecycle()
    val callLogs by viewModel.filteredCallLogs.collectAsStateWithLifecycle()
    val callLogFilter by viewModel.callLogFilter.collectAsStateWithLifecycle()
    val contacts by viewModel.filteredContacts.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val globalSearch by viewModel.globalSearchQuery.collectAsStateWithLifecycle()

    val missingPermissionsCount = remember(permissionRevision) {
        requiredPermissions.count { !PhoneRepository.hasPermission(context, it) }
    }
    val hasCallLogPerm = remember(permissionRevision) {
        PhoneRepository.hasPermission(context, Manifest.permission.READ_CALL_LOG)
    }
    val hasContactsPerm = remember(permissionRevision) {
        PhoneRepository.hasPermission(context, Manifest.permission.READ_CONTACTS)
    }

    // Dedicated full-screen Settings view (exact Google Phone navigation)
    if (activeSection == ActiveSection.SETTINGS) {
        BackHandler { activeSection = ActiveSection.HOME }
        SettingsScreen(
            settings = audioSettings,
            isDefaultDialer = isDefaultDialer,
            missingPermissionsCount = missingPermissionsCount,
            diagSnapshot = diagSnapshot,
            diagEntries = diagEntries,
            onBack = { activeSection = ActiveSection.HOME },
            onRequestDefaultDialer = ::requestDefaultDialerRole,
            onRequestPermissions = ::requestMissingPermissions,
            onSelectMode = AudioPreferences::setMode,
            onSelectIncomingGesture = AudioPreferences::setIncomingCallGesture,
            onToggleBluetoothReconnect = AudioPreferences::setEnforceOnBluetoothReconnect,
            onToggleAllowManualOverride = AudioPreferences::setAllowManualOverridePerCall,
            onToggleOverrideWired = AudioPreferences::setOverrideWiredHeadset,
            onToggleShowFavoritesBar = AudioPreferences::setShowFavoritesBar,
            onToggleShowContactsTab = AudioPreferences::setShowContactsBottomTab,
            onToggleDialpadTones = AudioPreferences::setDialpadTonesEnabled,
            onRefreshDiag = {
                isDefaultDialer = checkIsDefaultDialer(context)
                diagSnapshot = DiagLog.captureSnapshot(context)
            },
            onClearDiag = { DiagLog.clear() },
            onManageBlockedNumbers = {
                runCatching {
                    context.startActivity(
                        context.getSystemService(TelecomManager::class.java).createManageBlockedNumbersIntent()
                    )
                }
            }
        )
        return
    }

    BackHandler(enabled = drawerState.isOpen || activeSection != ActiveSection.HOME) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            activeSection != ActiveSection.HOME -> activeSection = ActiveSection.HOME
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Telefon",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                )
                HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))

                NavigationDrawerItem(
                    label = { Text("Start") },
                    selected = activeSection == ActiveSection.HOME,
                    icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                    onClick = {
                        activeSection = ActiveSection.HOME
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Kontakte") },
                    selected = activeSection == ActiveSection.CONTACTS,
                    icon = { Icon(Icons.Rounded.People, contentDescription = null) },
                    onClick = {
                        activeSection = ActiveSection.CONTACTS
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                NavigationDrawerItem(
                    label = { Text("Einstellungen") },
                    selected = false,
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    onClick = {
                        scope.launch { drawerState.close() }
                        activeSection = ActiveSection.SETTINGS
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                NavigationDrawerItem(
                    label = { Text("Anrufverlauf löschen") },
                    selected = false,
                    icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                    onClick = {
                        scope.launch { drawerState.close() }
                        showClearLogDialog = true
                    },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                Column(modifier = Modifier.statusBarsPadding()) {
                    callUiState.primaryCall?.let { activeCall ->
                        ActiveCallReturnBanner(
                            callerName = activeCall.displayName,
                            statusLabel = activeCall.stateLabel,
                            onClick = onOpenInCall
                        )
                    }

                    // Google Phone Pill Search Bar on Start & Kontakte views
                    if (activeSection == ActiveSection.HOME || activeSection == ActiveSection.CONTACTS) {
                        GoogleTopSearchBar(
                            query = globalSearch,
                            onQueryChange = viewModel::setGlobalSearchQuery,
                            onOpenDrawer = { scope.launch { drawerState.open() } }
                        )
                    }

                    // Shown ONLY during initial setup until role + permissions are granted
                    if (!isDefaultDialer) {
                        SetupRequiredBanner(
                            text = "Einrichtung: Tippen, um als Standard-Telefon-App festzulegen.",
                            isUrgent = true,
                            onClick = ::requestDefaultDialerRole
                        )
                    } else if (missingPermissionsCount > 0) {
                        SetupRequiredBanner(
                            text = "Einrichtung: $missingPermissionsCount Berechtigung(en) freigeben.",
                            isUrgent = false,
                            onClick = ::requestMissingPermissions
                        )
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    NavigationBarItem(
                        selected = activeSection == ActiveSection.HOME,
                        onClick = { activeSection = ActiveSection.HOME },
                        icon = {
                            Icon(
                                imageVector = if (activeSection == ActiveSection.HOME) {
                                    Icons.Rounded.Home
                                } else {
                                    Icons.Outlined.Home
                                },
                                contentDescription = "Start"
                            )
                        },
                        label = { Text("Start") }
                    )

                    if (audioSettings.showContactsBottomTab) {
                        NavigationBarItem(
                            selected = activeSection == ActiveSection.CONTACTS,
                            onClick = { activeSection = ActiveSection.CONTACTS },
                            icon = {
                                Icon(
                                    imageVector = if (activeSection == ActiveSection.CONTACTS) {
                                        Icons.Rounded.People
                                    } else {
                                        Icons.Outlined.People
                                    },
                                    contentDescription = "Kontakte"
                                )
                            },
                            label = { Text("Kontakte") }
                        )
                    }

                    NavigationBarItem(
                        selected = activeSection == ActiveSection.KEYPAD,
                        onClick = { activeSection = ActiveSection.KEYPAD },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Dialpad,
                                contentDescription = "Tastenfeld"
                            )
                        },
                        label = { Text("Tastenfeld") }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (activeSection) {
                    ActiveSection.HOME -> HomeScreen(
                        callLogs = callLogs,
                        favorites = if (audioSettings.showFavoritesBar) favorites else emptyList(),
                        canBlockNumbers = isDefaultDialer,
                        searchContacts = contacts,
                        searchQuery = globalSearch,
                        selectedFilter = callLogFilter,
                        hasCallLogPermission = hasCallLogPerm,
                        onSelectFilter = viewModel::setCallLogFilter,
                        onRequestPermissions = ::requestMissingPermissions,
                        onCall = { number -> onPlaceCall(number) },
                        onOpenInDialpad = { number ->
                            viewModel.setDialNumber(number)
                            activeSection = ActiveSection.KEYPAD
                        },
                        onDeleteEntry = viewModel::deleteCallLogEntry,
                        onBlockNumber = { number -> numberToBlock = number }
                    )

                    ActiveSection.CONTACTS -> ContactsScreen(
                        contacts = contacts,
                        searchQuery = globalSearch,
                        hasContactsPermission = hasContactsPerm,
                        onRequestPermissions = ::requestMissingPermissions,
                        onCall = { number -> onPlaceCall(number) }
                    )

                    ActiveSection.KEYPAD -> DialpadScreen(
                        number = dialNumber,
                        matches = dialpadMatches,
                        tonesEnabled = audioSettings.dialpadTonesEnabled,
                        onDigit = viewModel::appendDigit,
                        onBackspace = viewModel::backspaceDigit,
                        onClear = viewModel::clearDialNumber,
                        onCallVoicemail = {
                            if (!PhoneRepository.callVoicemail(context)) {
                                Toast.makeText(context, "Keine Mailbox-Nummer hinterlegt", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onCall = { number -> onPlaceCall(number) },
                        onSelectContact = { contact -> viewModel.setDialNumber(contact.number) }
                    )

                    ActiveSection.SETTINGS -> Unit
                }
            }
        }
    }

    numberToBlock?.let { number ->
        AlertDialog(
            onDismissRequest = { numberToBlock = null },
            title = { Text("$number blockieren?") },
            text = {
                Text(
                    "Anrufe und SMS von dieser Nummer werden auf dem ganzen Gerät abgewiesen. " +
                        "Aufheben kannst du das unter Einstellungen → Blockierte Nummern."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.blockNumber(number) { success ->
                            val message = if (success) "$number blockiert" else "Blockieren nicht möglich"
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                        numberToBlock = null
                    }
                ) {
                    Text("Blockieren")
                }
            },
            dismissButton = {
                TextButton(onClick = { numberToBlock = null }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    if (showClearLogDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogDialog = false },
            title = { Text("Anrufverlauf löschen?") },
            text = { Text("Dadurch werden alle Einträge aus dem Anrufverlauf auf diesem Gerät gelöscht.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAllCallLogs()
                        showClearLogDialog = false
                    }
                ) {
                    Text("Löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLogDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

private fun checkIsDefaultDialer(context: Context): Boolean {
    val roleManager = context.getSystemService(RoleManager::class.java)
    val roleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
    val telecomPkg = runCatching {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    }.getOrNull()
    return roleHeld && (telecomPkg == null || telecomPkg == context.packageName)
}
