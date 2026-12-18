package com.example.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import com.example.core.model.AudioDspChain
import com.example.core.model.AudioTrackState
import com.example.core.model.ProjectDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class AudioExportOutcome(
    val outputFile: File,
    val mediaStoreUri: Uri?,
    val fileSizeBytes: Long,
    val durationMs: Long
)

object AudioEngine {
    const val SAMPLE_RATE = 44100

    class MicRecorderSession(
        private val outFile: File,
        private val onAmplitude: (Float) -> Unit
    ) {
        private var recorder: AudioRecord? = null
        private var recordJob: Job? = null
        private var totalAudioBytes = 0

        @SuppressLint("MissingPermission")
        fun start(scope: CoroutineScope): Result<Unit> {
            return try {
                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                val rec = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    return Result.failure(IllegalStateException("Microphone hardware failed to initialize."))
                }
                recorder = rec
                outFile.parentFile?.mkdirs()

                recordJob = scope.launch(Dispatchers.IO) {
                    val fos = FileOutputStream(outFile)
                    // Reserve 44 bytes for RIFF/WAV header
                    fos.write(ByteArray(44))
                    val buffer = ShortArray(minBuf / 2)
                    val byteBuf = ByteArray(buffer.size * 2)
                    rec.startRecording()
                    try {
                        while (isActive) {
                            val read = rec.read(buffer, 0, buffer.size)
                            if (read > 0) {
                                var sumSq = 0.0
                                for (i in 0 until read) {
                                    val s = buffer[i]
                                    sumSq += s.toDouble() * s.toDouble()
                                    byteBuf[i * 2] = (s.toInt() and 0xFF).toByte()
                                    byteBuf[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                                }
                                fos.write(byteBuf, 0, read * 2)
                                totalAudioBytes += read * 2
                                val rms = sqrt(sumSq / read) / 32768.0
                                onAmplitude((rms * 2.5).toFloat().coerceIn(0f, 1f))
                            }
                        }
                    } finally {
                        try {
                            rec.stop()
                        } catch (_: Exception) {
                        }
                        rec.release()
                        fos.flush()
                        fos.close()
                        writeWavHeader(outFile, totalAudioBytes, SAMPLE_RATE, 1, 16)
                    }
                }
                Result.success(Unit)
            } catch (e: SecurityException) {
                Result.failure(IllegalStateException("Microphone permission is required to record audio.", e))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        suspend fun stop(): File {
            recordJob?.cancel()
            recordJob?.join()
            recorder = null
            return outFile
        }
    }

    suspend fun extractWaveformPeaks(
        context: Context,
        uriString: String,
        barCount: Int = 72
    ): Pair<Long, List<Float>> = withContext(Dispatchers.IO) {
        val pcm = decodeToMonoPcm(context, uriString)
        if (pcm.isEmpty()) return@withContext 0L to List(barCount) { 0.08f }
        val durationMs = (pcm.size * 1000L) / SAMPLE_RATE
        val step = (pcm.size / barCount).coerceAtLeast(1)
        val peaks = (0 until barCount).map { b ->
            val start = b * step
            val end = min(pcm.size, start + step)
            var peak = 0f
            for (i in start until end) {
                val a = abs(pcm[i].toInt()) / 32768f
                if (a > peak) peak = a
            }
            peak.coerceIn(0.04f, 1f)
        }
        durationMs to peaks
    }

    suspend fun decodeToMonoPcm(context: Context, uriString: String): ShortArray =
        withContext(Dispatchers.IO) {
            if (uriString.isBlank()) return@withContext ShortArray(0)
            val uri = Uri.parse(uriString)
            // Fast path for local WAV files
            val filePath = if (uri.scheme == "file") uri.path else null
            if (filePath != null && filePath.endsWith(".wav", ignoreCase = true)) {
                val wavShorts = readWavFile(File(filePath))
                if (wavShorts != null) return@withContext wavShorts
            }

            val extractor = MediaExtractor()
            try {
                if (filePath != null) {
                    extractor.setDataSource(filePath)
                } else {
                    extractor.setDataSource(context, uri, null)
                }
                var audioTrackIndex = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val f = extractor.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        format = f
                        break
                    }
                }
                if (audioTrackIndex < 0 || format == null) return@withContext ShortArray(0)
                extractor.selectTrack(audioTrackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext ShortArray(0)
                val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

                val codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()

                val pcmBytes = ByteArrayOutputStream()
                val info = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                val maxDecodeBytes = SAMPLE_RATE * channels * 2 * 60 // cap at 60s in memory

                try {
                    while (!sawOutputEos && pcmBytes.size() < maxDecodeBytes) {
                        currentCoroutineContext().ensureActive()
                        if (!sawInputEos) {
                            val inIdx = codec.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)!!
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }

                        val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                        if (outIdx >= 0) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                val chunk = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.get(chunk)
                                pcmBytes.write(chunk)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        }
                    }
                } finally {
                    codec.stop()
                    codec.release()
                }

                val rawBytes = pcmBytes.toByteArray()
                val totalFrames = rawBytes.size / (2 * channels)
                val bb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
                val mono = ShortArray(totalFrames)
                for (f in 0 until totalFrames) {
                    var sum = 0
                    for (c in 0 until channels) {
                        sum += bb.short.toInt()
                    }
                    mono[f] = (sum / channels).toShort()
                }
                if (sampleRate == SAMPLE_RATE) mono else resampleLinear(mono, sampleRate, SAMPLE_RATE)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ShortArray(0)
            } finally {
                runCatching { extractor.release() }
            }
        }

    fun mixProjectToStereoPcm(
        context: Context,
        doc: ProjectDocument,
        decodedTrackPcm: Map<String, ShortArray>
    ): ShortArray {
        val tracks = doc.audioTracks
        if (tracks.isEmpty()) return ShortArray(0)
        val anySolo = tracks.any { it.solo }
        val activeTracks = tracks.filter { t ->
            !t.muted && (!anySolo || t.solo) && (decodedTrackPcm[t.id]?.isNotEmpty() == true)
        }
        if (activeTracks.isEmpty()) return ShortArray(0)

        var maxEndSamples = 0
        val processedTracks = activeTracks.mapNotNull { track ->
            val raw = decodedTrackPcm[track.id] ?: return@mapNotNull null
            val processed = applyTrackDsp(raw, track)
            val offsetSamples = ((track.offsetMs.coerceAtLeast(0L) * SAMPLE_RATE) / 1000L).toInt()
            maxEndSamples = max(maxEndSamples, offsetSamples + processed.size)
            Triple(track, offsetSamples, processed)
        }
        if (maxEndSamples <= 0) return ShortArray(0)

        val mixL = FloatArray(maxEndSamples)
        val mixR = FloatArray(maxEndSamples)
        for ((track, offset, samples) in processedTracks) {
            val pan = track.pan.coerceIn(-1f, 1f)
            val gainL = track.volume * ((1f - pan) * 0.5f + 0.5f).coerceIn(0f, 1f)
            val gainR = track.volume * ((1f + pan) * 0.5f + 0.5f).coerceIn(0f, 1f)
            for (i in samples.indices) {
                val dst = offset + i
                if (dst in 0 until maxEndSamples) {
                    mixL[dst] += samples[i] * gainL
                    mixR[dst] += samples[i] * gainR
                }
            }
        }

        val stereoOut = ShortArray(maxEndSamples * 2)
        val master = doc.masterVolume.coerceIn(0f, 2f)
        for (i in 0 until maxEndSamples) {
            var l = mixL[i] * master
            var r = mixR[i] * master
            if (doc.masterLimiterEnabled) {
                l = tanh(l.toDouble()).toFloat()
                r = tanh(r.toDouble()).toFloat()
            } else {
                l = l.coerceIn(-1f, 1f)
                r = r.coerceIn(-1f, 1f)
            }
            stereoOut[i * 2] = (l * 32767f).roundToInt().toShort()
            stereoOut[i * 2 + 1] = (r * 32767f).roundToInt().toShort()
        }
        return stereoOut
    }

    private fun applyTrackDsp(raw: ShortArray, track: AudioTrackState): FloatArray {
        val startSample = ((track.trimStartMs.coerceAtLeast(0L) * SAMPLE_RATE) / 1000L).toInt().coerceIn(0, raw.size)
        val endSample = if (track.trimEndMs > track.trimStartMs) {
            ((track.trimEndMs * SAMPLE_RATE) / 1000L).toInt().coerceIn(startSample, raw.size)
        } else {
            raw.size
        }
        val sliceLen = (endSample - startSample).coerceAtLeast(0)
        if (sliceLen == 0) return FloatArray(0)

        var buf = FloatArray(sliceLen) { i -> raw[startSample + i] / 32768f }
        val dsp: AudioDspChain = track.dsp

        // Pitch / speed shift via resampling
        if (abs(dsp.pitchSemitones) > 0.1f) {
            val ratio = 2.0.pow(dsp.pitchSemitones / 12.0).toFloat()
            val newLen = (buf.size / ratio).roundToInt().coerceAtLeast(1)
            val pitched = FloatArray(newLen)
            for (i in 0 until newLen) {
                val srcPos = i * ratio
                val i0 = srcPos.toInt().coerceIn(0, buf.size - 1)
                val i1 = (i0 + 1).coerceIn(0, buf.size - 1)
                val frac = srcPos - i0
                pitched[i] = buf[i0] * (1f - frac) + buf[i1] * frac
            }
            buf = pitched
        }

        // Noise gate / reduction + Voice Enhance high-pass presence
        val gateThreshold = dsp.noiseReduction.coerceIn(0f, 1f) * 0.06f
        val voicePresence = if (dsp.voiceEnhance) 3.0f else 0f

        // Simple 3-band EQ (1st-order crossover low < 250Hz, high > 3.5kHz)
        val lowGain = 10f.pow(dsp.eqLowDb / 20f)
        val midGain = 10f.pow((dsp.eqMidDb + voicePresence) / 20f)
        val highGain = 10f.pow((dsp.eqHighDb + voicePresence * 0.5f) / 20f)
        val rcLow = 1f - kotlin.math.exp((-2.0 * PI * 250.0 / SAMPLE_RATE)).toFloat()
        val rcHigh = 1f - kotlin.math.exp((-2.0 * PI * 3500.0 / SAMPLE_RATE)).toFloat()
        var lpState = 0f
        var hpPrev = 0f
        var hpState = 0f

        val thresholdLin = 10f.pow(dsp.compressorThresholdDb / 20f)
        val ratio = dsp.compressorRatio.coerceIn(1f, 10f)

        val delaySamples = ((dsp.delayMs.coerceIn(0, 600) * SAMPLE_RATE) / 1000)
        val delayBuf = if (delaySamples > 0) FloatArray(delaySamples) else null
        var delayIdx = 0

        val fadeInSamples = ((track.fadeInMs.coerceAtLeast(0L) * SAMPLE_RATE) / 1000L).toInt()
        val fadeOutSamples = ((track.fadeOutMs.coerceAtLeast(0L) * SAMPLE_RATE) / 1000L).toInt()

        for (i in buf.indices) {
            var x = buf[i]
            if (gateThreshold > 0f && abs(x) < gateThreshold) {
                x *= 0.2f
            }

            // 3-band split
            lpState += rcLow * (x - lpState)
            val low = lpState
            val highPassIn = x - low
            hpState += rcHigh * (highPassIn - hpState)
            val mid = hpState
            val high = x - low - mid
            x = low * lowGain + mid * midGain + high * highGain

            // Compressor
            if (ratio > 1.05f && abs(x) > thresholdLin) {
                val excess = abs(x) - thresholdLin
                val compressed = thresholdLin + excess / ratio
                x = if (x >= 0f) compressed else -compressed
            }

            // Delay / Reverb comb
            if (delayBuf != null) {
                val delayed = delayBuf[delayIdx]
                val wet = x + delayed * (dsp.delayFeedback.coerceIn(0f, 0.7f) + dsp.reverbMix * 0.4f)
                delayBuf[delayIdx] = wet
                delayIdx = (delayIdx + 1) % delayBuf.size
                x = x * (1f - dsp.reverbMix * 0.35f) + delayed * (0.35f + dsp.reverbMix * 0.45f)
            }

            // Fade in / out
            if (fadeInSamples > 0 && i < fadeInSamples) {
                x *= i.toFloat() / fadeInSamples
            }
            val rem = buf.size - 1 - i
            if (fadeOutSamples > 0 && rem < fadeOutSamples) {
                x *= rem.toFloat() / fadeOutSamples
            }

            if (dsp.limiterEnabled) {
                x = tanh(x.toDouble()).toFloat()
            }
            buf[i] = x
        }

        if (dsp.normalizePeak) {
            var peak = 0f
            for (v in buf) {
                val a = abs(v)
                if (a > peak) peak = a
            }
            if (peak > 0.01f) {
                val scale = 0.94f / peak
                for (i in buf.indices) buf[i] = (buf[i] * scale).coerceIn(-1f, 1f)
            }
        }
        return buf
    }

    class AudioPlaybackController {
        private var audioTrack: AudioTrack? = null
        private var playbackJob: Job? = null

        fun playStereoPcm(
            scope: CoroutineScope,
            stereoPcm: ShortArray,
            onProgress: (Float) -> Unit,
            onFinished: () -> Unit
        ) {
            stop()
            if (stereoPcm.isEmpty()) {
                onFinished()
                return
            }
            playbackJob = scope.launch(Dispatchers.IO) {
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(8192)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack = track
                track.play()
                try {
                    val chunkSamples = 4096
                    var offset = 0
                    while (isActive && offset < stereoPcm.size) {
                        val count = min(chunkSamples, stereoPcm.size - offset)
                        track.write(stereoPcm, offset, count)
                        offset += count
                        onProgress(offset.toFloat() / stereoPcm.size.toFloat())
                    }
                } finally {
                    runCatching {
                        track.stop()
                        track.release()
                    }
                    audioTrack = null
                    onFinished()
                }
            }
        }

        fun stop() {
            playbackJob?.cancel()
            playbackJob = null
            runCatching {
                audioTrack?.stop()
                audioTrack?.release()
            }
            audioTrack = null
        }
    }

    suspend fun exportAudioProject(
        context: Context,
        projectName: String,
        stereoPcm: ShortArray,
        format: String // WAV or M4A
    ): Result<AudioExportOutcome> = withContext(Dispatchers.IO) {
        try {
            if (stereoPcm.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Add or record an audio track before exporting."))
            }
            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = projectName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "StudioAudio" }
            val durationMs = ((stereoPcm.size / 2) * 1000L) / SAMPLE_RATE

            val (outFile, mime) = if (format.equals("M4A", ignoreCase = true)) {
                val m4aFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.m4a")
                encodeStereoPcmToM4a(stereoPcm, m4aFile)
                m4aFile to "audio/mp4"
            } else {
                val wavFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.wav")
                writeStereoWavFile(stereoPcm, wavFile)
                wavFile to "audio/wav"
            }

            val savedUri = MediaStoreHelper.saveFileToMediaStore(
                context = context,
                sourceFile = outFile,
                displayName = outFile.name,
                mimeType = mime,
                collectionType = "AUDIO"
            ).getOrNull()

            Result.success(AudioExportOutcome(outFile, savedUri, outFile.length(), durationMs))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun writeStereoWavFile(stereoPcm: ShortArray, file: File) {
        val dataBytes = stereoPcm.size * 2
        FileOutputStream(file).use { fos ->
            fos.write(ByteArray(44))
            val bb = ByteBuffer.allocate(stereoPcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (s in stereoPcm) bb.putShort(s)
            fos.write(bb.array())
        }
        writeWavHeader(file, dataBytes, SAMPLE_RATE, 2, 16)
    }

    private fun encodeStereoPcmToM4a(stereoPcm: ShortArray, outFile: File) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerTrack = -1
        var muxerStarted = false
        val info = MediaCodec.BufferInfo()
        val byteData = ByteBuffer.allocate(stereoPcm.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            for (s in stereoPcm) putShort(s)
        }.array()

        var offset = 0
        var inputDone = false
        var outputDone = false
        var presentationUs = 0L

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (offset >= byteData.size) {
                            codec.queueInputBuffer(inIdx, 0, 0, presentationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val chunk = min(inBuf.remaining(), byteData.size - offset)
                            inBuf.put(byteData, offset, chunk)
                            val frames = chunk / 4
                            codec.queueInputBuffer(inIdx, 0, chunk, presentationUs, 0)
                            offset += chunk
                            presentationUs += (frames * 1_000_000L) / SAMPLE_RATE
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    muxerTrack = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        muxer.writeSampleData(muxerTrack, outBuf, info)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop(); codec.release() }
            runCatching { if (muxerStarted) muxer.stop(); muxer.release() }
        }
    }

    private fun writeWavHeader(file: File, totalAudioLen: Int, sampleRate: Int, channels: Int, bitsPerSample: Int) {
        val totalDataLen = totalAudioLen + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16) // PCM chunk size
        header.putShort(1.toShort()) // PCM format
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray())
        header.putInt(totalAudioLen)
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header.array())
        }
    }

    private fun readWavFile(file: File): ShortArray? {
        if (!file.exists() || file.length() <= 44) return null
        return try {
            val bytes = file.readBytes()
            val header = String(bytes, 0, 4)
            if (header != "RIFF") return null
            val bb = ByteBuffer.wrap(bytes, 0, bytes.size).order(ByteOrder.LITTLE_ENDIAN)
            val channels = bb.getShort(22).toInt().coerceAtLeast(1)
            val sampleRate = bb.getInt(24).coerceAtLeast(8000)
            val dataOffset = 44
            val frameCount = (bytes.size - dataOffset) / (2 * channels)
            val out = ShortArray(frameCount)
            bb.position(dataOffset)
            for (i in 0 until frameCount) {
                var sum = 0
                for (c in 0 until channels) sum += bb.short.toInt()
                out[i] = (sum / channels).toShort()
            }
            if (sampleRate == SAMPLE_RATE) out else resampleLinear(out, sampleRate, SAMPLE_RATE)
        } catch (_: Exception) {
            null
        }
    }

    private fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        return ShortArray(outLen) { i ->
            val srcPos = i * ratio
            val i0 = srcPos.toInt().coerceIn(0, input.size - 1)
            val i1 = (i0 + 1).coerceIn(0, input.size - 1)
            val frac = srcPos - i0
            (input[i0] * (1.0 - frac) + input[i1] * frac).roundToInt().toShort()
        }
    }
}
