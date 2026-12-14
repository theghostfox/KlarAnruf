package de.klaranruf.dialer

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.klaranruf.dialer.audio.AudioPreferences
import de.klaranruf.dialer.data.PhoneRepository
import de.klaranruf.dialer.telecom.CallManager
import de.klaranruf.dialer.ui.components.ActiveCallReturnBanner
import de.klaranruf.dialer.ui.components.DefaultDialerPromptBanner
import de.klaranruf.dialer.ui.components.MissingPermissionsPromptBanner
import de.klaranruf.dialer.ui.screens.ContactsScreen
import de.klaranruf.dialer.ui.screens.DialpadScreen
import de.klaranruf.dialer.ui.screens.RecentsScreen
import de.klaranruf.dialer.ui.screens.SettingsScreen
import de.klaranruf.dialer.ui.theme.KlarAnrufTheme
import de.klaranruf.dialer.ui.viewmodel.MainViewModel

private enum class MainTab(val title: String, val icon: ImageVector) {
    DIALPAD("Tastenfeld", Icons.Rounded.Dialpad),
    RECENTS("Verlauf", Icons.Rounded.History),
    CONTACTS("Kontakte", Icons.Rounded.Contacts),
    SETTINGS("Audio", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AudioPreferences.init(this)
        handleIncomingDialIntent(intent)

        setContent {
            KlarAnrufTheme {
                MainDialerRoot(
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
        handleIncomingDialIntent(intent)
    }

    private fun handleIncomingDialIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == Intent.ACTION_DIAL || action == Intent.ACTION_VIEW) {
            val number = intent.data?.schemeSpecificPart?.trim()
            if (!number.isNullOrBlank()) {
                viewModel.setDialNumber(number)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainDialerRoot(
    viewModel: MainViewModel,
    onPlaceCall: (String) -> Unit,
    onOpenInCall: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableStateOf(MainTab.DIALPAD) }
    var isDefaultDialer by remember { mutableStateOf(checkIsDefaultDialer(context)) }
    var permissionRevision by remember { mutableIntStateOf(0) }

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

    // Refresh role state, call logs and contacts whenever app returns to foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultDialer = checkIsDefaultDialer(context)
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

    val audioSettings by AudioPreferences.settings.collectAsStateWithLifecycle()
    val callUiState by CallManager.uiState.collectAsStateWithLifecycle()
    val dialNumber by viewModel.dialNumber.collectAsStateWithLifecycle()
    val dialpadMatches by viewModel.dialpadMatches.collectAsStateWithLifecycle()
    val callLogs by viewModel.filteredCallLogs.collectAsStateWithLifecycle()
    val callLogFilter by viewModel.callLogFilter.collectAsStateWithLifecycle()
    val contacts by viewModel.filteredContacts.collectAsStateWithLifecycle()
    val contactSearch by viewModel.contactSearchQuery.collectAsStateWithLifecycle()

    val missingPermissionsCount = remember(permissionRevision) {
        requiredPermissions.count { !PhoneRepository.hasPermission(context, it) }
    }
    val hasCallLogPerm = remember(permissionRevision) {
        PhoneRepository.hasPermission(context, Manifest.permission.READ_CALL_LOG)
    }
    val hasContactsPerm = remember(permissionRevision) {
        PhoneRepository.hasPermission(context, Manifest.permission.READ_CONTACTS)
    }

    Scaffold(
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "KlarAnruf",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                )
                callUiState.primaryCall?.let { activeCall ->
                    ActiveCallReturnBanner(
                        callerName = activeCall.displayName,
                        statusLabel = activeCall.stateLabel,
                        onClick = onOpenInCall
                    )
                }
                if (!isDefaultDialer && selectedTab != MainTab.SETTINGS) {
                    DefaultDialerPromptBanner(onRequestRole = ::requestDefaultDialerRole)
                } else if (isDefaultDialer && missingPermissionsCount > 0 && selectedTab != MainTab.SETTINGS) {
                    MissingPermissionsPromptBanner(
                        missingCount = missingPermissionsCount,
                        onRequestPermissions = ::requestMissingPermissions
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                MainTab.DIALPAD -> DialpadScreen(
                    number = dialNumber,
                    matches = dialpadMatches,
                    audioMode = audioSettings.mode,
                    tonesEnabled = audioSettings.dialpadTonesEnabled,
                    onDigit = viewModel::appendDigit,
                    onBackspace = viewModel::backspaceDigit,
                    onClear = viewModel::clearDialNumber,
                    onCall = { number -> onPlaceCall(number) },
                    onSelectContact = { contact -> viewModel.setDialNumber(contact.number) },
                    onCycleAudioMode = { AudioPreferences.cycleMode() }
                )

                MainTab.RECENTS -> RecentsScreen(
                    entries = callLogs,
                    selectedFilter = callLogFilter,
                    hasCallLogPermission = hasCallLogPerm,
                    onSelectFilter = viewModel::setCallLogFilter,
                    onRequestPermissions = ::requestMissingPermissions,
                    onRefresh = viewModel::refreshAll,
                    onCall = { number -> onPlaceCall(number) },
                    onOpenInDialpad = { number ->
                        viewModel.setDialNumber(number)
                        selectedTab = MainTab.DIALPAD
                    },
                    onDeleteEntry = viewModel::deleteCallLogEntry
                )

                MainTab.CONTACTS -> ContactsScreen(
                    contacts = contacts,
                    searchQuery = contactSearch,
                    hasContactsPermission = hasContactsPerm,
                    onSearchQueryChange = viewModel::setContactSearchQuery,
                    onRequestPermissions = ::requestMissingPermissions,
                    onCall = { number -> onPlaceCall(number) }
                )

                MainTab.SETTINGS -> SettingsScreen(
                    settings = audioSettings,
                    isDefaultDialer = isDefaultDialer,
                    missingPermissionsCount = missingPermissionsCount,
                    onRequestDefaultDialer = ::requestDefaultDialerRole,
                    onRequestPermissions = ::requestMissingPermissions,
                    onSelectMode = AudioPreferences::setMode,
                    onToggleBluetoothReconnect = AudioPreferences::setEnforceOnBluetoothReconnect,
                    onToggleAllowManualOverride = AudioPreferences::setAllowManualOverridePerCall,
                    onToggleOverrideWired = AudioPreferences::setOverrideWiredHeadset,
                    onToggleDialpadTones = AudioPreferences::setDialpadTonesEnabled
                )
            }
        }
    }
}

private fun checkIsDefaultDialer(context: android.content.Context): Boolean {
    val roleManager = context.getSystemService(RoleManager::class.java)
    return roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
}
