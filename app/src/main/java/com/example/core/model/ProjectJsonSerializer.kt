package com.example.core.model

import org.json.JSONArray
import org.json.JSONObject

object ProjectJsonSerializer {

    fun toJson(doc: ProjectDocument): String {
        val root = JSONObject()
        root.put("schemaVersion", doc.schemaVersion)
        root.put("aspectRatio", doc.aspectRatio.label)
        root.put("fps", doc.fps)
        root.put("stabilizationEnabled", doc.stabilizationEnabled)
        root.put("motionTrackingTarget", doc.motionTrackingTarget)
        root.put("photoWidth", doc.photoWidth)
        root.put("photoHeight", doc.photoHeight)
        root.put("photoCropLeft", doc.photoCropLeft.toDouble())
        root.put("photoCropTop", doc.photoCropTop.toDouble())
        root.put("photoCropRight", doc.photoCropRight.toDouble())
        root.put("photoCropBottom", doc.photoCropBottom.toDouble())
        root.put("photoPerspectiveX", doc.photoPerspectiveX.toDouble())
        root.put("photoPerspectiveY", doc.photoPerspectiveY.toDouble())
        root.put("masterVolume", doc.masterVolume.toDouble())
        root.put("masterLimiterEnabled", doc.masterLimiterEnabled)

        root.put("videoTracks", JSONArray().apply {
            doc.videoTracks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("kind", t.kind.name)
                    put("muted", t.muted)
                    put("locked", t.locked)
                })
            }
        })

        root.put("videoClips", JSONArray().apply {
            doc.videoClips.forEach { c -> put(clipToJson(c)) }
        })

        root.put("textOverlays", JSONArray().apply {
            doc.textOverlays.forEach { o -> put(textOverlayToJson(o)) }
        })

        root.put("photoLayers", JSONArray().apply {
            doc.photoLayers.forEach { l -> put(photoLayerToJson(l)) }
        })

        root.put("audioTracks", JSONArray().apply {
            doc.audioTracks.forEach { a -> put(audioTrackToJson(a)) }
        })

        root.put("exportSettings", JSONObject().apply {
            put("resolutionLabel", doc.exportSettings.resolutionLabel)
            put("width", doc.exportSettings.width)
            put("height", doc.exportSettings.height)
            put("fps", doc.exportSettings.fps)
            put("videoBitrateMbps", doc.exportSettings.videoBitrateMbps)
            put("audioBitrateKbps", doc.exportSettings.audioBitrateKbps)
            put("format", doc.exportSettings.format)
            put("photoQuality", doc.exportSettings.photoQuality)
        })

        return root.toString()
    }

    fun fromJson(raw: String): ProjectDocument {
        if (raw.isBlank()) return ProjectDocument()
        return try {
            val root = JSONObject(raw)
            val tracksArr = root.optJSONArray("videoTracks")
            val tracks = if (tracksArr != null && tracksArr.length() > 0) {
                (0 until tracksArr.length()).map { i ->
                    val o = tracksArr.getJSONObject(i)
                    VideoTrack(
                        id = o.optString("id", "v1"),
                        name = o.optString("name", "Video 1"),
                        kind = TrackKind.entries.firstOrNull { it.name == o.optString("kind") } ?: TrackKind.VIDEO,
                        muted = o.optBoolean("muted", false),
                        locked = o.optBoolean("locked", false)
                    )
                }
            } else {
                ProjectDocument().videoTracks
            }

            val clipsArr = root.optJSONArray("videoClips")
            val clips = if (clipsArr != null) {
                (0 until clipsArr.length()).map { i -> jsonToClip(clipsArr.getJSONObject(i)) }
            } else emptyList()

            val textArr = root.optJSONArray("textOverlays")
            val texts = if (textArr != null) {
                (0 until textArr.length()).map { i -> jsonToTextOverlay(textArr.getJSONObject(i)) }
            } else emptyList()

            val layersArr = root.optJSONArray("photoLayers")
            val layers = if (layersArr != null) {
                (0 until layersArr.length()).map { i -> jsonToPhotoLayer(layersArr.getJSONObject(i)) }
            } else emptyList()

            val audioArr = root.optJSONArray("audioTracks")
            val audioTracks = if (audioArr != null) {
                (0 until audioArr.length()).map { i -> jsonToAudioTrack(audioArr.getJSONObject(i)) }
            } else emptyList()

            val expObj = root.optJSONObject("exportSettings")
            val exportSettings = if (expObj != null) {
                ExportSettings(
                    resolutionLabel = expObj.optString("resolutionLabel", "1080p"),
                    width = expObj.optInt("width", 1920),
                    height = expObj.optInt("height", 1080),
                    fps = expObj.optInt("fps", 30),
                    videoBitrateMbps = expObj.optInt("videoBitrateMbps", 12),
                    audioBitrateKbps = expObj.optInt("audioBitrateKbps", 192),
                    format = expObj.optString("format", "MP4"),
                    photoQuality = expObj.optInt("photoQuality", 95)
                )
            } else ExportSettings()

            ProjectDocument(
                schemaVersion = root.optInt("schemaVersion", 1),
                aspectRatio = AspectRatioOption.fromLabel(root.optString("aspectRatio", "16:9")),
                fps = root.optInt("fps", 30),
                videoTracks = tracks,
                videoClips = clips,
                textOverlays = texts,
                stabilizationEnabled = root.optBoolean("stabilizationEnabled", false),
                motionTrackingTarget = root.optString("motionTrackingTarget", ""),
                photoWidth = root.optInt("photoWidth", 1080),
                photoHeight = root.optInt("photoHeight", 1080),
                photoCropLeft = root.optDouble("photoCropLeft", 0.0).toFloat(),
                photoCropTop = root.optDouble("photoCropTop", 0.0).toFloat(),
                photoCropRight = root.optDouble("photoCropRight", 1.0).toFloat(),
                photoCropBottom = root.optDouble("photoCropBottom", 1.0).toFloat(),
                photoPerspectiveX = root.optDouble("photoPerspectiveX", 0.0).toFloat(),
                photoPerspectiveY = root.optDouble("photoPerspectiveY", 0.0).toFloat(),
                photoLayers = layers,
                audioTracks = audioTracks,
                masterVolume = root.optDouble("masterVolume", 1.0).toFloat(),
                masterLimiterEnabled = root.optBoolean("masterLimiterEnabled", true),
                exportSettings = exportSettings
            )
        } catch (_: Exception) {
            ProjectDocument()
        }
    }

    fun colorGradeToJson(g: ColorGradeSettings): JSONObject = JSONObject().apply {
        put("brightness", g.brightness.toDouble())
        put("contrast", g.contrast.toDouble())
        put("saturation", g.saturation.toDouble())
        put("exposure", g.exposure.toDouble())
        put("temperature", g.temperature.toDouble())
        put("tint", g.tint.toDouble())
        put("highlights", g.highlights.toDouble())
        put("shadows", g.shadows.toDouble())
        put("sharpen", g.sharpen.toDouble())
        put("blurRadius", g.blurRadius.toDouble())
        put("vignette", g.vignette.toDouble())
        put("noiseReduction", g.noiseReduction.toDouble())
        put("lutName", g.lutName)
        put("curveShadow", g.curveShadow.toDouble())
        put("curveMid", g.curveMid.toDouble())
        put("curveHighlight", g.curveHighlight.toDouble())
    }

    fun jsonToColorGrade(o: JSONObject?): ColorGradeSettings {
        if (o == null) return ColorGradeSettings()
        return ColorGradeSettings(
            brightness = o.optDouble("brightness", 0.0).toFloat(),
            contrast = o.optDouble("contrast", 1.0).toFloat(),
            saturation = o.optDouble("saturation", 1.0).toFloat(),
            exposure = o.optDouble("exposure", 0.0).toFloat(),
            temperature = o.optDouble("temperature", 0.0).toFloat(),
            tint = o.optDouble("tint", 0.0).toFloat(),
            highlights = o.optDouble("highlights", 0.0).toFloat(),
            shadows = o.optDouble("shadows", 0.0).toFloat(),
            sharpen = o.optDouble("sharpen", 0.0).toFloat(),
            blurRadius = o.optDouble("blurRadius", 0.0).toFloat(),
            vignette = o.optDouble("vignette", 0.0).toFloat(),
            noiseReduction = o.optDouble("noiseReduction", 0.0).toFloat(),
            lutName = o.optString("lutName", "Neutral"),
            curveShadow = o.optDouble("curveShadow", 0.0).toFloat(),
            curveMid = o.optDouble("curveMid", 0.0).toFloat(),
            curveHighlight = o.optDouble("curveHighlight", 0.0).toFloat()
        )
    }

    private fun clipToJson(c: VideoClip): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("trackId", c.trackId)
        put("assetId", c.assetId)
        put("uri", c.uri)
        put("title", c.title)
        put("isImage", c.isImage)
        put("sourceDurationMs", c.sourceDurationMs)
        put("trimStartMs", c.trimStartMs)
        put("trimEndMs", c.trimEndMs)
        put("timelineStartMs", c.timelineStartMs)
        put("speed", c.speed.toDouble())
        put("speedRampEnabled", c.speedRampEnabled)
        put("reversed", c.reversed)
        put("freezeFrameMs", c.freezeFrameMs)
        put("volume", c.volume.toDouble())
        put("opacity", c.opacity.toDouble())
        put("scale", c.scale.toDouble())
        put("rotationDeg", c.rotationDeg.toDouble())
        put("posX", c.posX.toDouble())
        put("posY", c.posY.toDouble())
        put("chromaKeyEnabled", c.chromaKeyEnabled)
        put("chromaKeyColorHex", c.chromaKeyColorHex)
        put("maskEnabled", c.maskEnabled)
        put("blendMode", c.blendMode.name)
        put("transition", c.transition.name)
        put("colorGrade", colorGradeToJson(c.colorGrade))
        put("keyframes", JSONArray().apply {
            c.keyframes.forEach { k ->
                put(JSONObject().apply {
                    put("timeMs", k.timeMs)
                    put("posX", k.posX.toDouble())
                    put("posY", k.posY.toDouble())
                    put("scale", k.scale.toDouble())
                    put("rotationDeg", k.rotationDeg.toDouble())
                    put("opacity", k.opacity.toDouble())
                })
            }
        })
    }

    private fun jsonToClip(o: JSONObject): VideoClip {
        val kfArr = o.optJSONArray("keyframes")
        val keyframes = if (kfArr != null) {
            (0 until kfArr.length()).map { i ->
                val k = kfArr.getJSONObject(i)
                KeyframePoint(
                    timeMs = k.optLong("timeMs", 0L),
                    posX = k.optDouble("posX", 0.0).toFloat(),
                    posY = k.optDouble("posY", 0.0).toFloat(),
                    scale = k.optDouble("scale", 1.0).toFloat(),
                    rotationDeg = k.optDouble("rotationDeg", 0.0).toFloat(),
                    opacity = k.optDouble("opacity", 1.0).toFloat()
                )
            }
        } else emptyList()

        return VideoClip(
            id = o.optString("id"),
            trackId = o.optString("trackId", "v1"),
            assetId = o.optString("assetId", ""),
            uri = o.optString("uri", ""),
            title = o.optString("title", "Clip"),
            isImage = o.optBoolean("isImage", false),
            sourceDurationMs = o.optLong("sourceDurationMs", 5000L),
            trimStartMs = o.optLong("trimStartMs", 0L),
            trimEndMs = o.optLong("trimEndMs", 5000L),
            timelineStartMs = o.optLong("timelineStartMs", 0L),
            speed = o.optDouble("speed", 1.0).toFloat(),
            speedRampEnabled = o.optBoolean("speedRampEnabled", false),
            reversed = o.optBoolean("reversed", false),
            freezeFrameMs = o.optLong("freezeFrameMs", 0L),
            volume = o.optDouble("volume", 1.0).toFloat(),
            opacity = o.optDouble("opacity", 1.0).toFloat(),
            scale = o.optDouble("scale", 1.0).toFloat(),
            rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
            posX = o.optDouble("posX", 0.0).toFloat(),
            posY = o.optDouble("posY", 0.0).toFloat(),
            chromaKeyEnabled = o.optBoolean("chromaKeyEnabled", false),
            chromaKeyColorHex = o.optLong("chromaKeyColorHex", 0xFF00FF00),
            maskEnabled = o.optBoolean("maskEnabled", false),
            blendMode = BlendModeOption.fromRaw(o.optString("blendMode", "NORMAL")),
            transition = TransitionType.entries.firstOrNull { it.name == o.optString("transition") } ?: TransitionType.NONE,
            colorGrade = jsonToColorGrade(o.optJSONObject("colorGrade")),
            keyframes = keyframes
        )
    }

    private fun textOverlayToJson(t: VideoTextOverlay): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("text", t.text)
        put("fontChoice", t.fontChoice)
        put("fontSizeSp", t.fontSizeSp.toDouble())
        put("colorHex", t.colorHex)
        put("strokeHex", t.strokeHex)
        put("strokeWidth", t.strokeWidth.toDouble())
        put("shadowEnabled", t.shadowEnabled)
        put("backgroundHex", t.backgroundHex)
        put("alignment", t.alignment)
        put("letterSpacing", t.letterSpacing.toDouble())
        put("lineSpacing", t.lineSpacing.toDouble())
        put("animation", t.animation.name)
        put("startMs", t.startMs)
        put("endMs", t.endMs)
        put("posX", t.posX.toDouble())
        put("posY", t.posY.toDouble())
        put("isSubtitle", t.isSubtitle)
    }

    private fun jsonToTextOverlay(o: JSONObject): VideoTextOverlay = VideoTextOverlay(
        id = o.optString("id"),
        text = o.optString("text", "Title"),
        fontChoice = o.optString("fontChoice", "SPACE_GROTESK"),
        fontSizeSp = o.optDouble("fontSizeSp", 28.0).toFloat(),
        colorHex = o.optLong("colorHex", 0xFFF2F4F8),
        strokeHex = o.optLong("strokeHex", 0xFF0E1014),
        strokeWidth = o.optDouble("strokeWidth", 2.0).toFloat(),
        shadowEnabled = o.optBoolean("shadowEnabled", true),
        backgroundHex = o.optLong("backgroundHex", 0x00000000),
        alignment = o.optString("alignment", "CENTER"),
        letterSpacing = o.optDouble("letterSpacing", 0.0).toFloat(),
        lineSpacing = o.optDouble("lineSpacing", 1.15).toFloat(),
        animation = TextAnimationType.entries.firstOrNull { it.name == o.optString("animation") } ?: TextAnimationType.FADE_IN,
        startMs = o.optLong("startMs", 0L),
        endMs = o.optLong("endMs", 3000L),
        posX = o.optDouble("posX", 0.5).toFloat(),
        posY = o.optDouble("posY", 0.82).toFloat(),
        isSubtitle = o.optBoolean("isSubtitle", false)
    )

    private fun photoLayerToJson(l: PhotoLayer): JSONObject = JSONObject().apply {
        put("id", l.id)
        put("name", l.name)
        put("type", l.type.name)
        put("visible", l.visible)
        put("locked", l.locked)
        put("opacity", l.opacity.toDouble())
        put("blendMode", l.blendMode.name)
        put("imageUri", l.imageUri)
        put("text", l.text)
        put("fontChoice", l.fontChoice)
        put("fontSize", l.fontSize.toDouble())
        put("colorHex", l.colorHex)
        put("shapeType", l.shapeType.name)
        put("gradientStartHex", l.gradientStartHex)
        put("gradientEndHex", l.gradientEndHex)
        put("posX", l.posX.toDouble())
        put("posY", l.posY.toDouble())
        put("scale", l.scale.toDouble())
        put("rotationDeg", l.rotationDeg.toDouble())
        put("flipHorizontal", l.flipHorizontal)
        put("flipVertical", l.flipVertical)
        put("hasMask", l.hasMask)
        put("clippingMask", l.clippingMask)
        put("groupName", l.groupName)
        put("adjustments", colorGradeToJson(l.adjustments))
        put("strokes", JSONArray().apply {
            l.strokes.forEach { s ->
                put(JSONObject().apply {
                    put("colorHex", s.colorHex)
                    put("strokeWidthNorm", s.strokeWidthNorm.toDouble())
                    put("isEraser", s.isEraser)
                    put("points", JSONArray().apply {
                        s.points.forEach { p ->
                            put(JSONArray().apply {
                                put(p.first.toDouble())
                                put(p.second.toDouble())
                            })
                        }
                    })
                })
            }
        })
    }

    private fun jsonToPhotoLayer(o: JSONObject): PhotoLayer {
        val strokesArr = o.optJSONArray("strokes")
        val strokes = if (strokesArr != null) {
            (0 until strokesArr.length()).map { i ->
                val s = strokesArr.getJSONObject(i)
                val ptsArr = s.optJSONArray("points")
                val pts = if (ptsArr != null) {
                    (0 until ptsArr.length()).map { j ->
                        val pair = ptsArr.getJSONArray(j)
                        pair.getDouble(0).toFloat() to pair.getDouble(1).toFloat()
                    }
                } else emptyList()
                BrushStroke(
                    points = pts,
                    colorHex = s.optLong("colorHex", 0xFF00E5FF),
                    strokeWidthNorm = s.optDouble("strokeWidthNorm", 0.02).toFloat(),
                    isEraser = s.optBoolean("isEraser", false)
                )
            }
        } else emptyList()

        return PhotoLayer(
            id = o.optString("id"),
            name = o.optString("name", "Layer"),
            type = PhotoLayerType.entries.firstOrNull { it.name == o.optString("type") } ?: PhotoLayerType.IMAGE,
            visible = o.optBoolean("visible", true),
            locked = o.optBoolean("locked", false),
            opacity = o.optDouble("opacity", 1.0).toFloat(),
            blendMode = BlendModeOption.fromRaw(o.optString("blendMode", "NORMAL")),
            imageUri = o.optString("imageUri", ""),
            text = o.optString("text", ""),
            fontChoice = o.optString("fontChoice", "SPACE_GROTESK"),
            fontSize = o.optDouble("fontSize", 44.0).toFloat(),
            colorHex = o.optLong("colorHex", 0xFFF2F4F8),
            shapeType = PhotoShapeType.entries.firstOrNull { it.name == o.optString("shapeType") } ?: PhotoShapeType.RECTANGLE,
            gradientStartHex = o.optLong("gradientStartHex", 0xFF00E5FF),
            gradientEndHex = o.optLong("gradientEndHex", 0xFF0E1014),
            posX = o.optDouble("posX", 0.5).toFloat(),
            posY = o.optDouble("posY", 0.5).toFloat(),
            scale = o.optDouble("scale", 1.0).toFloat(),
            rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
            flipHorizontal = o.optBoolean("flipHorizontal", false),
            flipVertical = o.optBoolean("flipVertical", false),
            hasMask = o.optBoolean("hasMask", false),
            clippingMask = o.optBoolean("clippingMask", false),
            groupName = o.optString("groupName", ""),
            strokes = strokes,
            adjustments = jsonToColorGrade(o.optJSONObject("adjustments"))
        )
    }

    fun dspToJson(d: AudioDspChain): JSONObject = JSONObject().apply {
        put("eqLowDb", d.eqLowDb.toDouble())
        put("eqMidDb", d.eqMidDb.toDouble())
        put("eqHighDb", d.eqHighDb.toDouble())
        put("compressorRatio", d.compressorRatio.toDouble())
        put("compressorThresholdDb", d.compressorThresholdDb.toDouble())
        put("limiterEnabled", d.limiterEnabled)
        put("reverbMix", d.reverbMix.toDouble())
        put("delayMs", d.delayMs)
        put("delayFeedback", d.delayFeedback.toDouble())
        put("noiseReduction", d.noiseReduction.toDouble())
        put("normalizePeak", d.normalizePeak)
        put("pitchSemitones", d.pitchSemitones.toDouble())
        put("voiceEnhance", d.voiceEnhance)
    }

    fun jsonToDsp(o: JSONObject?): AudioDspChain {
        if (o == null) return AudioDspChain()
        return AudioDspChain(
            eqLowDb = o.optDouble("eqLowDb", 0.0).toFloat(),
            eqMidDb = o.optDouble("eqMidDb", 0.0).toFloat(),
            eqHighDb = o.optDouble("eqHighDb", 0.0).toFloat(),
            compressorRatio = o.optDouble("compressorRatio", 1.0).toFloat(),
            compressorThresholdDb = o.optDouble("compressorThresholdDb", -12.0).toFloat(),
            limiterEnabled = o.optBoolean("limiterEnabled", true),
            reverbMix = o.optDouble("reverbMix", 0.0).toFloat(),
            delayMs = o.optInt("delayMs", 0),
            delayFeedback = o.optDouble("delayFeedback", 0.25).toFloat(),
            noiseReduction = o.optDouble("noiseReduction", 0.0).toFloat(),
            normalizePeak = o.optBoolean("normalizePeak", false),
            pitchSemitones = o.optDouble("pitchSemitones", 0.0).toFloat(),
            voiceEnhance = o.optBoolean("voiceEnhance", false)
        )
    }

    private fun audioTrackToJson(a: AudioTrackState): JSONObject = JSONObject().apply {
        put("id", a.id)
        put("name", a.name)
        put("assetId", a.assetId)
        put("uri", a.uri)
        put("durationMs", a.durationMs)
        put("trimStartMs", a.trimStartMs)
        put("trimEndMs", a.trimEndMs)
        put("offsetMs", a.offsetMs)
        put("volume", a.volume.toDouble())
        put("pan", a.pan.toDouble())
        put("muted", a.muted)
        put("solo", a.solo)
        put("fadeInMs", a.fadeInMs)
        put("fadeOutMs", a.fadeOutMs)
        put("waveformPeaks", JSONArray().apply {
            a.waveformPeaks.forEach { put(it.toDouble()) }
        })
        put("dsp", dspToJson(a.dsp))
    }

    private fun jsonToAudioTrack(o: JSONObject): AudioTrackState {
        val peaksArr = o.optJSONArray("waveformPeaks")
        val peaks = if (peaksArr != null) {
            (0 until peaksArr.length()).map { i -> peaksArr.getDouble(i).toFloat() }
        } else emptyList()

        return AudioTrackState(
            id = o.optString("id"),
            name = o.optString("name", "Track"),
            assetId = o.optString("assetId", ""),
            uri = o.optString("uri", ""),
            durationMs = o.optLong("durationMs", 0L),
            trimStartMs = o.optLong("trimStartMs", 0L),
            trimEndMs = o.optLong("trimEndMs", 0L),
            offsetMs = o.optLong("offsetMs", 0L),
            volume = o.optDouble("volume", 1.0).toFloat(),
            pan = o.optDouble("pan", 0.0).toFloat(),
            muted = o.optBoolean("muted", false),
            solo = o.optBoolean("solo", false),
            fadeInMs = o.optLong("fadeInMs", 0L),
            fadeOutMs = o.optLong("fadeOutMs", 0L),
            waveformPeaks = peaks,
            dsp = jsonToDsp(o.optJSONObject("dsp"))
        )
    }
}
