package com.camera.framework.engine
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.Camera
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import android.util.Size
import android.view.Surface
import android.view.SurfaceHolder
import com.camera.framework.callback.*
import com.camera.framework.config.ConfigManager
import com.camera.framework.engine.ICameraEngine
import com.camera.framework.error.CameraErrorCode
import com.camera.framework.error.CameraException
import com.camera.framework.error.ErrorHandler
import com.camera.framework.model.*
import com.camera.framework.thread.ThreadManager
import com.camera.framework.utils.CameraUtils
import java.io.IOException

/**
 * Camera1引擎实现
 * 封装Camera1 API的具体调用逻辑
 */
@Suppress("DEPRECATION")
class Camera1Engine(
    private val context: Context,
    private val configManager: ConfigManager,
    private val errorHandler: ErrorHandler,
    private val threadManager: ThreadManager
) : ICameraEngine {
    companion object {
        private const val TAG = "Camera1Engine"
        private const val MAX_PREVIEW_WIDTH = 1920
        private const val MAX_PREVIEW_HEIGHT = 1080
    }
    
    /** 是否启用日志 */
    override var enableLog: Boolean = false
    
    /** 系统Camera实例 */
    private var camera: Camera? = null
    
    /** 当前相机ID */
    private var currentCameraId: Int = -1
    
    /** 预览Surface */
    private var previewSurface: Surface? = null
    private var previewSurfaceHolder: SurfaceHolder? = null
    
    /** 录制相关 */
    private var mediaRecorder: MediaRecorder? = null
    private var recordCallback: RecordCallback? = null
    private var recordStartTime: Long = 0
    private var currentRecordConfig: RecordConfig? = null
    
    /** 回调接口 */
    private var cameraStateCallback: CameraStateCallback? = null
    private var previewCallback: PreviewCallback? = null
    private var captureCallback: CaptureCallback? = null
    private var focusCallback: FocusCallback? = null
    
    /** 当前相机参数 */
    private var currentFlashMode: FlashMode = FlashMode.OFF
    private var currentFocusMode: FocusMode = FocusMode.CONTINUOUS_PICTURE
    private var currentZoomRatio: Float = 1.0f
    private var currentExposureCompensation: Int = 0
    
    /** 分辨率和帧率设置 */
    private var customPreviewSize: Size? = null
    private var customCaptureSize: Size? = null
    private var customVideoSize: Size? = null
    private var customPreviewFrameRate: android.util.Range<Int>? = null
    private var customVideoFrameRate: Int? = null
    
    /** 当前相机朝向 */
    private var currentFacing: CameraFacing = CameraFacing.BACK
    
    /**
     * 设置回调
     */
    override fun setCameraStateCallback(callback: CameraStateCallback?) {
        this.cameraStateCallback = callback
    }
    
    override fun setPreviewCallback(callback: PreviewCallback?) {
        this.previewCallback = callback
    }
    
    override fun setCaptureCallback(callback: CaptureCallback?) {
        this.captureCallback = callback
    }
    
    override fun setRecordCallback(callback: RecordCallback?) {
        this.recordCallback = callback
    }
    
    override fun setFocusCallback(callback: FocusCallback?) {
        this.focusCallback = callback
    }
    
    /**
     * 打开相机
     */
    override fun openCamera(facing: CameraFacing) {
        logInfo("Opening camera: $facing")
        
        currentFacing = facing
        val cameraId = findCameraId(facing)
        
        if (cameraId == -1) {
            throw CameraException(
                CameraErrorCode.CAMERA_ID_NOT_FOUND,
                "No camera found for facing: $facing"
            )
        }
        
        try {
            camera = Camera.open(cameraId)
            currentCameraId = cameraId
            
            // 设置相机方向
            setCameraDisplayOrientation(cameraId)
            
            threadManager.runOnMainThread {
                cameraStateCallback?.onOpened(cameraId.toString())
            }
            
            logInfo("Camera opened successfully")
        } catch (e: Exception) {
            throw errorHandler.handleException(e, "openCamera")
        }
    }
    
    /**
     * 关闭相机
     */
    override fun closeCamera() {
        logInfo("Closing camera")
        
        try {
            // 释放录制资源
            releaseMediaRecorder()
            
            // 停止预览
            camera?.stopPreview()
            camera?.setPreviewCallback(null)
            
            // 释放相机
            camera?.release()
            camera = null
            
            previewSurface = null
            previewSurfaceHolder = null
            currentCameraId = -1
            currentRecordConfig = null
            
            logInfo("Camera closed")
        } catch (e: Exception) {
            logError("Error closing camera: ${e.message}")
        }
    }
    
    /**
     * 开始预览
     */
    override fun startPreview(surface: Surface, previewSize: Size?) {
        logInfo("Starting preview")
        
        val cam = camera ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera is null"
        )
        
        previewSurface = surface
        
        try {
            // 获取相机参数
            val parameters = cam.parameters
            
            // 设置预览尺寸
            val finalSize = selectPreviewSize(parameters, previewSize)
            parameters.setPreviewSize(finalSize.width, finalSize.height)
            logInfo("Selected preview size: ${finalSize.width}x${finalSize.height}")
            
            // 设置拍照尺寸
            val captureSize = selectCaptureSize(parameters)
            parameters.setPictureSize(captureSize.width, captureSize.height)
            logInfo("Selected capture size: ${captureSize.width}x${captureSize.height}")
            
            // 应用相机参数
            applyDefaultParameters(parameters)
            cam.parameters = parameters
            
            // 设置预览Surface
            cam.setPreviewTexture(android.graphics.SurfaceTexture(0))
            
            // 开始预览
            cam.startPreview()
            
            threadManager.runOnMainThread {
                previewCallback?.onPreviewStarted()
            }
            
            logInfo("Preview started")
        } catch (e: Exception) {
            throw errorHandler.handleException(e, "startPreview")
        }
    }
    
    /**
     * 停止预览
     */
    override fun stopPreview() {
        logInfo("Stopping preview")
        
        try {
            camera?.stopPreview()
            threadManager.runOnMainThread {
                previewCallback?.onPreviewStopped()
            }
        } catch (e: Exception) {
            logError("Error stopping preview: ${e.message}")
        }
    }
    
    /**
     * 拍照
     */
    override fun takePicture(config: CaptureConfig) {
        logInfo("Taking picture")
        
        val cam = camera ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera is null"
        )
        
        threadManager.runOnMainThread {
            captureCallback?.onCaptureStarted()
        }
        
        try {
            // 设置拍照参数
            val parameters = cam.parameters
            
            // 设置JPEG质量
            if (config.imageFormat == ImageFormat.JPEG) {
                parameters.jpegQuality = config.imageQuality
            }
            
            // 设置旋转角度
            val pictureRotation = calculatePictureRotation()
            parameters.set("rotation", pictureRotation)
            
            cam.parameters = parameters
            
            // 执行拍照
            cam.takePicture(
                null, // shutter callback
                null, // raw callback
                null, // postview callback
                Camera.PictureCallback { data, _ ->
                    threadManager.runOnIOThread {
                        try {
                            val pictureSize = parameters.pictureSize
                            val imageData = ImageData(
                                data = data,
                                width = pictureSize.width,
                                height = pictureSize.height,
                                format = config.imageFormat,
                                timestamp = System.currentTimeMillis()
                            )
                            
                            threadManager.runOnMainThread {
                                captureCallback?.onCaptureCompleted(imageData)
                            }
                            
                            // 重新启动预览
                            cam.startPreview()
                            
                        } catch (e: Exception) {
                            logError("Error processing image: ${e.message}")
                            threadManager.runOnMainThread {
                                captureCallback?.onCaptureFailed(
                                    CameraErrorCode.CAPTURE_FAILED,
                                    e.message ?: "Failed to process image"
                                )
                            }
                        }
                    }
                }
            )
            
        } catch (e: Exception) {
            val error = errorHandler.handleException(e, "takePicture")
            threadManager.runOnMainThread {
                captureCallback?.onCaptureFailed(error.errorCode, error.message ?: "")
            }
        }
    }
    
    /**
     * 开始录制
     */
    override fun startRecording(config: RecordConfig) {
        logInfo("Starting recording: ${config.outputPath}")
        
        val cam = camera ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera is null"
        )
        
        currentRecordConfig = config
        
        try {
            // 解锁相机，以便MediaRecorder使用
            cam.unlock()
            
            // 创建MediaRecorder
            mediaRecorder = createMediaRecorder(cam, config, customVideoSize ?: config.videoSize)
            
            // 准备MediaRecorder
            mediaRecorder?.prepare()
            
            // 开始录制
            mediaRecorder?.start()
            recordStartTime = System.currentTimeMillis()
            
            threadManager.runOnMainThread {
                recordCallback?.onRecordStarted(config.outputPath)
            }
            
            logInfo("Recording started")
            
        } catch (e: Exception) {
            // 失败时重新锁定相机
            try {
                cam.reconnect()
            } catch (ex: IOException) {
                logError("Failed to reconnect camera: ${ex.message}")
            }
            releaseMediaRecorder()
            
            val error = errorHandler.handleException(e, "startRecording")
            threadManager.runOnMainThread {
                recordCallback?.onRecordError(error.errorCode, error.message ?: "")
            }
        }
    }
    
    /**
     * 停止录制
     */
    override fun stopRecording() {
        logInfo("Stopping recording")
        
        val config = currentRecordConfig ?: throw CameraException(
            CameraErrorCode.OPERATION_NOT_ALLOWED,
            "No recording in progress"
        )
        
        val duration = System.currentTimeMillis() - recordStartTime
        val outputPath = config.outputPath
        
        try {
            // 停止MediaRecorder
            mediaRecorder?.stop()
            releaseMediaRecorder()
            
            // 重新锁定相机
            camera?.reconnect()
            
            threadManager.runOnMainThread {
                recordCallback?.onRecordStopped(outputPath, duration)
            }
            
            currentRecordConfig = null
            logInfo("Recording stopped, duration: ${duration}ms")
            
        } catch (e: Exception) {
            releaseMediaRecorder()
            
            try {
                camera?.reconnect()
            } catch (ex: IOException) {
                logError("Failed to reconnect camera: ${ex.message}")
            }
            
            val error = errorHandler.handleException(e, "stopRecording")
            threadManager.runOnMainThread {
                recordCallback?.onRecordError(error.errorCode, error.message ?: "")
            }
        }
    }
    
    /**
     * 设置闪光灯模式
     */
    override fun setFlashMode(mode: FlashMode) {
        currentFlashMode = mode
        updateCameraParameters()
    }
    
    /**
     * 设置对焦模式
     */
    override fun setFocusMode(mode: FocusMode) {
        currentFocusMode = mode
        updateCameraParameters()
    }
    
    /**
     * 设置缩放比例
     */
    override fun setZoomRatio(ratio: Float) {
        currentZoomRatio = ratio
        updateCameraParameters()
    }
    
    /**
     * 设置曝光补偿
     */
    override fun setExposureCompensation(value: Int) {
        currentExposureCompensation = value
        updateCameraParameters()
    }
    
    /**
     * 设置预览分辨率
     */
    override fun setPreviewResolution(size: Size?, applyNow: Boolean) {
        logInfo("Setting preview resolution: ${size?.width}x${size?.height}, applyNow: $applyNow")
        customPreviewSize = size
        
        if (applyNow && camera != null) {
            // 立即重启预览以应用新分辨率
            restartPreview()
        }
    }
    
    /**
     * 设置拍照分辨率
     */
    override fun setCaptureResolution(size: Size?, applyNow: Boolean) {
        logInfo("Setting capture resolution: ${size?.width}x${size?.height}, applyNow: $applyNow")
        customCaptureSize = size
        
        if (applyNow && camera != null) {
            // 立即应用新的拍照尺寸
            updateCameraParameters()
        }
    }
    
    /**
     * 设置录像分辨率
     */
    override fun setVideoResolution(size: Size?) {
        logInfo("Setting video resolution: ${size?.width}x${size?.height}")
        customVideoSize = size
        // 录像时会使用此设置
    }
    
    /**
     * 设置预览帧率
     */
    override fun setPreviewFrameRate(fpsRange: android.util.Range<Int>?) {
        logInfo("Setting preview frame rate: $fpsRange")
        customPreviewFrameRate = fpsRange
        updateCameraParameters()
    }
    
    /**
     * 设置录像帧率
     */
    override fun setVideoFrameRate(fps: Int?) {
        logInfo("Setting video frame rate: $fps")
        customVideoFrameRate = fps
        // 录像时会使用此设置
    }
    
    /**
     * 重启预览
     */
    private fun restartPreview() {
        logInfo("Restarting preview to apply new resolution")
        
        val cam = camera ?: run {
            logError("Camera is null, cannot restart preview")
            return
        }
        
        val surface = previewSurface ?: run {
            logError("Preview surface is null, cannot restart preview")
            return
        }
        
        try {
            // 停止当前预览
            cam.stopPreview()
            
            // 获取相机参数
            val parameters = cam.parameters
            
            // 设置新的预览尺寸
            val finalSize = selectPreviewSize(parameters, null)
            parameters.setPreviewSize(finalSize.width, finalSize.height)
            logInfo("Restarting preview with size: ${finalSize.width}x${finalSize.height}")
            
            // 应用参数
            applyDefaultParameters(parameters)
            cam.parameters = parameters
            
            // 重新开始预览
            cam.startPreview()
            
            threadManager.runOnMainThread {
                previewCallback?.onPreviewStarted()
            }
            
        } catch (e: Exception) {
            logError("Error restarting preview: ${e.message}")
            val error = errorHandler.handleException(e, "restartPreview")
            threadManager.runOnMainThread {
                cameraStateCallback?.onError(error.errorCode, error.message ?: "")
            }
        }
    }
    
    /**
     * 更新相机参数
     */
    private fun updateCameraParameters() {
        val cam = camera ?: return
        
        try {
            val parameters = cam.parameters
            applyDefaultParameters(parameters)
            cam.parameters = parameters
        } catch (e: Exception) {
            logError("Error updating camera parameters: ${e.message}")
        }
    }
    
    /**
     * 应用默认参数
     */
    private fun applyDefaultParameters(parameters: Camera.Parameters) {
        // 对焦模式
        val focusMode = convertFocusMode(currentFocusMode)
        if (parameters.supportedFocusModes?.contains(focusMode) == true) {
            parameters.focusMode = focusMode
        }
        
        // 闪光灯模式
        val flashMode = convertFlashMode(currentFlashMode)
        if (parameters.supportedFlashModes?.contains(flashMode) == true) {
            parameters.flashMode = flashMode
        }
        
        // 缩放
        if (parameters.isZoomSupported && currentZoomRatio != 1.0f) {
            val maxZoom = parameters.maxZoom
            val zoom = ((currentZoomRatio - 1.0f) * maxZoom).toInt().coerceIn(0, maxZoom)
            parameters.zoom = zoom
        }
        
        // 曝光补偿
        val minExposure = parameters.minExposureCompensation
        val maxExposure = parameters.maxExposureCompensation
        if (currentExposureCompensation != 0) {
            parameters.exposureCompensation = currentExposureCompensation.coerceIn(minExposure, maxExposure)
        }
        
        // 帧率设置
        if (customPreviewFrameRate != null) {
            val fpsRange = intArrayOf(
                customPreviewFrameRate!!.lower * 1000,
                customPreviewFrameRate!!.upper * 1000
            )
            if (parameters.supportedPreviewFpsRange?.any { 
                it[0] == fpsRange[0] && it[1] == fpsRange[1] 
            } == true) {
                parameters.setPreviewFpsRange(fpsRange[0], fpsRange[1])
            }
        }
    }
    
    /**
     * 选择预览尺寸
     */
    private fun selectPreviewSize(parameters: Camera.Parameters, previewSize: Size?): Size {
        val supportedSizes = parameters.supportedPreviewSizes?.map { 
            Size(it.width, it.height) 
        } ?: emptyList()
        
        return when {
            previewSize != null && supportedSizes.contains(previewSize) -> previewSize
            customPreviewSize != null && supportedSizes.contains(customPreviewSize) -> customPreviewSize!!
            else -> CameraUtils.chooseOptimalPreviewSize(
                supportedSizes,
                MAX_PREVIEW_WIDTH,
                MAX_PREVIEW_HEIGHT
            )
        }
    }
    
    /**
     * 选择拍照尺寸
     */
    private fun selectCaptureSize(parameters: Camera.Parameters): Size {
        val supportedSizes = parameters.supportedPictureSizes?.map { 
            Size(it.width, it.height) 
        } ?: emptyList()
        
        return when {
            customCaptureSize != null && supportedSizes.contains(customCaptureSize) -> customCaptureSize!!
            else -> supportedSizes.maxByOrNull { it.width * it.height } ?: Size(1920, 1080)
        }
    }
    
    /**
     * 查找相机ID
     */
    private fun findCameraId(facing: CameraFacing): Int {
        val numberOfCameras = Camera.getNumberOfCameras()
        val cameraInfo = Camera.CameraInfo()
        
        for (i in 0 until numberOfCameras) {
            Camera.getCameraInfo(i, cameraInfo)
            if (facing == CameraFacing.BACK && cameraInfo.facing == Camera.CameraInfo.CAMERA_FACING_BACK) {
                return i
            } else if (facing == CameraFacing.FRONT && cameraInfo.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
                return i
            }
        }
        
        return -1
    }
    
    /**
     * 设置相机显示方向
     */
    private fun setCameraDisplayOrientation(cameraId: Int) {
        val info = Camera.CameraInfo()
        Camera.getCameraInfo(cameraId, info)
        
        val rotation = 0 // TODO: Get actual display rotation
        var degrees = 0
        when (rotation) {
            Surface.ROTATION_0 -> degrees = 0
            Surface.ROTATION_90 -> degrees = 90
            Surface.ROTATION_180 -> degrees = 180
            Surface.ROTATION_270 -> degrees = 270
        }
        
        val result = if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
            (360 - (info.orientation + degrees) % 360) % 360
        } else {
            (info.orientation - degrees + 360) % 360
        }
        
        camera?.setDisplayOrientation(result)
    }
    
    /**
     * 计算拍照旋转角度
     */
    private fun calculatePictureRotation(): Int {
        val info = Camera.CameraInfo()
        Camera.getCameraInfo(currentCameraId, info)
        
        val rotation = 0 // TODO: Get actual display rotation
        var degrees = 0
        when (rotation) {
            Surface.ROTATION_0 -> degrees = 0
            Surface.ROTATION_90 -> degrees = 90
            Surface.ROTATION_180 -> degrees = 180
            Surface.ROTATION_270 -> degrees = 270
        }
        
        return if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
            (360 - (info.orientation + degrees) % 360) % 360
        } else {
            (info.orientation - degrees + 360) % 360
        }
    }
    
    /**
     * 创建MediaRecorder
     */
    private fun createMediaRecorder(cam: Camera, config: RecordConfig, videoSize: Size?): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }.apply {
            // 设置相机
            setCamera(cam)
            
            // 设置音频源
            if (config.enableAudio) {
                setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
            }
            
            // 设置视频源
            setVideoSource(MediaRecorder.VideoSource.CAMERA)
            
            // 设置输出格式
            setOutputFormat(config.outputFormat)
            
            // 设置输出文件
            setOutputFile(config.outputPath)
            
            // 设置视频编码器
            setVideoEncoder(config.videoEncoder)
            
            // 设置音频编码器
            if (config.enableAudio) {
                setAudioEncoder(config.audioEncoder)
            }
            
            // 设置视频尺寸
            val actualVideoSize = videoSize ?: Size(1920, 1080)
            setVideoSize(actualVideoSize.width, actualVideoSize.height)
            
            // 设置视频帧率，优先使用自定义帧率
            val frameRate = customVideoFrameRate ?: config.videoFrameRate
            setVideoFrameRate(frameRate)
            
            // 设置视频码率
            setVideoEncodingBitRate(config.videoBitRate)
            
            // 设置音频参数
            if (config.enableAudio) {
                setAudioEncodingBitRate(config.audioBitRate)
                setAudioSamplingRate(config.audioSampleRate)
            }
            
            // 设置最大时长
            if (config.maxDuration > 0) {
                setMaxDuration(config.maxDuration.toInt())
            }
            
            // 设置最大文件大小
            if (config.maxFileSize > 0) {
                setMaxFileSize(config.maxFileSize)
            }
            
            // 设置视频旋转
            val rotation = calculatePictureRotation()
            setOrientationHint(rotation)
        }
    }
    
    /**
     * 释放MediaRecorder
     */
    private fun releaseMediaRecorder() {
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
            mediaRecorder = null
        } catch (e: Exception) {
            logError("Error releasing MediaRecorder: ${e.message}")
        }
    }
    
    /**
     * 转换闪光灯模式
     */
    private fun convertFlashMode(mode: FlashMode): String {
        return when (mode) {
            FlashMode.OFF -> Camera.Parameters.FLASH_MODE_OFF
            FlashMode.ON -> Camera.Parameters.FLASH_MODE_ON
            FlashMode.AUTO -> Camera.Parameters.FLASH_MODE_AUTO
            FlashMode.TORCH -> Camera.Parameters.FLASH_MODE_TORCH
            FlashMode.RED_EYE -> Camera.Parameters.FLASH_MODE_RED_EYE
        }
    }
    
    /**
     * 转换对焦模式
     */
    private fun convertFocusMode(mode: FocusMode): String {
        return when (mode) {
            FocusMode.AUTO -> Camera.Parameters.FOCUS_MODE_AUTO
            FocusMode.CONTINUOUS_PICTURE -> Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            FocusMode.CONTINUOUS_VIDEO -> Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
            FocusMode.MACRO -> Camera.Parameters.FOCUS_MODE_MACRO
            FocusMode.OFF -> Camera.Parameters.FOCUS_MODE_FIXED
        }
    }
    
    private fun logInfo(message: String) {
        if (enableLog) {
            Log.i(TAG, message)
        }
    }
    
    private fun logError(message: String) {
        if (enableLog) {
            Log.e(TAG, message)
        }
    }
}
