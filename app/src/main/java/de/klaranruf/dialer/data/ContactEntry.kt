package de.klaranruf.dialer.data

data class ContactEntry(
    val id: Long,
    val name: String,
    val number: String,
    val normalizedNumber: String,
    val label: String,
    val isStarred: Boolean,
    val photoUri: String?
)
