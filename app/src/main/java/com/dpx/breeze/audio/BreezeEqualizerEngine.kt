package com.dpx.breeze.audio

import android.content.Context
import com.dpx.breeze.data.upgradeEqualizerSettings
import androidx.compose.runtime.Immutable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.exp
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

@Immutable
data class EqualizerUiState(
    val enabled: Boolean = false,
    val lab: SoundLabSettings = SoundLabSettings(),
    val headset: HeadsetProfile = HeadsetProfile.NEUTRAL,
    val preferDevice: Boolean = true,
    val selectedPreset: String = "Flat",
    val bandGainsDb: List<Float> = List(toneFrequencies.size) { 0f },
    val effectiveGainsDb: List<Float> = bandGainsDb,
    val preampDb: Float = 0f,
    val antiClippingEnabled: Boolean = true,
    val headroomCutDb: Float = 0f,
    val breezeBass: Float = 0f,
    val breezeBassMode: String = "natural",
    val breezeBassFreqHz: Float = 65f,
    val breezeClarity: Float = 0f,
    val breezeClarityMode: String = "natural",
    val loudnessGainDb: Float = 0f
)

@Singleton
class BreezeEqualizerEngine @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("breeze_equalizer_v1", Context.MODE_PRIVATE).also { storage ->
        val saved = storage.all
        val edits = storage.edit()
        upgradeEqualizerSettings(saved.keys, saved["selected_preset"] as? String) { old, key, preset ->
            when (val value = preset ?: saved[old]) {
                is Float -> edits.putFloat(key, value)
                is String -> edits.putString(key, value)
            }
            if (old != key) edits.remove(old)
        }
        edits.apply()
    }
    private val mutableState = MutableStateFlow(load().tuned())
    val state = mutableState.asStateFlow()

    // Lab state is intentionally excluded from saved EQ preferences.
    private val mutableLab = MutableStateFlow(SoundLabSettings())
    val lab = mutableLab.asStateFlow()
    fun setLab(value: SoundLabSettings) { mutableLab.value = value }
    internal val labSampleRate = MutableStateFlow(0)

    private val session = MutableStateFlow(0)
    private val activeBands = MutableStateFlow(-1)
    val deviceBands = activeBands.asStateFlow()
    private val processing = MutableStateFlow(state.value)
    internal val audioState = processing.asStateFlow()

    fun attachAudioSession(id: Int) { session.value = id }
    fun setPreferDevice(value: Boolean) {
        mutableState.value = state.value.copy(preferDevice = value)
    }

    fun setHeadset(profile: HeadsetProfile) {
        mutableState.value = state.value.copy(enabled = true, headset = profile).tuned()
    }

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val revision = MutableStateFlow(0L)
            val device = SessionEqualizer { revision.value++ }
            val flat = List(toneFrequencies.size) { 0f }
            combine(state, session, revision, lab) { settings, id, _, test ->
                (if (test.enabled) settings.copy(enabled = false, lab = test) else settings) to id
            }
                .collect { (settings, id) ->
                    val bands = device.configure(id, settings)
                    // Keep output gain in PCM, but only one engine shapes the spectrum.
                    processing.value = if (bands > 0) settings.copy(
                        effectiveGainsDb = flat,
                        headroomCutDb = if (settings.antiClippingEnabled)
                            settings.effectiveGainsDb.maxOrNull()?.coerceAtLeast(0f) ?: 0f else 0f
                    ) else settings
                    activeBands.value = if (id <= 0) -1 else bands
                }
        }

        // Persist one coherent snapshot, even when two controls move in quick succession.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            state.collectLatest { settings ->
                delay(140L)
                synchronized(this@BreezeEqualizerEngine) {
                    if (settings == state.value) persist(settings)
                }
            }
        }
    }

    companion object {
        // Octave centers from 31 Hz to 16 kHz.
        val PRESET_CURVES = linkedMapOf(
            "Flat" to List(10) { 0f },
            "Balanced" to listOf(3.1f, 3.2f, 2f, -0.7f, -1f, 0f, 1.2f, 1.6f, 1.3f, 2f),
            "Warm" to listOf(3.2f, 3.8f, 3.1f, 1.3f, 0.4f, 0f, -0.5f, -1.3f, -1.8f, -1f),
            "Vocal Booster" to listOf(-3f, -2.5f, -1.4f, -1.6f, 0.5f, 2.8f, 3.8f, 2.1f, 0f, 0.8f),
            "Bass Booster" to listOf(5.4f, 6.2f, 4.6f, 0.8f, -1.5f, -0.5f, 0f, 0.8f, 1f, 0.5f),
            "Breeze Audiophile" to listOf(3.8f, 3.4f, 1.8f, -1.2f, -0.8f, 0.2f, 1.4f, 2f, 1.6f, 3.1f),
            "Breeze Clarity" to listOf(-1f, 0f, -0.5f, -2f, -1.2f, 0.9f, 2.6f, 3.4f, 2.6f, 3.8f),
            "Breeze Bass Extreme" to listOf(8f, 8.5f, 5.4f, -0.6f, -2f, -0.6f, 0.7f, 1.2f, 0.5f, 1f),
            "Breeze Cinematic" to listOf(6f, 5.2f, 2.5f, -1f, -1.5f, 0.6f, 2.5f, 1.6f, 2.1f, 3.4f),
            "Breeze Dynamic" to listOf(4.8f, 4.2f, 2.4f, -1.8f, -1.1f, 0.8f, 2f, 2.8f, 1.4f, 2.6f),
            "Rock" to listOf(2f, 4f, 3f, -0.8f, -1.6f, 0.6f, 3.2f, 2.4f, 1f, 2f),
            "Pop" to listOf(2.3f, 3.2f, 1.6f, -1.2f, 0f, 1.8f, 2.8f, 1.4f, 2.1f, 1.2f),
            "Classical" to listOf(2.4f, 1.8f, 0.8f, 0f, -0.8f, 0f, 0.7f, 1.1f, 1.9f, 2.6f),
            "Jazz" to listOf(2f, 2.8f, 2f, 0f, -1f, 0.4f, 1.6f, 1.1f, 2f, 1.6f),
            "Heavy Metal" to listOf(4f, 3.6f, 1.4f, -1.6f, -2.3f, 0f, 2.6f, 1.8f, 0.4f, 2.1f),
            "Electronic" to listOf(5.5f, 5f, 2.4f, -1.8f, -0.9f, 0f, 0.6f, 1.4f, 3f, 2f)
        )
        val BASS_FREQ_OPTIONS = listOf(50f, 65f, 80f, 100f)
        private val bassModes = setOf("natural", "pure", "subwoofer")
        private val clarityModes = setOf("natural", "ozone", "xhifi")
        private val clarityProfiles = mapOf(
            "natural" to listOf(0f, 0f, 0f, -0.08f, -0.05f, 0.04f, 0.18f, 0.24f, 0.12f, 0.2f),
            "ozone" to listOf(0f, 0f, 0f, -0.1f, -0.06f, 0.12f, 0.32f, 0.18f, 0.05f, 0.12f),
            "xhifi" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0.05f, 0.12f, 0.23f, 0.38f)
        )
    }

    private fun Float.tenth() = (this * 10f).roundToInt() / 10f

    private fun EqualizerUiState.tuned(): EqualizerUiState {
        val clarity = clarityProfiles.getValue(breezeClarityMode)
        val gains = toneFrequencies.mapIndexed { index, hz ->
            val ratio = hz / breezeBassFreqHz
            val bassShape = when (breezeBassMode) {
                "pure" -> 0.92f * exp(-0.65f * log2(ratio).pow(2))
                "subwoofer" -> 1.05f / (1f + (ratio / 1.25f).pow(3))
                else -> 0.82f / (1f + (ratio / 2.1f).pow(2))
            }
            val bass = bassShape - if (index == 3) 0.09f else 0f
            (bandGainsDb[index] + headset.curve[index] + bass * breezeBass + clarity[index] * breezeClarity * 1.8f)
                .coerceIn(-15f, 15f).tenth()
        }
        // Adjacent octave bands overlap. Reserve space for boosts before peak limiting.
        val cut = if (antiClippingEnabled) gains.indices.maxOf { i ->
            val adjacent = (gains.getOrNull(i - 1) ?: 0f) + (gains.getOrNull(i + 1) ?: 0f)
            (gains[i] + 0.2f * adjacent).coerceAtLeast(0f)
        } else 0f
        // Leave up to 4 dB of transient boost to the stereo limiter. A full
        // worst-case cut otherwise turns every ordinary boost into a volume drop.
        val reserve = cut - minOf(cut * 0.58f, 4f)
        return copy(effectiveGainsDb = gains, headroomCutDb = reserve.tenth())
    }

    fun setEnabled(enabled: Boolean) {
        mutableState.value = state.value.copy(enabled = enabled)
    }

    fun applyPreset(presetName: String) {
        val gains = PRESET_CURVES[presetName] ?: return
        mutableState.value = state.value.copy(enabled = true, selectedPreset = presetName, bandGainsDb = gains).tuned()
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        val current = state.value
        if (bandIndex !in current.bandGainsDb.indices || !gainDb.isFinite()) return
        val value = gainDb.coerceIn(-15f, 15f).tenth()
        if (value == current.bandGainsDb[bandIndex]) return
        val changes = current.bandGainsDb.toMutableList().apply { this[bandIndex] = value }
        mutableState.value = current.copy(selectedPreset = "Custom", bandGainsDb = changes).tuned()
    }

    fun resetAllToFlat() {
        mutableState.value = EqualizerUiState(enabled = state.value.enabled, preferDevice = state.value.preferDevice)
    }

    fun resetBandsOnly() {
        mutableState.value = state.value.copy(selectedPreset = "Flat", bandGainsDb = PRESET_CURVES.getValue("Flat")).tuned()
    }

    fun setBreezeBass(level: Float) {
        if (level.isFinite()) mutableState.value = state.value.copy(breezeBass = level.coerceIn(0f, 10f).tenth()).tuned()
    }

    fun setBreezeBassMode(mode: String) {
        if (mode in bassModes) mutableState.value = state.value.copy(breezeBassMode = mode).tuned()
    }

    fun setBreezeBassFreq(freqHz: Float) {
        if (freqHz in BASS_FREQ_OPTIONS) mutableState.value = state.value.copy(breezeBassFreqHz = freqHz).tuned()
    }

    fun setBreezeClarity(level: Float) {
        if (level.isFinite()) mutableState.value = state.value.copy(breezeClarity = level.coerceIn(0f, 10f).tenth()).tuned()
    }

    fun setBreezeClarityMode(mode: String) {
        if (mode in clarityModes) mutableState.value = state.value.copy(breezeClarityMode = mode).tuned()
    }

    fun setPreampDb(preampDb: Float) {
        if (preampDb.isFinite()) mutableState.value = state.value.copy(preampDb = preampDb.coerceIn(-6f, 6f).tenth())
    }

    fun setLoudnessGainDb(gainDb: Float) {
        if (gainDb.isFinite()) mutableState.value = state.value.copy(loudnessGainDb = gainDb.coerceIn(0f, 12f).tenth())
    }

    fun setAntiClippingEnabled(enabled: Boolean) {
        mutableState.value = state.value.copy(antiClippingEnabled = enabled).tuned()
    }

    internal fun flushForBackup() = persist(state.value)

    @Synchronized
    internal fun restorePreferences(replace: () -> Unit) {
        replace()
        mutableState.value = load().tuned()
    }

    private fun persist(s: EqualizerUiState) {
        val gains = JSONArray()
        s.bandGainsDb.forEach { gains.put(it.toDouble()) }
        prefs.edit()
            .putString("selected_preset", s.selectedPreset)
            .putBoolean("eq_enabled", s.enabled)
            .putBoolean("prefer_device", s.preferDevice)
            .putString("headset_profile", s.headset.name)
            .putString("custom_gains_json", gains.toString())
            .putInt("curve_version", 2)
            .putFloat("preamp_db", s.preampDb)
            .putBoolean("anti_clipping", s.antiClippingEnabled)
            .putFloat("breeze_bass", s.breezeBass)
            .putString("breeze_bass_mode", s.breezeBassMode)
            .putFloat("breeze_bass_freq", s.breezeBassFreqHz)
            .putFloat("breeze_clarity", s.breezeClarity)
            .putString("breeze_clarity_mode", s.breezeClarityMode)
            .putFloat("loudness_db", s.loudnessGainDb)
            .apply()
    }

    private fun load(): EqualizerUiState {
        val preset = prefs.getString("selected_preset", "Balanced") ?: "Balanced"
        fun number(key: String, low: Float, high: Float, fallback: Float = 0f) =
            prefs.getFloat(key, fallback).takeIf { it.isFinite() }?.coerceIn(low, high) ?: fallback
        return EqualizerUiState(
            preferDevice = prefs.getBoolean("prefer_device", true),
            headset = HeadsetProfile.entries.find { it.name == prefs.getString("headset_profile", null) }
                ?: HeadsetProfile.NEUTRAL,
            enabled = prefs.getBoolean("eq_enabled", false),
            selectedPreset = if (preset in PRESET_CURVES) preset else "Custom",
            bandGainsDb = PRESET_CURVES[preset] ?: readCustomCurve(),
            preampDb = number("preamp_db", -6f, 6f),
            antiClippingEnabled = prefs.getBoolean("anti_clipping", true),
            breezeBass = number("breeze_bass", 0f, 10f),
            breezeBassMode = prefs.getString("breeze_bass_mode", null)?.takeIf { it in bassModes } ?: "natural",
            breezeBassFreqHz = number("breeze_bass_freq", 50f, 100f, 65f),
            breezeClarity = number("breeze_clarity", 0f, 10f),
            breezeClarityMode = prefs.getString("breeze_clarity_mode", null)?.takeIf { it in clarityModes } ?: "natural",
            loudnessGainDb = number("loudness_db", 0f, 12f)
        )
    }

    private fun readCustomCurve(): List<Float> {
        val saved = runCatching { JSONArray(prefs.getString("custom_gains_json", "[]") ?: "[]") }.getOrNull()
            ?: return PRESET_CURVES.getValue("Flat")
        if (saved.length() == 0) return PRESET_CURVES.getValue("Flat")
        val values = List(saved.length()) {
            saved.optDouble(it, 0.0).toFloat().takeIf(Float::isFinite)?.coerceIn(-15f, 15f) ?: 0f
        }
        if (prefs.getInt("curve_version", 1) == 2 && values.size == toneFrequencies.size) return values

        // Earlier versions stored gains but not the device's center frequencies.
        val legacy = listOf(60f, 230f, 910f, 4000f, 14000f)
        return toneFrequencies.mapIndexed { i, hz ->
            val position = if (values.size == legacy.size) {
                val high = legacy.indexOfFirst { it >= hz }
                when {
                    high == -1 -> legacy.lastIndex.toFloat()
                    high == 0 -> 0f
                    else -> high - 1 + log2(hz / legacy[high - 1]) / log2(legacy[high] / legacy[high - 1])
                }
            } else i.toFloat() * values.lastIndex / toneFrequencies.lastIndex
            val lower = position.toInt()
            val upper = minOf(lower + 1, values.lastIndex)
            (values[lower] + (values[upper] - values[lower]) * (position - lower)).tenth()
        }
    }
}
