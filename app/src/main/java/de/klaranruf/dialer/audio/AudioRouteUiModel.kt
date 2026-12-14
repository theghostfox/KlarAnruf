package de.klaranruf.dialer.audio

enum class AudioEndpointKind {
    EARPIECE,
    SPEAKER,
    BLUETOOTH,
    WIRED_HEADSET,
    STREAMING,
    UNKNOWN
}

data class AudioEndpointOption(
    val id: String,
    val displayName: String,
    val kind: AudioEndpointKind,
    val isSelected: Boolean,
    val legacyRouteMask: Int = 0
)
