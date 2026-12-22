package de.klaranruf.dialer.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccount
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import de.klaranruf.dialer.telecom.DiagLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PhoneRepository {

    fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun placeCall(context: Context, rawNumber: String): Boolean {
        val cleaned = rawNumber.trim()
        if (cleaned.isEmpty()) return false

        val uri = Uri.fromParts("tel", cleaned, null)
        return try {
            if (hasPermission(context, Manifest.permission.CALL_PHONE)) {
                val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                val defPkg = runCatching { telecomManager.defaultDialerPackage }.getOrNull()
                DiagLog.log(context, "placeCall() -> defaultDialer=$defPkg")
                telecomManager.placeCall(uri, Bundle())
                true
            } else {
                DiagLog.log(context, "placeCall() abgebrochen: CALL_PHONE fehlt -> ACTION_DIAL Fallback")
                val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(dialIntent)
                false
            }
        } catch (e: Exception) {
            DiagLog.log(context, "placeCall() Exception: ${e.javaClass.simpleName}: ${e.message}")
            try {
                val fallback = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            } catch (e: Exception) {
            DiagLog.log(context, "placeCall() Exception: ${e.javaClass.simpleName}: ${e.message}")
                // Ignore if no dialer handles tel:
            }
            false
        }
    }

    /** Ruft die Mailbox an. Liefert false, wenn auf der SIM keine Mailbox-Nummer hinterlegt ist. */
    @SuppressLint("MissingPermission")
    fun callVoicemail(context: Context): Boolean = try {
        val telecomManager = context.getSystemService(TelecomManager::class.java)
        val account = telecomManager.getDefaultOutgoingPhoneAccount(PhoneAccount.SCHEME_TEL)
        val number = if (account != null) {
            telecomManager.getVoiceMailNumber(account)
        } else {
            context.getSystemService(TelephonyManager::class.java).voiceMailNumber
        }
        if (number.isNullOrBlank()) {
            false
        } else {
            telecomManager.placeCall(Uri.fromParts(PhoneAccount.SCHEME_VOICEMAIL, "", null), Bundle())
            true
        }
    } catch (e: Exception) {
        DiagLog.log(context, "callVoicemail() Exception: ${e.javaClass.simpleName}: ${e.message}")
        false
    }

    /** Entfernt die System-Benachrichtigung „Verpasster Anruf“ und markiert die Einträge als gelesen. */
    @SuppressLint("MissingPermission")
    fun markMissedCallsSeen(context: Context) {
        runCatching { context.getSystemService(TelecomManager::class.java).cancelMissedCallsNotification() }
    }

    /** Systemweite Sperrliste; nur die Standard-Telefon-App darf sie ändern. */
    suspend fun blockNumber(context: Context, number: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!BlockedNumberContract.canCurrentUserBlockNumbers(context)) return@withContext false
            val values = ContentValues().apply {
                put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
            }
            context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values) != null
        } catch (e: Exception) {
            DiagLog.log(context, "blockNumber() Exception: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    suspend fun lookupCallerInfo(context: Context, phoneNumber: String?): CallerInfo? = withContext(Dispatchers.IO) {
        if (phoneNumber.isNullOrBlank()) return@withContext null
        if (!hasPermission(context, Manifest.permission.READ_CONTACTS)) return@withContext null

        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        val projection = arrayOf(
            ContactsContract.PhoneLookup.DISPLAY_NAME,
            ContactsContract.PhoneLookup.PHOTO_URI,
            ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI
        )
        try {
            context.contentResolver.query(lookupUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)?.takeIf { it.isNotBlank() }
                    val photo = cursor.getString(1)?.takeIf { it.isNotBlank() }
                        ?: cursor.getString(2)?.takeIf { it.isNotBlank() }
                    return@withContext CallerInfo(displayName = name, photoUri = photo)
                }
            }
        } catch (e: Exception) {
            DiagLog.log(context, "placeCall() Exception: ${e.javaClass.simpleName}: ${e.message}")
            // Safely ignore SecurityException or provider errors
        }
        null
    }

    suspend fun loadCallLog(context: Context, limit: Int = 180): List<CallLogEntry> = withContext(Dispatchers.IO) {
        if (!hasPermission(context, Manifest.permission.READ_CALL_LOG)) {
            return@withContext emptyList()
        }

        val entries = mutableListOf<CallLogEntry>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.CACHED_PHOTO_URI,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numberIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val photoIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_PHOTO_URI)
                val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)

                while (cursor.moveToNext() && entries.size < limit) {
                    entries.add(
                        CallLogEntry(
                            id = cursor.getLong(idIdx),
                            number = cursor.getString(numberIdx).orEmpty(),
                            cachedName = cursor.getString(nameIdx),
                            photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null,
                            type = cursor.getInt(typeIdx),
                            dateMillis = cursor.getLong(dateIdx),
                            durationSeconds = cursor.getLong(durationIdx)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            DiagLog.log(context, "placeCall() Exception: ${e.javaClass.simpleName}: ${e.message}")
            // Return whatever was safely loaded
        }
        entries
    }

    suspend fun deleteCallLogEntry(context: Context, entryId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasPermission(context, Manifest.permission.WRITE_CALL_LOG)) return@withContext false
        try {
            val rows = context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} = ?",
                arrayOf(entryId.toString())
            )
            rows > 0
        } catch (e: Exception) {
            DiagLog.log(context, "placeCall() Exception: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    suspend fun clearAllCallLogs(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!hasPermission(context, Manifest.permission.WRITE_CALL_LOG)) return@withContext false
        try {
            context.contentResolver.delete(CallLog.Calls.CONTENT_URI, null, null)
            true
        } catch (e: Exception) {
            DiagLog.log(context, "placeCall() Exception: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    suspend fun loadContacts(context: Context): List<ContactEntry> = withContext(Dispatchers.IO) {
        if (!hasPermission(context, Manifest.permission.READ_CONTACTS)) {
            return@withContext emptyList()
        }

        val results = mutableListOf<ContactEntry>()
        val seenKeys = HashSet<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)
                val starredIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                val defaultIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY)

                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(idIdx)
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val number = cursor.getString(numIdx)?.trim().orEmpty()
                    if (number.isEmpty()) continue

                    val normalized = normalizePhone(number)
                    val dedupKey = "$contactId|$normalized"
                    if (!seenKeys.add(dedupKey)) continue

                    val type = cursor.getInt(typeIdx)
                    val customLabel = cursor.getString(labelIdx)
                    val label = ContactsContract.CommonDataKinds.Phone
                        .getTypeLabel(context.resources, type, customLabel)
                        .toString()

                    results.add(
                        ContactEntry(
                            id = contactId,
                            name = name.ifEmpty { number },
                            number = number,
                            normalizedNumber = normalized,
                            label = label,
                            isStarred = cursor.getInt(starredIdx) == 1,
                            photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null,
                            isDefaultNumber = cursor.getInt(defaultIdx) == 1
                        )
                    )
                }
            }
        } catch (e: Exception) {
            DiagLog.log(context, "placeCall() Exception: ${e.javaClass.simpleName}: ${e.message}")
            // Ignore permission or provider exceptions
        }
        results
    }

    fun normalizePhone(number: String): String {
        return number.filter { it.isDigit() || it == '+' }
    }

    fun toT9Digits(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            when (ch) {
                'a', 'b', 'c', 'ä' -> sb.append('2')
                'd', 'e', 'f' -> sb.append('3')
                'g', 'h', 'i' -> sb.append('4')
                'j', 'k', 'l' -> sb.append('5')
                'm', 'n', 'o', 'ö' -> sb.append('6')
                'p', 'q', 'r', 's', 'ß' -> sb.append('7')
                't', 'u', 'v', 'ü' -> sb.append('8')
                'w', 'x', 'y', 'z' -> sb.append('9')
                in '0'..'9' -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
