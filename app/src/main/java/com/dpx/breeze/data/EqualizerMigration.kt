package com.dpx.breeze.data

// Version 1 prefixed just the bass and clarity controls with a brand name.
// Accept those settings by their stable suffix and prefer current keys on conflict.
internal fun upgradeEqualizerSettings(
    keys: Set<String>,
    preset: String?,
    update: (oldKey: String, newKey: String, presetName: String?) -> Unit
) {
    for (key in keys) {
        val suffix = key.substringAfter('_', "")
        when (suffix) {
            "bass", "bass_mode", "bass_freq", "clarity", "clarity_mode" -> {
                val current = "breeze_$suffix"
                if (current !in keys) update(key, current, null)
            }
        }
    }
    if (preset != null && !preset.startsWith("Breeze ")) {
        val name = preset.substringAfter(' ', "")
        when (name) {
            "Audiophile", "Clarity", "Bass Extreme", "Cinematic", "Dynamic" ->
                update("selected_preset", "selected_preset", "Breeze $name")
        }
    }
}
