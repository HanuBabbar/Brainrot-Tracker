package com.rogue.brainrottracker.data.preferences

enum class TrackingMode {
    USAGE_STATS,
    HYBRID,
    ACCESSIBILITY_ONLY;

    companion object {
        fun fromStringOrDefault(value: String?, default: TrackingMode): TrackingMode =
            value?.let { raw ->
                entries.firstOrNull { it.name == raw }
            } ?: default
    }
}
