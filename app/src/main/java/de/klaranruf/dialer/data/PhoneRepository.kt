package de.klaranruf.dialer.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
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
                telecomManager.placeCall(uri, Bundle())
                true
            } else {
                val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(dialIntent)
                false
            }
        } catch (_: Exception) {
            try {
                val fallback = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            } catch (_: Exception) {
                // Ignore if no activity can handle tel:
            }
            false
        }
    }

    suspend fun lookupContactName(context: Context, phoneNumber: String?): String? = withContext(Dispatchers.IO) {
        if (phoneNumber.isNullOrBlank()) return@withContext null
        if (!hasPermission(context, Manifest.permission.READ_CONTACTS)) return@withContext null

        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
        try {
            context.contentResolver.query(lookupUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return@withContext cursor.getString(0)?.takeIf { it.isNotBlank() }
                }
            }
        } catch (_: Exception) {
            // Safely ignore SecurityException or provider errors
        }
        null
    }

    suspend fun loadCallLog(context: Context, limit: Int = 150): List<CallLogEntry> = withContext(Dispatchers.IO) {
        if (!hasPermission(context, Manifest.permission.READ_CALL_LOG)) {
            return@withContext emptyList()
        }

        val entries = mutableListOf<CallLogEntry>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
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
                val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)

                while (cursor.moveToNext() && entries.size < limit) {
                    entries.add(
                        CallLogEntry(
                            id = cursor.getLong(idIdx),
                            number = cursor.getString(numberIdx).orEmpty(),
                            cachedName = cursor.getString(nameIdx),
                            type = cursor.getInt(typeIdx),
                            dateMillis = cursor.getLong(dateIdx),
                            durationSeconds = cursor.getLong(durationIdx)
                        )
                    )
                }
            }
        } catch (_: Exception) {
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
        } catch (_: Exception) {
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
            ContactsContract.CommonDataKinds.Phone.STARRED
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
                            isStarred = cursor.getInt(starredIdx) == 1
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Ignore permission or provider exceptions
        }
        results
    }

    fun normalizePhone(number: String): String {
        return number.filter { it.isDigit() || it == '+' }
    }

    /**
     * Converts text to T9 keypad digits (e.g. "Oma" -> "662") for instant dialpad search.
     */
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
