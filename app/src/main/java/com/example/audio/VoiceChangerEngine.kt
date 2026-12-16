package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class VoicePreset(val label: String, val shortLabel: String, val pitch: Float, val description: String) {
  NORMAL("Original", "Normal", 1.00f, "Natural voice tone"),
  BOY_TO_GIRL("Boy -> Girl", "Boy->Girl", 1.42f, "Higher bright vocal pitch"),
  GIRL_TO_BOY("Girl -> Boy", "Girl->Boy", 0.72f, "Deeper masculine vocal pitch"),
  COMMANDER("Deep Squad", "Deep", 0.62f, "Heavy low-end tactical tone"),
}

data class VoiceStudioState(
  val selectedPreset: VoicePreset = VoicePreset.BOY_TO_GIRL,
  val pitch: Float = VoicePreset.BOY_TO_GIRL.pitch,
  val isLiveActive: Boolean = false,
  val isRecording: Boolean = false,
  val isPlaying: Boolean = false,
  val hasRecording: Boolean = false,
  val recordingDurationMs: Long = 0L,
  val amplitudes: List<Float> = List(24) { 0.08f },
  val lastError: String? = null,
)

/**
 * Shared Voice Changer controller synchronized across VoiceLabScreen and FloatingHudService.
 */
object VoiceStudioController {
  private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var engine: VoiceChangerEngine? = null

  private val _state = MutableStateFlow(VoiceStudioState())
  val state: StateFlow<VoiceStudioState> = _state.asStateFlow()

  private fun getEngine(context: Context): VoiceChangerEngine {
    return engine ?: VoiceChangerEngine(context.applicationContext).also { engine = it }
  }

  fun syncSavedState(context: Context) {
    val eng = getEngine(context)
    _state.update { it.copy(hasRecording = eng.hasSavedRecording()) }
  }

  fun selectPreset(preset: VoicePreset) {
    _state.update { it.copy(selectedPreset = preset, pitch = preset.pitch, lastError = null) }
    engine?.updateLivePitch(preset.pitch)
  }

  fun updatePitch(pitch: Float) {
    val clamped = pitch.coerceIn(0.60f, 1.80f)
    _state.update { it.copy(pitch = clamped, lastError = null) }
    engine?.updateLivePitch(clamped)
  }

  fun toggleLiveVoice(context: Context, onStatus: (String) -> Unit = {}) {
    val eng = getEngine(context)
    if (_state.value.isLiveActive) {
      eng.stopLiveVoice()
      _state.update { it.copy(isLiveActive = false) }
      onStatus("Live voice monitor stopped.")
      return
    }

    if (_state.value.isRecording) {
      eng.stopRecording()
    }
    if (_state.value.isPlaying) {
      eng.stopPlayback()
      _state.update { it.copy(isPlaying = false) }
    }

    _state.update {
      it.copy(
        isLiveActive = true,
        isRecording = false,
        isPlaying = false,
        lastError = null,
        amplitudes = List(24) { 0.08f },
      )
    }

    eng.startLiveVoice(
      scope = controllerScope,
      initialPitch = _state.value.pitch,
      onAmplitude = { amp ->
        _state.update { st -> st.copy(amplitudes = (st.amplitudes + amp).takeLast(24)) }
      },
      onStopped = {
        _state.update { it.copy(isLiveActive = false) }
      },
      onError = { err ->
        _state.update { it.copy(isLiveActive = false, lastError = err) }
        onStatus(err)
      },
    )
    onStatus("Live Voice ON (${_state.value.selectedPreset.shortLabel}) — use headphones to avoid echo.")
  }

  fun toggleRecording(context: Context, onStatus: (String) -> Unit = {}) {
    val eng = getEngine(context)
    if (_state.value.isRecording) {
      eng.stopRecording()
      return
    }
    if (_state.value.isLiveActive) {
      eng.stopLiveVoice()
      _state.update { it.copy(isLiveActive = false) }
    }

    _state.update {
      it.copy(
        isRecording = true,
        isPlaying = false,
        recordingDurationMs = 0L,
        lastError = null,
        amplitudes = List(24) { 0.08f },
      )
    }

    eng.startRecording(
      scope = controllerScope,
      onAmplitude = { amp ->
        _state.update { st -> st.copy(amplitudes = (st.amplitudes + amp).takeLast(24)) }
      },
      onDurationMs = { duration ->
        _state.update { it.copy(recordingDurationMs = duration) }
      },
      onAutoStopped = { saved ->
        _state.update {
          it.copy(
            isRecording = false,
            hasRecording = saved || eng.hasSavedRecording(),
          )
        }
        if (saved) {
          onStatus("Sample saved. Tap Play Voice to hear ${_state.value.selectedPreset.shortLabel}.")
        }
      },
      onError = { err ->
        _state.update { it.copy(isRecording = false, lastError = err) }
        onStatus(err)
      },
    )
  }

  fun togglePlayback(context: Context, onStatus: (String) -> Unit = {}) {
    val eng = getEngine(context)
    if (_state.value.isPlaying) {
      eng.stopPlayback()
      _state.update { it.copy(isPlaying = false) }
      return
    }
    if (_state.value.isLiveActive) {
      eng.stopLiveVoice()
      _state.update { it.copy(isLiveActive = false) }
    }

    eng.playRecording(
      pitch = _state.value.pitch,
      onStarted = {
        _state.update { it.copy(isPlaying = true, lastError = null) }
        onStatus("Playing at ${String.format("%.2f", _state.value.pitch)}x pitch...")
      },
      onCompleted = {
        _state.update { it.copy(isPlaying = false) }
      },
      onError = { err ->
        _state.update { it.copy(isPlaying = false, lastError = err) }
        onStatus(err)
      },
    )
  }

  fun deleteRecording(context: Context, onStatus: (String) -> Unit = {}) {
    val eng = getEngine(context)
    eng.deleteRecording()
    _state.update {
      it.copy(
        isPlaying = false,
        hasRecording = false,
        recordingDurationMs = 0L,
        amplitudes = List(24) { 0.08f },
      )
    }
    onStatus("Voice recording deleted.")
  }

  fun stopAll() {
    engine?.release()
    _state.update { it.copy(isLiveActive = false, isRecording = false, isPlaying = false) }
  }
}

class VoiceChangerEngine(private val context: Context) {

  private val recordSampleRate = 44100
  private val liveSampleRate = 22050

  private var audioRecord: AudioRecord? = null
  private var recordJob: Job? = null

  private var liveRecord: AudioRecord? = null
  private var liveTrack: AudioTrack? = null
  private var liveJob: Job? = null

  @Volatile private var currentPitch: Float = 1.42f

  private var mediaPlayer: MediaPlayer? = null

  private val recordingFile: File
    get() = File(context.filesDir, "voice_studio_sample.wav")

  fun hasSavedRecording(): Boolean = recordingFile.exists() && recordingFile.length() > 44L

  @SuppressLint("MissingPermission")
  fun startLiveVoice(
    scope: CoroutineScope,
    initialPitch: Float,
    onAmplitude: (Float) -> Unit,
    onStopped: () -> Unit,
    onError: (String) -> Unit,
  ) {
    stopLiveVoice()
    stopRecordingInternal()
    stopPlayback()
    currentPitch = initialPitch.coerceIn(0.60f, 1.80f)

    val minRecBuf =
      AudioRecord.getMinBufferSize(
        liveSampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    val minPlayBuf =
      AudioTrack.getMinBufferSize(
        liveSampleRate,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    if (minRecBuf <= 0 || minPlayBuf <= 0) {
      onError("Audio hardware unavailable for live voice DSP.")
      return
    }

    val recBufSize = (minRecBuf * 2).coerceAtLeast(2048)
    val playBufSize = (minPlayBuf * 2).coerceAtLeast(2048)

    val recorder =
      try {
        AudioRecord(
          MediaRecorder.AudioSource.MIC,
          liveSampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          recBufSize,
        )
      } catch (e: Exception) {
        onError("Microphone permission needed: ${e.message ?: "Denied"}")
        return
      }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
      recorder.release()
      onError("Failed to initialize live microphone.")
      return
    }

    val track =
      try {
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(liveSampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(playBufSize)
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build()
      } catch (e: Exception) {
        recorder.release()
        onError("Failed to open live audio output: ${e.message}")
        return
      }

    liveRecord = recorder
    liveTrack = track
    recorder.startRecording()
    track.play()

    liveJob =
      scope.launch(Dispatchers.IO) {
        val chunkSize = 512
        val inSamples = ShortArray(chunkSize)
        val outSamples = ShortArray(chunkSize)

        // Granular dual-tap Hanning OLA pitch shifter state
        val grainSize = 1024
        val ringSize = 4096
        val ringMask = ringSize - 1
        val ringBuffer = FloatArray(ringSize)
        var writeIdx = 0
        var phase = 0.0

        var uiCounter = 0

        try {
          while (isActive && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
            val read = recorder.read(inSamples, 0, chunkSize)
            if (read > 0) {
              val pitch = currentPitch.coerceIn(0.60f, 1.80f)
              val phaseStep = (1.0 - pitch) / grainSize.toDouble()
              var peak = 0

              for (i in 0 until read) {
                val raw = inSamples[i].toInt()
                val absVal = abs(raw)
                if (absVal > peak) peak = absVal

                ringBuffer[writeIdx and ringMask] = raw.toFloat()

                val outVal: Float =
                  if (abs(pitch - 1.0f) < 0.02f) {
                    raw.toFloat()
                  } else {
                    val p1 = phase
                    var p2 = p1 + 0.5
                    if (p2 >= 1.0) p2 -= 1.0

                    val d1 = 2.0 + p1 * grainSize
                    val d2 = 2.0 + p2 * grainSize

                    val s1 = readInterpolated(ringBuffer, ringMask, writeIdx - d1)
                    val s2 = readInterpolated(ringBuffer, ringMask, writeIdx - d2)

                    val w1 = (0.5 * (1.0 - cos(2.0 * PI * p1))).toFloat()
                    val w2 = (0.5 * (1.0 - cos(2.0 * PI * p2))).toFloat()

                    s1 * w1 + s2 * w2
                  }

                outSamples[i] = outVal.roundToInt().coerceIn(-32767, 32767).toShort()
                writeIdx++
                phase += phaseStep
                if (phase >= 1.0) phase -= 1.0
                if (phase < 0.0) phase += 1.0
              }

              track.write(outSamples, 0, read)

              uiCounter++
              if (uiCounter % 2 == 0) {
                val amp = (peak / 24000f).coerceIn(0.05f, 1f)
                withContext(Dispatchers.Main) { onAmplitude(amp) }
              }
            }
          }
        } catch (e: Exception) {
          withContext(Dispatchers.Main) { onError("Live voice stopped: ${e.message}") }
        } finally {
          runCatching {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
            recorder.release()
          }
          runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            track.release()
          }
          if (liveRecord === recorder) liveRecord = null
          if (liveTrack === track) liveTrack = null
          withContext(Dispatchers.Main) { onStopped() }
        }
      }
  }

  private fun readInterpolated(ring: FloatArray, mask: Int, pos: Double): Float {
    val i0 = floor(pos).toInt()
    val frac = (pos - i0).toFloat()
    val v0 = ring[i0 and mask]
    val v1 = ring[(i0 + 1) and mask]
    return v0 + (v1 - v0) * frac
  }

  fun stopLiveVoice() {
    liveJob?.cancel()
    liveJob = null
    liveRecord?.let { rec ->
      runCatching {
        if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
        rec.release()
      }
    }
    liveRecord = null
    liveTrack?.let { tr ->
      runCatching {
        if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) tr.stop()
        tr.release()
      }
    }
    liveTrack = null
  }

  @SuppressLint("MissingPermission")
  fun startRecording(
    scope: CoroutineScope,
    onAmplitude: (Float) -> Unit,
    onDurationMs: (Long) -> Unit,
    onAutoStopped: (Boolean) -> Unit,
    onError: (String) -> Unit,
  ) {
    stopLiveVoice()
    stopPlayback()
    stopRecordingInternal()

    val minBufSize =
      AudioRecord.getMinBufferSize(
        recordSampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    if (minBufSize <= 0) {
      onError("Microphone hardware buffer unavailable on this device.")
      return
    }

    val bufferSize = (minBufSize * 2).coerceAtLeast(4096)
    val recorder =
      try {
        AudioRecord(
          MediaRecorder.AudioSource.MIC,
          recordSampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          bufferSize,
        )
      } catch (e: Exception) {
        onError("Unable to open microphone: ${e.message ?: "Permission denied"}")
        return
      }

    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
      recorder.release()
      onError("Microphone initialization failed.")
      return
    }

    audioRecord = recorder
    recorder.startRecording()

    recordJob =
      scope.launch(Dispatchers.IO) {
        val pcmStream = ByteArrayOutputStream()
        val shortBuffer = ShortArray(bufferSize / 2)
        val byteBuffer = ByteArray(shortBuffer.size * 2)
        val startMs = System.currentTimeMillis()
        val maxDurationMs = 20_000L

        try {
          while (isActive && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
            val readCount = recorder.read(shortBuffer, 0, shortBuffer.size)
            if (readCount > 0) {
              var peak = 0
              val bb = ByteBuffer.wrap(byteBuffer).order(ByteOrder.LITTLE_ENDIAN)
              for (i in 0 until readCount) {
                val sample = shortBuffer[i]
                val absSample = abs(sample.toInt())
                if (absSample > peak) peak = absSample
                bb.putShort(sample)
              }
              pcmStream.write(byteBuffer, 0, readCount * 2)

              val normalizedAmp = (peak / 24000f).coerceIn(0.05f, 1f)
              val elapsed = System.currentTimeMillis() - startMs
              withContext(Dispatchers.Main) {
                onAmplitude(normalizedAmp)
                onDurationMs(elapsed)
              }
              if (elapsed >= maxDurationMs) break
            }
          }
          val pcmBytes = pcmStream.toByteArray()
          val saved =
            if (pcmBytes.isNotEmpty()) {
              writeWavFile(recordingFile, pcmBytes, recordSampleRate, 1, 16)
              true
            } else {
              false
            }
          withContext(Dispatchers.Main) { onAutoStopped(saved) }
        } catch (e: Exception) {
          withContext(Dispatchers.Main) { onError("Recording error: ${e.message}") }
        } finally {
          runCatching {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
              recorder.stop()
            }
            recorder.release()
          }
          if (audioRecord === recorder) audioRecord = null
        }
      }
  }

  fun stopRecording() {
    val recorder = audioRecord
    if (recorder != null) {
      runCatching {
        if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
          recorder.stop()
        }
      }
    }
  }

  private fun stopRecordingInternal() {
    recordJob?.cancel()
    recordJob = null
    audioRecord?.let { rec ->
      runCatching {
        if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
        rec.release()
      }
    }
    audioRecord = null
  }

  fun playRecording(
    pitch: Float,
    onStarted: () -> Unit,
    onCompleted: () -> Unit,
    onError: (String) -> Unit,
  ) {
    if (!hasSavedRecording()) {
      onError("Record your voice first before playing.")
      return
    }
    stopPlayback()
    currentPitch = pitch.coerceIn(0.60f, 1.80f)

    try {
      val player =
        MediaPlayer().apply {
          setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build()
          )
          setDataSource(recordingFile.absolutePath)
          prepare()
          runCatching {
            playbackParams = PlaybackParams().setPitch(currentPitch).setSpeed(1.0f)
          }
          setOnCompletionListener {
            stopPlayback()
            onCompleted()
          }
          setOnErrorListener { _, _, _ ->
            stopPlayback()
            onError("Playback failed on this audio driver.")
            true
          }
          start()
        }
      mediaPlayer = player
      onStarted()
    } catch (e: Exception) {
      stopPlayback()
      onError("Unable to play audio: ${e.message}")
    }
  }

  fun updateLivePitch(pitch: Float) {
    currentPitch = pitch.coerceIn(0.60f, 1.80f)
    val player = mediaPlayer ?: return
    runCatching {
      if (player.isPlaying) {
        player.playbackParams = PlaybackParams().setPitch(currentPitch).setSpeed(1.0f)
      }
    }
  }

  fun stopPlayback() {
    mediaPlayer?.let { player ->
      runCatching {
        if (player.isPlaying) player.stop()
        player.release()
      }
    }
    mediaPlayer = null
  }

  fun deleteRecording() {
    stopPlayback()
    if (recordingFile.exists()) {
      recordingFile.delete()
    }
  }

  fun release() {
    stopLiveVoice()
    stopRecordingInternal()
    stopPlayback()
  }

  private fun writeWavFile(
    outFile: File,
    pcmData: ByteArray,
    sampleRate: Int,
    channels: Int,
    bitsPerSample: Int,
  ) {
    val byteRate = sampleRate * channels * bitsPerSample / 8
    val blockAlign = (channels * bitsPerSample / 8).toShort()
    val dataSize = pcmData.size
    val totalDataLen = dataSize + 36

    val header =
      ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray(Charsets.US_ASCII))
        putInt(totalDataLen)
        put("WAVE".toByteArray(Charsets.US_ASCII))
        put("fmt ".toByteArray(Charsets.US_ASCII))
        putInt(16)
        putShort(1.toShort())
        putShort(channels.toShort())
        putInt(sampleRate)
        putInt(byteRate)
        putShort(blockAlign)
        putShort(bitsPerSample.toShort())
        put("data".toByteArray(Charsets.US_ASCII))
        putInt(dataSize)
      }

    FileOutputStream(outFile).use { fos ->
      fos.write(header.array())
      fos.write(pcmData)
    }
  }
}
