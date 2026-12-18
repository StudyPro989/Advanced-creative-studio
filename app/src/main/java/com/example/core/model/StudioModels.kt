package com.example.core.model

import java.util.UUID

enum class ProjectType(val label: String) {
    VIDEO("Video"),
    PHOTO("Photo"),
    AUDIO("Audio");

    companion object {
        fun fromRaw(raw: String): ProjectType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VIDEO
    }
}

enum class AspectRatioOption(val label: String, val width: Int, val height: Int) {
    RATIO_16_9("16:9", 1920, 1080),
    RATIO_9_16("9:16", 1080, 1920),
    RATIO_1_1("1:1", 1080, 1080),
    RATIO_4_5("4:5", 1080, 1350),
    RATIO_21_9("21:9", 2560, 1080);

    companion object {
        fun fromLabel(label: String): AspectRatioOption =
            entries.firstOrNull { it.label == label } ?: RATIO_16_9
    }
}

enum class AssetCategory(val label: String) {
    VIDEO("Videos"),
    IMAGE("Images"),
    AUDIO("Audio"),
    FONT("Fonts"),
    LUT("LUTs"),
    TEMPLATE("Templates"),
    STICKER("Stickers"),
    TRANSITION("Transitions"),
    EFFECT("Effects"),
    EXPORTED("Exported");

    companion object {
        fun fromRaw(raw: String): AssetCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: IMAGE
    }
}

enum class BlendModeOption(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    DARKEN("Darken"),
    LIGHTEN("Lighten");

    companion object {
        fun fromRaw(raw: String): BlendModeOption =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class PhotoLayerType {
    IMAGE,
    TEXT,
    SHAPE,
    GRADIENT,
    BRUSH
}

enum class PhotoShapeType(val label: String) {
    RECTANGLE("Rectangle"),
    ELLIPSE("Circle"),
    ROUNDED_RECT("Badge"),
    LINE("Divider")
}

enum class PhotoSelectionTool(val label: String) {
    NONE("Pan"),
    RECTANGLE("Rect Select"),
    ELLIPSE("Ellipse Select"),
    FREEHAND("Lasso"),
    BRUSH_SELECT("Mask Brush"),
    DRAW_BRUSH("Paint"),
    ERASER("Eraser"),
    HEAL("Heal"),
    CLONE("Clone")
}

enum class TransitionType(val label: String) {
    NONE("Cut"),
    CROSSFADE("Crossfade"),
    DIP_BLACK("Dip Black"),
    SLIDE_LEFT("Slide Left"),
    ZOOM_IN("Zoom In")
}

enum class TextAnimationType(val label: String) {
    NONE("Static"),
    FADE_IN("Fade In"),
    SLIDE_UP("Slide Up"),
    TYPEWRITER("Typewriter"),
    POP("Pop")
}

enum class TrackKind(val label: String) {
    VIDEO("Video"),
    OVERLAY("Overlay"),
    IMAGE("Image"),
    TEXT("Text"),
    AUDIO("Audio")
}

data class ColorGradeSettings(
    val brightness: Float = 0f,      // -1f..1f
    val contrast: Float = 1f,        // 0.2f..2f
    val saturation: Float = 1f,      // 0f..2f
    val exposure: Float = 0f,        // -1f..1f
    val temperature: Float = 0f,     // -1f..1f
    val tint: Float = 0f,            // -1f..1f
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val sharpen: Float = 0f,         // 0f..1f
    val blurRadius: Float = 0f,      // 0f..25f
    val vignette: Float = 0f,        // 0f..1f
    val noiseReduction: Float = 0f,  // 0f..1f
    val lutName: String = "Neutral",
    val curveShadow: Float = 0f,     // -0.5f..0.5f
    val curveMid: Float = 0f,        // -0.5f..0.5f
    val curveHighlight: Float = 0f   // -0.5f..0.5f
)

data class KeyframePoint(
    val timeMs: Long = 0L,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f
)

data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String = "v1",
    val assetId: String = "",
    val uri: String = "",
    val title: String = "Clip",
    val isImage: Boolean = false,
    val sourceDurationMs: Long = 5_000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5_000L,
    val timelineStartMs: Long = 0L,
    val speed: Float = 1f,
    val speedRampEnabled: Boolean = false,
    val reversed: Boolean = false,
    val freezeFrameMs: Long = 0L,
    val volume: Float = 1f,
    val opacity: Float = 1f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val chromaKeyEnabled: Boolean = false,
    val chromaKeyColorHex: Long = 0xFF00FF00,
    val maskEnabled: Boolean = false,
    val blendMode: BlendModeOption = BlendModeOption.NORMAL,
    val transition: TransitionType = TransitionType.NONE,
    val colorGrade: ColorGradeSettings = ColorGradeSettings(),
    val keyframes: List<KeyframePoint> = emptyList()
) {
    val effectiveDurationMs: Long
        get() = ((trimEndMs - trimStartMs).coerceAtLeast(200L) / speed.coerceIn(0.25f, 4f)).toLong()
}

data class VideoTextOverlay(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "Studio Title",
    val fontChoice: String = "SPACE_GROTESK",
    val fontSizeSp: Float = 28f,
    val colorHex: Long = 0xFFF2F4F8,
    val strokeHex: Long = 0xFF0E1014,
    val strokeWidth: Float = 2f,
    val shadowEnabled: Boolean = true,
    val backgroundHex: Long = 0x00000000,
    val alignment: String = "CENTER",
    val letterSpacing: Float = 0f,
    val lineSpacing: Float = 1.15f,
    val animation: TextAnimationType = TextAnimationType.FADE_IN,
    val startMs: Long = 0L,
    val endMs: Long = 3_000L,
    val posX: Float = 0.5f,
    val posY: Float = 0.82f,
    val isSubtitle: Boolean = false
)

data class VideoTrack(
    val id: String,
    val name: String,
    val kind: TrackKind,
    val muted: Boolean = false,
    val locked: Boolean = false
)

data class BrushStroke(
    val points: List<Pair<Float, Float>>, // Normalized 0..1 coordinates
    val colorHex: Long,
    val strokeWidthNorm: Float,
    val isEraser: Boolean = false
)

data class PhotoLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Layer",
    val type: PhotoLayerType = PhotoLayerType.IMAGE,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: BlendModeOption = BlendModeOption.NORMAL,
    val imageUri: String = "",
    val text: String = "",
    val fontChoice: String = "SPACE_GROTESK",
    val fontSize: Float = 44f,
    val colorHex: Long = 0xFFF2F4F8,
    val shapeType: PhotoShapeType = PhotoShapeType.RECTANGLE,
    val gradientStartHex: Long = 0xFF00E5FF,
    val gradientEndHex: Long = 0xFF0E1014,
    val posX: Float = 0.5f,
    val posY: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val hasMask: Boolean = false,
    val clippingMask: Boolean = false,
    val groupName: String = "",
    val strokes: List<BrushStroke> = emptyList(),
    val adjustments: ColorGradeSettings = ColorGradeSettings()
)

data class AudioDspChain(
    val eqLowDb: Float = 0f,       // -12..12 dB
    val eqMidDb: Float = 0f,       // -12..12 dB
    val eqHighDb: Float = 0f,      // -12..12 dB
    val compressorRatio: Float = 1f, // 1..8
    val compressorThresholdDb: Float = -12f,
    val limiterEnabled: Boolean = true,
    val reverbMix: Float = 0f,     // 0..1
    val delayMs: Int = 0,          // 0..600 ms
    val delayFeedback: Float = 0.25f,
    val noiseReduction: Float = 0f,// 0..1
    val normalizePeak: Boolean = false,
    val pitchSemitones: Float = 0f,// -6..6
    val voiceEnhance: Boolean = false
)

data class AudioTrackState(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Track 1",
    val assetId: String = "",
    val uri: String = "",
    val durationMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val offsetMs: Long = 0L,
    val volume: Float = 1f,
    val pan: Float = 0f, // -1 left .. 1 right
    val muted: Boolean = false,
    val solo: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val waveformPeaks: List<Float> = emptyList(),
    val dsp: AudioDspChain = AudioDspChain()
)

data class ExportSettings(
    val resolutionLabel: String = "1080p",
    val width: Int = 1920,
    val height: Int = 1080,
    val fps: Int = 30,
    val videoBitrateMbps: Int = 12,
    val audioBitrateKbps: Int = 192,
    val format: String = "MP4",
    val photoQuality: Int = 95
)

data class ProjectDocument(
    val schemaVersion: Int = 1,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_16_9,
    val fps: Int = 30,
    val videoTracks: List<VideoTrack> = listOf(
        VideoTrack("v1", "Video 1", TrackKind.VIDEO),
        VideoTrack("v2", "Overlay", TrackKind.OVERLAY),
        VideoTrack("t1", "Text / Subtitles", TrackKind.TEXT),
        VideoTrack("a1", "Audio 1", TrackKind.AUDIO)
    ),
    val videoClips: List<VideoClip> = emptyList(),
    val textOverlays: List<VideoTextOverlay> = emptyList(),
    val stabilizationEnabled: Boolean = false,
    val motionTrackingTarget: String = "",
    val photoWidth: Int = 1080,
    val photoHeight: Int = 1080,
    val photoCropLeft: Float = 0f,
    val photoCropTop: Float = 0f,
    val photoCropRight: Float = 1f,
    val photoCropBottom: Float = 1f,
    val photoPerspectiveX: Float = 0f,
    val photoPerspectiveY: Float = 0f,
    val photoLayers: List<PhotoLayer> = emptyList(),
    val audioTracks: List<AudioTrackState> = emptyList(),
    val masterVolume: Float = 1f,
    val masterLimiterEnabled: Boolean = true,
    val exportSettings: ExportSettings = ExportSettings()
)
