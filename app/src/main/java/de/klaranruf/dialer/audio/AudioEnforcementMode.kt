package de.klaranruf.dialer.audio

enum class AudioEnforcementMode(
    val id: String,
    val title: String,
    val description: String
) {
    SYSTEM_DEFAULT(
        id = "system_default",
        title = "Systemstandard (Normal)",
        description = "Android wählt automatisch – z. B. verbundene Bluetooth-Geräte."
    ),
    FORCE_EARPIECE(
        id = "force_earpiece",
        title = "Immer Ohrmuschel erzwingen",
        description = "Leitet Telefonate automatisch auf die Telefon-Ohrmuschel statt Bluetooth."
    ),
    FORCE_SPEAKER(
        id = "force_speaker",
        title = "Immer Telefonlautsprecher erzwingen",
        description = "Startet Telefonate automatisch direkt über den Telefonlautsprecher statt Bluetooth."
    );

    companion object {
        fun fromId(id: String?): AudioEnforcementMode {
            return entries.firstOrNull { it.id == id } ?: FORCE_EARPIECE
        }
    }
}

enum class IncomingCallGesture(
    val id: String,
    val title: String,
    val description: String
) {
    HORIZONTAL_SWIPE(
        id = "horizontal_swipe",
        title = "Horizontal wischen",
        description = "Standard auf aktuellen Pixel-Geräten: Zum Annehmen nach rechts, zum Ablehnen nach links wischen."
    ),
    SINGLE_TAP(
        id = "single_tap",
        title = "Einmal tippen",
        description = "Zwei große Tasten (Ablehnen / Annehmen) – besonders einfach zu bedienen."
    );

    companion object {
        fun fromId(id: String?): IncomingCallGesture {
            return entries.firstOrNull { it.id == id } ?: HORIZONTAL_SWIPE
        }
    }
}
