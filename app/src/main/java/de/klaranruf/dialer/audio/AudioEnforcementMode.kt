package de.klaranruf.dialer.audio

enum class AudioEnforcementMode(
    val id: String,
    val title: String,
    val shortLabel: String,
    val description: String
) {
    SYSTEM_DEFAULT(
        id = "system_default",
        title = "Systemstandard (Normal)",
        shortLabel = "Audio: Normal",
        description = "Android wählt automatisch – z. B. verbundene Bluetooth-Kopfhörer oder Autoradio."
    ),
    FORCE_EARPIECE(
        id = "force_earpiece",
        title = "Immer Ohrmuschel erzwingen",
        shortLabel = "Ohrmuschel erzwungen",
        description = "Umgeht Bluetooth automatisch und leitet alle Telefonate auf die Telefon-Ohrmuschel."
    ),
    FORCE_SPEAKER(
        id = "force_speaker",
        title = "Immer Lautsprecher erzwingen",
        shortLabel = "Lautsprecher erzwungen",
        description = "Umgeht Bluetooth automatisch und startet jedes Telefonat direkt über den Telefonlautsprecher."
    );

    fun next(): AudioEnforcementMode {
        val entriesList = entries
        return entriesList[(ordinal + 1) % entriesList.size]
    }

    companion object {
        fun fromId(id: String?): AudioEnforcementMode {
            return entries.firstOrNull { it.id == id } ?: FORCE_EARPIECE
        }
    }
}
