package de.klaranruf.dialer.data

data class ContactEntry(
    val id: Long,
    val name: String,
    val number: String,
    val normalizedNumber: String,
    val label: String,
    val isStarred: Boolean,
    val photoUri: String?,
    val isDefaultNumber: Boolean = false
)

/** Ein Favorit mit allen Rufnummern; [directNumber] ist gesetzt, wenn ohne Rückfrage gewählt werden kann. */
data class FavoriteContact(
    val id: Long,
    val name: String,
    val photoUri: String?,
    val numbers: List<ContactEntry>
) {
    val directNumber: String?
        get() = (numbers.singleOrNull() ?: numbers.firstOrNull { it.isDefaultNumber })?.number
}

/** [ContactEntry] steht für eine Rufnummer, Favoriten sollen aber je Person nur einmal erscheinen. */
fun List<ContactEntry>.toFavorites(): List<FavoriteContact> =
    filter { it.isStarred }
        .groupBy { it.id }
        .map { (id, entries) -> FavoriteContact(id, entries.first().name, entries.first().photoUri, entries) }
