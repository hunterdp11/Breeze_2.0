package com.dpx.breeze.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlinx.coroutines.flow.StateFlow

@UnstableApi
internal class BreezeAudioProcessor(
    private val engine: BreezeEqualizerEngine,
    private val vibe: StateFlow<PlaybackVibe>
) : BaseAudioProcessor() {
    private var lab: SoundLabProcessor? = null
    private var effects: VibeFilter? = null
    private var filter: PlaybackToneFilter? = null
    private var previous: EqualizerUiState? = null
    private var loFiFilter: LoFiFilter? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.sampleRate > 0 && inputAudioFormat.channelCount > 0
        ) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun onFlush() {
        loFiFilter = null
        previous = null
        effects = null
        lab = null
        filter = if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT)
            PlaybackToneFilter(inputAudioFormat.sampleRate, inputAudioFormat.channelCount) else null
    }

    override fun onReset() {
        loFiFilter = null
        lab = null
        filter = null
        previous = null
        effects = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val lofi = vibe.value == PlaybackVibe.LOFI
        if (loFiFilter == null && lofi && inputAudioFormat.channelCount == 2) {
            loFiFilter = LoFiFilter(inputAudioFormat.sampleRate)
        }
        val effect = loFiFilter ?: return render(inputBuffer)
        effect.enabled = lofi
        val drain = effect.bypass
        render(effect.process(inputBuffer, finish = drain))
        if (drain) loFiFilter = null
    }

    override fun onQueueEndOfStream() {
        val effect = loFiFilter ?: return
        render(effect.process(null, finish = true))
        loFiFilter = null
    }

    private fun render(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining())
        val dsp = filter
        val settings = engine.audioState.value
        if (dsp == null) output.put(inputBuffer) else {
            if (previous !== settings) {
                if (!settings.lab.enabled || previous?.lab?.enabled != true) dsp.tune(settings.effectiveGainsDb,
                    settings.preampDb + settings.loudnessGainDb - settings.headroomCutDb,
                    settings.enabled)
                previous = settings
            }
            dsp.process(inputBuffer, output)
        }
        output.flip()
        val mode = vibe.value
        if (effects == null && mode == PlaybackVibe.SLOWED) {
            effects = VibeFilter(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        }
        effects?.process(output, mode)
        if (settings.lab.enabled && lab == null) {
            lab = SoundLabProcessor(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        }
        lab?.process(output, settings.lab)
        if (settings.lab.enabled && engine.labSampleRate.value != inputAudioFormat.sampleRate) {
            engine.labSampleRate.value = inputAudioFormat.sampleRate
        }
    }
}
