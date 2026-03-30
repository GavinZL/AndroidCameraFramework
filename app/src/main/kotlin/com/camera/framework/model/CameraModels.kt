package com.camera.framework.model

import android.graphics.ImageFormat
import android.util.Size
import android.view.Surface

/**
 * 相机朝向
 */
enum class CameraFacing {
    /** 后置摄像头 */
    BACK,
    /** 前置摄像头 */
    FRONT
}

/**
 * 闪光灯模式
 */
enum class FlashMode {
    /** 关闭 */
    OFF,
    /** 开启 */
    ON,
    /** 自动 */
    AUTO,
    /** 常亮（手电筒） */
    TORCH,
    /** 防红眼 */
    RED_EYE
}

/**
 * 对焦模式
 */
enum class FocusMode {
    /** 自动对焦 */
    AUTO,
    /** 连续对焦（拍照） */
    CONTINUOUS_PICTURE,
    /** 连续对焦（录像） */
    CONTINUOUS_VIDEO,
    /** 微距 */
    MACRO,
    /** 关闭（手动） */
    OFF
}

/**
 * 白平衡模式
 */
enum class WhiteBalanceMode {
    /** 自动 */
    AUTO,
    /** 白炽灯 */
    INCANDESCENT,
    /** 荧光灯 */
    FLUORESCENT,
    /** 日光 */
    DAYLIGHT,
    /** 阴天 */
    CLOUDY,
    /** 阴影 */
    SHADE
}

/**
 * 场景模式
 */
enum class SceneMode {
    /** 禁用 */
    DISABLED,
    /** 人像 */
    PORTRAIT,
    /** 风景 */
    LANDSCAPE,
    /** 夜景 */
    NIGHT,
    /** 夜间人像 */
    NIGHT_PORTRAIT,
    /** 运动 */
    SPORTS,
    /** 日落 */
    SUNSET,
    /** 烟花 */
    FIREWORKS
}

/**
 * 拍照模式
 */
enum class CaptureMode {
    /** 普通拍照 */
    NORMAL,
    /** 连拍 */
    BURST,
    /** HDR */
    HDR,
    /** 夜景 */
    NIGHT,
    /** 手动 */
    MANUAL
}

/**
 * 相机配置
 */
data class CameraConfig(
    /** 相机朝向 */
    val cameraFacing: CameraFacing = CameraFacing.BACK,
    /** 优先使用Camera2 */
    val preferCamera2: Boolean = true,
    /** 启用日志 */
    val enableLog: Boolean = false
)

/**
 * 预览配置
 */
data class PreviewConfig(
    /** 预览Surface */
    val surface: Surface,
    /** 预览尺寸 */
    val previewSize: Size? = null,
    /** 启用帧回调 */
    val enableFrameCallback: Boolean = false,
    /** 帧回调格式 */
    val frameFormat: Int = ImageFormat.YUV_420_888
)

/**
 * 拍照配置
 */
data class CaptureConfig(
    /** 图片格式 */
    val imageFormat: Int = ImageFormat.JPEG,
    /** JPEG质量 (0-100) */
    val imageQuality: Int = 95,
    /** 拍照尺寸 */
    val captureSize: Size? = null,
    /** 拍照模式 */
    val captureMode: CaptureMode = CaptureMode.NORMAL,
    /** 保存路径 */
    val saveLocation: String? = null,
    /** 启用自动对焦 */
    val enableAutoFocus: Boolean = true,
    /** 启用自动曝光 */
    val enableAutoExposure: Boolean = true,
    /** 启用自动白平衡 */
    val enableAutoWhiteBalance: Boolean = true
)

/**
 * 录像配置
 */
data class RecordConfig(
    /** 输出文件路径 */
    val outputPath: String,
    /** 视频尺寸 */
    val videoSize: Size? = null,
    /** 视频帧率 */
    val videoFrameRate: Int = 30,
    /** 视频编码器 */
    val videoEncoder: Int = android.media.MediaRecorder.VideoEncoder.H264,
    /** 音频编码器 */
    val audioEncoder: Int = android.media.MediaRecorder.AudioEncoder.AAC,
    /** 视频码率 */
    val videoBitRate: Int = 10 * 1024 * 1024, // 10Mbps
    /** 音频码率 */
    val audioBitRate: Int = 128 * 1024, // 128Kbps
    /** 音频采样率 */
    val audioSampleRate: Int = 44100,
    /** 输出格式 */
    val outputFormat: Int = android.media.MediaRecorder.OutputFormat.MPEG_4,
    /** 最大时长(ms) */
    val maxDuration: Long = -1,
    /** 最大文件大小(bytes) */
    val maxFileSize: Long = -1,
    /** 启用音频 */
    val enableAudio: Boolean = true
)

/**
 * 图片数据
 */
data class ImageData(
    /** 图片字节数据 */
    val data: ByteArray?,
    /** 图片宽度 */
    val width: Int,
    /** 图片高度 */
    val height: Int,
    /** 图片格式 */
    val format: Int,
    /** 文件路径（如果已保存） */
    val filePath: String? = null,
    /** 时间戳 */
    val timestamp: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ImageData

        if (data != null) {
            if (other.data == null) return false
            if (!data.contentEquals(other.data)) return false
        } else if (other.data != null) return false
        if (width != other.width) return false
        if (height != other.height) return false
        if (format != other.format) return false
        if (filePath != other.filePath) return false

        return true
    }

    override fun hashCode(): Int {
        var result = data?.contentHashCode() ?: 0
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + format
        result = 31 * result + (filePath?.hashCode() ?: 0)
        return result
    }
}

/**
 * 相机能力信息
 */
data class CameraCapabilities(
    /** 相机ID */
    val cameraId: String,
    /** 相机朝向 */
    val cameraFacing: CameraFacing,
    /** Camera2支持级别 */
    val supportLevel: Int,
    /** 传感器方向 */
    val sensorOrientation: Int,
    /** 支持的预览尺寸 */
    val supportedPreviewResolutions: List<Size>,
    /** 支持的拍照尺寸 */
    val supportedCaptureResolutions: List<Size>,
    /** 支持的录像尺寸 */
    val supportedVideoResolutions: List<Size>,
    /** 支持的预览帧率范围 */
    val supportedPreviewFrameRates: List<android.util.Range<Int>>,
    /** 支持的录像帧率 */
    val supportedVideoFrameRates: List<Int>,
    /** 支持的对焦模式 */
    val supportedFocusModes: List<FocusMode>,
    /** 支持的闪光灯模式 */
    val supportedFlashModes: List<FlashMode>,
    /** 最大缩放倍数 */
    val maxZoomRatio: Float,
    /** 是否有闪光灯 */
    val hasFlash: Boolean,
    /** 是否支持RAW */
    val supportRAW: Boolean,
    /** 是否支持手动控制 */
    val supportManualControl: Boolean,
    /** 曝光补偿范围 */
    val exposureCompensationRange: android.util.Range<Int>?,
    /** 曝光补偿步长 */
    val exposureCompensationStep: Float?
)
