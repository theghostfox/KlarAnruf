package de.klaranruf.dialer.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.klaranruf.dialer.data.CallLogEntry
import de.klaranruf.dialer.data.ContactEntry
import de.klaranruf.dialer.data.PhoneRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CallLogFilter(val label: String) {
    ALL("Alle"),
    MISSED("Verpasst"),
    INCOMING("Eingehend"),
    OUTGOING("Ausgehend")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _dialNumber = MutableStateFlow("")
    val dialNumber: StateFlow<String> = _dialNumber.asStateFlow()

    private val _callLogs = MutableStateFlow<List<CallLogEntry>>(emptyList())
    val callLogs: StateFlow<List<CallLogEntry>> = _callLogs.asStateFlow()

    private val _contacts = MutableStateFlow<List<ContactEntry>>(emptyList())
    val contacts: StateFlow<List<ContactEntry>> = _contacts.asStateFlow()

    private val _contactSearchQuery = MutableStateFlow("")
    val contactSearchQuery: StateFlow<String> = _contactSearchQuery.asStateFlow()

    private val _callLogFilter = MutableStateFlow(CallLogFilter.ALL)
    val callLogFilter: StateFlow<CallLogFilter> = _callLogFilter.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Instant T9 + number matching for the dialpad
    val dialpadMatches: StateFlow<List<ContactEntry>> = combine(
        _dialNumber,
        _contacts
    ) { query, allContacts ->
        val cleaned = query.filter { it.isDigit() || it == '+' }
        if (cleaned.length < 2) {
            emptyList()
        } else {
            val digitsOnly = cleaned.filter { it.isDigit() }
            allContacts.filter { contact ->
                contact.normalizedNumber.contains(cleaned) ||
                    (digitsOnly.isNotEmpty() && PhoneRepository.toT9Digits(contact.name).contains(digitsOnly))
            }.take(5)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredContacts: StateFlow<List<ContactEntry>> = combine(
        _contactSearchQuery,
        _contacts
    ) { query, allContacts ->
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            allContacts
        } else {
            val lower = trimmed.lowercase()
            val normalizedQuery = PhoneRepository.normalizePhone(trimmed)
            allContacts.filter { c ->
                c.name.lowercase().contains(lower) ||
                    c.number.contains(trimmed, ignoreCase = true) ||
                    (normalizedQuery.isNotEmpty() && c.normalizedNumber.contains(normalizedQuery))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredCallLogs: StateFlow<List<CallLogEntry>> = combine(
        _callLogFilter,
        _callLogs
    ) { filter, logs ->
        when (filter) {
            CallLogFilter.ALL -> logs
            CallLogFilter.MISSED -> logs.filter { it.isMissed }
            CallLogFilter.INCOMING -> logs.filter { it.type == android.provider.CallLog.Calls.INCOMING_TYPE }
            CallLogFilter.OUTGOING -> logs.filter { it.type == android.provider.CallLog.Calls.OUTGOING_TYPE }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun refreshAll() {
        viewModelScope.launch {
            _isLoading.value = true
            val ctx = getApplication<Application>()
            _callLogs.value = PhoneRepository.loadCallLog(ctx)
            _contacts.value = PhoneRepository.loadContacts(ctx)
            _isLoading.value = false
        }
    }

    fun appendDigit(digit: String) {
        if (_dialNumber.value.length < 32) {
            _dialNumber.value += digit
        }
    }

    fun setDialNumber(number: String) {
        _dialNumber.value = number.take(32)
    }

    fun backspaceDigit() {
        if (_dialNumber.value.isNotEmpty()) {
            _dialNumber.value = _dialNumber.value.dropLast(1)
        }
    }

    fun clearDialNumber() {
        _dialNumber.value = ""
    }

    fun setContactSearchQuery(query: String) {
        _contactSearchQuery.value = query
    }

    fun setCallLogFilter(filter: CallLogFilter) {
        _callLogFilter.value = filter
    }

    fun deleteCallLogEntry(entryId: Long) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            if (PhoneRepository.deleteCallLogEntry(ctx, entryId)) {
                _callLogs.value = _callLogs.value.filterNot { it.id == entryId }
            }
        }
    }
}
