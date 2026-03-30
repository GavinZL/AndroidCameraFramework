package com.camera.framework.config

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Log
import android.util.Range
import android.util.Size
import com.camera.framework.error.CameraErrorCode
import com.camera.framework.error.CameraException
import com.camera.framework.model.*
import com.camera.framework.utils.CameraUtils

/**
 * 配置管理器
 * 负责管理相机参数配置和能力查询
 */
class ConfigManager(private val context: Context) {
    
    companion object {
        private const val TAG = "ConfigManager"
    }
    
    /** 是否启用日志 */
    var enableLog: Boolean = false
    
    /** 系统CameraManager */
    private val cameraManager: CameraManager by lazy {
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    }
    
    /** 相机特性缓存 */
    private val characteristicsCache = mutableMapOf<String, CameraCharacteristics>()
    
    /** 相机能力缓存 */
    private val capabilitiesCache = mutableMapOf<String, CameraCapabilities>()
    
    /**
     * 获取相机特性
     */
    fun getCameraCharacteristics(cameraId: String): CameraCharacteristics {
        return characteristicsCache.getOrPut(cameraId) {
            cameraManager.getCameraCharacteristics(cameraId)
        }
    }
    
    /**
     * 获取相机能力信息
     */
    fun getCameraCapabilities(cameraId: String): CameraCapabilities {
        return capabilitiesCache.getOrPut(cameraId) {
            buildCameraCapabilities(cameraId)
        }
    }
    
    /**
     * 构建相机能力信息
     */
    private fun buildCameraCapabilities(cameraId: String): CameraCapabilities {
        val characteristics = getCameraCharacteristics(cameraId)
        val configMap = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: throw CameraException(
                CameraErrorCode.SYSTEM_SERVICE_ERROR,
                "StreamConfigurationMap is null"
            )
        
        // 获取相机朝向
        val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
        val cameraFacing = when (facing) {
            CameraCharacteristics.LENS_FACING_FRONT -> CameraFacing.FRONT
            else -> CameraFacing.BACK
        }
        
        // 获取支持级别
        val supportLevel = characteristics.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            ?: CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY
        
        // 获取传感器方向
        val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        
        // 获取支持的尺寸
        val previewSizes = configMap.getOutputSizes(android.graphics.SurfaceTexture::class.java)
            ?.toList()?.sortedByDescending { it.width * it.height } ?: emptyList()
        
        val captureSizes = configMap.getOutputSizes(ImageFormat.JPEG)
            ?.toList()?.sortedByDescending { it.width * it.height } ?: emptyList()
        
        val videoSizes = configMap.getOutputSizes(android.media.MediaRecorder::class.java)
            ?.toList()?.sortedByDescending { it.width * it.height } ?: emptyList()
        
        // 获取支持的帧率范围
        val fpsRanges = characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?.toList()?.sortedBy { it.upper } ?: emptyList()
        
        // 提取录像支持的帧率
        val videoFps = fpsRanges.mapNotNull { 
            if (it.lower == it.upper) it.upper else null
        }.distinct().sorted()
        
        // 获取对焦模式
        val afModes = characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
            ?.toList()?.mapNotNull { convertAfMode(it) } ?: emptyList()
        
        // 获取闪光灯模式
        val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
        val flashModes = if (hasFlash) {
            listOf(FlashMode.OFF, FlashMode.ON, FlashMode.AUTO, FlashMode.TORCH)
        } else {
            listOf(FlashMode.OFF)
        }
        
        // 获取缩放能力
        val maxZoom = characteristics.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1.0f
        
        // 获取能力
        val capabilities = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?: intArrayOf()
        val supportRAW = capabilities.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val supportManualControl = capabilities.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
        ) && capabilities.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING
        )
        
        // 获取曝光补偿范围
        val exposureRange = characteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val exposureStep = characteristics.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat()
        
        return CameraCapabilities(
            cameraId = cameraId,
            cameraFacing = cameraFacing,
            supportLevel = supportLevel,
            sensorOrientation = sensorOrientation,
            supportedPreviewResolutions = previewSizes,
            supportedCaptureResolutions = captureSizes,
            supportedVideoResolutions = videoSizes,
            supportedPreviewFrameRates = fpsRanges,
            supportedVideoFrameRates = videoFps,
            supportedFocusModes = afModes,
            supportedFlashModes = flashModes,
            maxZoomRatio = maxZoom,
            hasFlash = hasFlash,
            supportRAW = supportRAW,
            supportManualControl = supportManualControl,
            exposureCompensationRange = exposureRange,
            exposureCompensationStep = exposureStep
        )
    }
    
    /**
     * 转换对焦模式
     */
    private fun convertAfMode(mode: Int): FocusMode? {
        return when (mode) {
            CameraCharacteristics.CONTROL_AF_MODE_AUTO -> FocusMode.AUTO
            CameraCharacteristics.CONTROL_AF_MODE_CONTINUOUS_PICTURE -> FocusMode.CONTINUOUS_PICTURE
            CameraCharacteristics.CONTROL_AF_MODE_CONTINUOUS_VIDEO -> FocusMode.CONTINUOUS_VIDEO
            CameraCharacteristics.CONTROL_AF_MODE_MACRO -> FocusMode.MACRO
            CameraCharacteristics.CONTROL_AF_MODE_OFF -> FocusMode.OFF
            else -> null
        }
    }
    
    /**
     * 查找相机ID
     * @param facing 相机朝向
     * @return 相机ID，未找到返回null
     */
    fun findCameraId(facing: CameraFacing): String? {
        val targetFacing = when (facing) {
            CameraFacing.BACK -> CameraCharacteristics.LENS_FACING_BACK
            CameraFacing.FRONT -> CameraCharacteristics.LENS_FACING_FRONT
        }
        
        return cameraManager.cameraIdList.find {
            val characteristics = getCameraCharacteristics(it)
            characteristics.get(CameraCharacteristics.LENS_FACING) == targetFacing
        }
    }
    
    /**
     * 验证预览尺寸是否支持
     */
    fun validatePreviewSize(cameraId: String, size: Size): Size {
        val capabilities = getCameraCapabilities(cameraId)
        val supported = capabilities.supportedPreviewResolutions
        
        if (supported.contains(size)) {
            return size
        }
        
        logInfo("Preview size $size not supported, choosing closest")
        return CameraUtils.chooseClosestSize(supported, size)
    }
    
    /**
     * 验证拍照尺寸是否支持
     */
    fun validateCaptureSize(cameraId: String, size: Size?): Size {
        val capabilities = getCameraCapabilities(cameraId)
        val supported = capabilities.supportedCaptureResolutions
        
        if (size == null) {
            return CameraUtils.chooseMaxCaptureSize(supported)
        }
        
        if (supported.contains(size)) {
            return size
        }
        
        logInfo("Capture size $size not supported, choosing closest")
        return CameraUtils.chooseClosestSize(supported, size)
    }
    
    /**
     * 验证录像尺寸是否支持
     */
    fun validateVideoSize(cameraId: String, size: Size?): Size {
        val capabilities = getCameraCapabilities(cameraId)
        val supported = capabilities.supportedVideoResolutions
        
        if (supported.isEmpty()) {
            throw CameraException(
                CameraErrorCode.SIZE_NOT_SUPPORTED,
                "No video sizes supported"
            )
        }
        
        if (size == null) {
            // 默认选择1080p或最接近的
            val default1080p = Size(1920, 1080)
            return if (supported.contains(default1080p)) {
                default1080p
            } else {
                CameraUtils.chooseClosestSize(supported, default1080p)
            }
        }
        
        if (supported.contains(size)) {
            return size
        }
        
        logInfo("Video size $size not supported, choosing closest")
        return CameraUtils.chooseClosestSize(supported, size)
    }
    
    /**
     * 验证帧率是否支持
     */
    fun validateFrameRate(cameraId: String, targetFps: Int): Range<Int> {
        val capabilities = getCameraCapabilities(cameraId)
        val supported = capabilities.supportedPreviewFrameRates
        
        val range = CameraUtils.findFrameRateRange(targetFps, supported)
        if (range != null) {
            return range
        }
        
        logInfo("Frame rate $targetFps not supported, using default 30fps")
        return CameraUtils.findFrameRateRange(30, supported)
            ?: supported.firstOrNull()
            ?: Range(30, 30)
    }
    
    /**
     * 验证缩放比例
     */
    fun validateZoomRatio(cameraId: String, ratio: Float): Float {
        val capabilities = getCameraCapabilities(cameraId)
        val maxZoom = capabilities.maxZoomRatio
        
        return when {
            ratio < 1.0f -> 1.0f
            ratio > maxZoom -> maxZoom
            else -> ratio
        }
    }
    
    /**
     * 验证曝光补偿值
     */
    fun validateExposureCompensation(cameraId: String, value: Int): Int {
        val capabilities = getCameraCapabilities(cameraId)
        val range = capabilities.exposureCompensationRange ?: return 0
        
        return when {
            value < range.lower -> range.lower
            value > range.upper -> range.upper
            else -> value
        }
    }
    
    /**
     * 清除缓存
     */
    fun clearCache() {
        characteristicsCache.clear()
        capabilitiesCache.clear()
    }
    
    private fun logInfo(message: String) {
        if (enableLog) {
            Log.i(TAG, message)
        }
    }
}
