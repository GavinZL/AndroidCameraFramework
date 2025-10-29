package com.camera.framework.engine

import android.content.Context
import android.hardware.camera2.*
import android.hardware.camera2.params.MeteringRectangle
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import com.camera.framework.callback.*
import com.camera.framework.config.ConfigManager
import com.camera.framework.error.CameraErrorCode
import com.camera.framework.error.CameraException
import com.camera.framework.error.ErrorHandler
import com.camera.framework.model.*
import com.camera.framework.thread.ThreadManager
import com.camera.framework.utils.CameraUtils
import java.io.File
import java.io.FileOutputStream

/**
 * Camera2引擎实现
 * 封装Camera2 API的具体调用逻辑
 */
class Camera2Engine(
    private val context: Context,
    private val configManager: ConfigManager,
    private val errorHandler: ErrorHandler,
    private val threadManager: ThreadManager
) {
    companion object {
        private const val TAG = "Camera2Engine"
        private const val MAX_PREVIEW_WIDTH = 1920
        private const val MAX_PREVIEW_HEIGHT = 1080
        private const val IMAGE_READER_MAX_IMAGES = 2
    }
    
    /** 是否启用日志 */
    var enableLog: Boolean = false
    
    /** 系统CameraManager */
    private val cameraManager: android.hardware.camera2.CameraManager by lazy {
        context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
    }
    
    /** 当前相机设备 */
    private var cameraDevice: CameraDevice? = null
    
    /** 当前相机ID */
    private var currentCameraId: String? = null
    
    /** 当前捕获会话 */
    private var captureSession: CameraCaptureSession? = null
    
    /** 预览请求构建器 */
    private var previewRequestBuilder: CaptureRequest.Builder? = null
    
    /** 拍照ImageReader */
    private var imageReader: ImageReader? = null
    
    /** 预览Surface */
    private var previewSurface: Surface? = null
    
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
    
    /**
     * 设置回调
     */
    fun setCameraStateCallback(callback: CameraStateCallback?) {
        this.cameraStateCallback = callback
    }
    
    fun setPreviewCallback(callback: PreviewCallback?) {
        this.previewCallback = callback
    }
    
    fun setCaptureCallback(callback: CaptureCallback?) {
        this.captureCallback = callback
    }
    
    fun setRecordCallback(callback: RecordCallback?) {
        this.recordCallback = callback
    }
    
    fun setFocusCallback(callback: FocusCallback?) {
        this.focusCallback = callback
    }
    
    /**
     * 打开相机
     */
    fun openCamera(facing: CameraFacing) {
        logInfo("Opening camera: $facing")
        
        val cameraId = configManager.findCameraId(facing)
            ?: throw CameraException(
                CameraErrorCode.CAMERA_ID_NOT_FOUND,
                "No camera found for facing: $facing"
            )
        
        currentCameraId = cameraId
        
        try {
            cameraManager.openCamera(cameraId, deviceStateCallback, threadManager.getCameraHandler())
        } catch (e: SecurityException) {
            throw errorHandler.handleException(e, "openCamera")
        } catch (e: Exception) {
            throw errorHandler.handleException(e, "openCamera")
        }
    }
    
    /**
     * 关闭相机
     */
    fun closeCamera() {
        logInfo("Closing camera")
        
        try {
            // 释放录制资源
            releaseMediaRecorder()
            
            captureSession?.close()
            captureSession = null
            
            cameraDevice?.close()
            cameraDevice = null
            
            imageReader?.close()
            imageReader = null
            
            previewSurface = null
            previewRequestBuilder = null
            currentCameraId = null
            currentRecordConfig = null
            
            logInfo("Camera closed")
        } catch (e: Exception) {
            logError("Error closing camera: ${e.message}")
        }
    }
    
    /**
     * 开始预览
     */
    fun startPreview(surface: Surface, previewSize: Size?) {
        logInfo("Starting preview")
        
        val device = cameraDevice ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera device is null"
        )
        
        val cameraId = currentCameraId ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera ID is null"
        )
        
        previewSurface = surface
        
        // 验证和选择预览尺寸
        val finalSize = if (previewSize != null) {
            configManager.validatePreviewSize(cameraId, previewSize)
        } else {
            val capabilities = configManager.getCameraCapabilities(cameraId)
            CameraUtils.chooseOptimalPreviewSize(
                capabilities.supportedPreviewResolutions,
                MAX_PREVIEW_WIDTH,
                MAX_PREVIEW_HEIGHT
            )
        }
        
        logInfo("Selected preview size: ${finalSize.width}x${finalSize.height}")
        
        try {
            // 预先创建 ImageReader 用于拍照
            val captureSize = configManager.validateCaptureSize(cameraId, null)
            if (imageReader == null || imageReader?.width != captureSize.width) {
                imageReader?.close()
                imageReader = ImageReader.newInstance(
                    captureSize.width,
                    captureSize.height,
                    android.graphics.ImageFormat.JPEG,
                    IMAGE_READER_MAX_IMAGES
                ).apply {
                    setOnImageAvailableListener(imageAvailableListener, threadManager.getCallbackHandler())
                }
                logInfo("Created ImageReader: ${captureSize.width}x${captureSize.height}")
            }
            
            // 创建预览请求
            previewRequestBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                applyDefaultParameters(this, cameraId)
            }
            
            // 创建捕获会话，同时包含预览和拍照的 surface
            val surfaces = mutableListOf(surface)
            imageReader?.surface?.let { surfaces.add(it) }
            
            device.createCaptureSession(
                surfaces,
                sessionStateCallback,
                threadManager.getCameraHandler()
            )
        } catch (e: Exception) {
            throw errorHandler.handleException(e, "startPreview")
        }
    }
    
    /**
     * 停止预览
     */
    fun stopPreview() {
        logInfo("Stopping preview")
        
        try {
            captureSession?.stopRepeating()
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
    fun takePicture(config: CaptureConfig) {
        logInfo("Taking picture")
        
        val device = cameraDevice ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera device is null"
        )
        
        val cameraId = currentCameraId ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera ID is null"
        )
        
        val session = captureSession ?: throw CameraException(
            CameraErrorCode.CONFIGURE_FAILED,
            "Capture session is null"
        )
        
        val reader = imageReader ?: throw CameraException(
            CameraErrorCode.CONFIGURE_FAILED,
            "ImageReader is null, preview not started"
        )
        
        threadManager.runOnMainThread {
            captureCallback?.onCaptureStarted()
        }
        
        try {
            val captureBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                applyDefaultParameters(this, cameraId)
                
                // 设置JPEG质量
                if (config.imageFormat == android.graphics.ImageFormat.JPEG) {
                    set(CaptureRequest.JPEG_QUALITY, config.imageQuality.toByte())
                }
                
                // 设置JPEG方向
                val characteristics = configManager.getCameraCharacteristics(cameraId)
                val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
                val facing = configManager.getCameraCapabilities(cameraId).cameraFacing
                val rotation = CameraUtils.calculateJpegOrientation(
                    sensorOrientation,
                    0, // TODO: Get actual display rotation
                    facing == CameraFacing.FRONT
                )
                set(CaptureRequest.JPEG_ORIENTATION, rotation)
            }
            
            // 执行拍照
            session.capture(captureBuilder.build(), captureCaptureCallback, threadManager.getCallbackHandler())
            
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
    fun startRecording(config: RecordConfig) {
        logInfo("Starting recording: ${config.outputPath}")
        
        val device = cameraDevice ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera device is null"
        )
        
        val cameraId = currentCameraId ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera ID is null"
        )
        
        val surface = previewSurface ?: throw CameraException(
            CameraErrorCode.CONFIGURE_FAILED,
            "Preview surface is null"
        )
        
        currentRecordConfig = config
        
        try {
            // 验证视频尺寸
            val videoSize = configManager.validateVideoSize(cameraId, config.videoSize)
            logInfo("Video size: ${videoSize.width}x${videoSize.height}")
            
            // 创建MediaRecorder
            mediaRecorder = createMediaRecorder(config, videoSize)
            
            // 准备MediaRecorder
            mediaRecorder?.prepare()
            
            // 重新创建capture session，包含预览和录制surface
            val recordSurface = mediaRecorder?.surface ?: throw CameraException(
                CameraErrorCode.CONFIGURE_FAILED,
                "MediaRecorder surface is null"
            )
            
            val surfaces = mutableListOf(surface, recordSurface)
            
            // 创建录制请求
            val recordRequestBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                addTarget(surface)
                addTarget(recordSurface)
                applyDefaultParameters(this, cameraId)
            }
            
            // 配置session
            device.createCaptureSession(
                surfaces,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        try {
                            session.setRepeatingRequest(
                                recordRequestBuilder.build(),
                                null,
                                threadManager.getCallbackHandler()
                            )
                            
                            // 开始录制
                            mediaRecorder?.start()
                            recordStartTime = System.currentTimeMillis()
                            
                            threadManager.runOnMainThread {
                                recordCallback?.onRecordStarted(config.outputPath)
                            }
                            
                            logInfo("Recording started")
                        } catch (e: Exception) {
                            logError("Failed to start recording: ${e.message}")
                            releaseMediaRecorder()
                            val error = errorHandler.handleException(e, "startRecording")
                            threadManager.runOnMainThread {
                                recordCallback?.onRecordError(error.errorCode, error.message ?: "")
                            }
                        }
                    }
                    
                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        logError("Record session configuration failed")
                        releaseMediaRecorder()
                        threadManager.runOnMainThread {
                            recordCallback?.onRecordError(
                                CameraErrorCode.CONFIGURE_FAILED,
                                "Failed to configure record session"
                            )
                        }
                    }
                },
                threadManager.getCameraHandler()
            )
            
        } catch (e: Exception) {
            releaseMediaRecorder()
            throw errorHandler.handleException(e, "startRecording")
        }
    }
    
    /**
     * 停止录制
     */
    fun stopRecording() {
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
            
            // 重启预览
            previewSurface?.let { surface ->
                val device = cameraDevice
                val cameraId = currentCameraId
                if (device != null && cameraId != null) {
                    // 重新创建预览session
                    val surfaces = mutableListOf(surface)
                    imageReader?.surface?.let { surfaces.add(it) }
                    
                    previewRequestBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(surface)
                        applyDefaultParameters(this, cameraId)
                    }
                    
                    device.createCaptureSession(
                        surfaces,
                        sessionStateCallback,
                        threadManager.getCameraHandler()
                    )
                }
            }
            
            threadManager.runOnMainThread {
                recordCallback?.onRecordStopped(outputPath, duration)
            }
            
            logInfo("Recording stopped, duration: ${duration}ms")
            
        } catch (e: Exception) {
            releaseMediaRecorder()
            val error = errorHandler.handleException(e, "stopRecording")
            threadManager.runOnMainThread {
                recordCallback?.onRecordError(error.errorCode, error.message ?: "")
            }
        }
        
        currentRecordConfig = null
    }
    
    /**
     * 创建MediaRecorder
     */
    private fun createMediaRecorder(config: RecordConfig, videoSize: Size): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }.apply {
            // 设置音频源
            if (config.enableAudio) {
                setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            
            // 设置视频源
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            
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
            setVideoSize(videoSize.width, videoSize.height)
            
            // 设置视频帧率
            setVideoFrameRate(config.videoFrameRate)
            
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
            val cameraId = currentCameraId ?: ""
            val characteristics = configManager.getCameraCharacteristics(cameraId)
            val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
            val facing = configManager.getCameraCapabilities(cameraId).cameraFacing
            val rotation = CameraUtils.calculateJpegOrientation(
                sensorOrientation,
                0, // TODO: Get actual display rotation
                facing == CameraFacing.FRONT
            )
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
     * 应用默认参数
     */
    private fun applyDefaultParameters(builder: CaptureRequest.Builder, cameraId: String) {
        // 自动对焦
        builder.set(
            CaptureRequest.CONTROL_AF_MODE,
            convertFocusMode(currentFocusMode)
        )
        
        // 自动曝光
        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
        
        // 自动白平衡
        builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
        
        // 闪光灯
        builder.set(
            CaptureRequest.FLASH_MODE,
            convertFlashMode(currentFlashMode)
        )
        
        // 缩放
        if (currentZoomRatio != 1.0f) {
            val characteristics = configManager.getCameraCharacteristics(cameraId)
            val activeArray = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            if (activeArray != null) {
                val cropRegion = CameraUtils.calculateZoomCropRegion(currentZoomRatio, activeArray)
                builder.set(CaptureRequest.SCALER_CROP_REGION, cropRegion)
            }
        }
        
        // 曝光补偿
        if (currentExposureCompensation != 0) {
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, currentExposureCompensation)
        }
    }
    
    /**
     * 设置闪光灯模式
     */
    fun setFlashMode(mode: FlashMode) {
        currentFlashMode = mode
        updatePreviewRequest()
    }
    
    /**
     * 设置对焦模式
     */
    fun setFocusMode(mode: FocusMode) {
        currentFocusMode = mode
        updatePreviewRequest()
    }
    
    /**
     * 设置缩放
     */
    fun setZoomRatio(ratio: Float) {
        val cameraId = currentCameraId ?: return
        currentZoomRatio = configManager.validateZoomRatio(cameraId, ratio)
        updatePreviewRequest()
    }
    
    /**
     * 设置曝光补偿
     */
    fun setExposureCompensation(value: Int) {
        val cameraId = currentCameraId ?: return
        currentExposureCompensation = configManager.validateExposureCompensation(cameraId, value)
        updatePreviewRequest()
    }
    
    /**
     * 更新预览请求
     */
    private fun updatePreviewRequest() {
        val builder = previewRequestBuilder ?: return
        val session = captureSession ?: return
        val cameraId = currentCameraId ?: return
        
        try {
            applyDefaultParameters(builder, cameraId)
            session.setRepeatingRequest(builder.build(), null, threadManager.getCallbackHandler())
        } catch (e: Exception) {
            logError("Error updating preview request: ${e.message}")
        }
    }
    
    /**
     * 转换闪光灯模式
     */
    private fun convertFlashMode(mode: FlashMode): Int {
        return when (mode) {
            FlashMode.OFF -> CaptureRequest.FLASH_MODE_OFF
            FlashMode.ON -> CaptureRequest.FLASH_MODE_SINGLE
            FlashMode.AUTO -> CaptureRequest.FLASH_MODE_OFF // AUTO通过AE控制
            FlashMode.TORCH -> CaptureRequest.FLASH_MODE_TORCH
            FlashMode.RED_EYE -> CaptureRequest.FLASH_MODE_OFF
        }
    }
    
    /**
     * 转换对焦模式
     */
    private fun convertFocusMode(mode: FocusMode): Int {
        return when (mode) {
            FocusMode.AUTO -> CaptureRequest.CONTROL_AF_MODE_AUTO
            FocusMode.CONTINUOUS_PICTURE -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            FocusMode.CONTINUOUS_VIDEO -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            FocusMode.MACRO -> CaptureRequest.CONTROL_AF_MODE_MACRO
            FocusMode.OFF -> CaptureRequest.CONTROL_AF_MODE_OFF
        }
    }
    
    /**
     * CameraDevice状态回调
     */
    private val deviceStateCallback = object : CameraDevice.StateCallback() {
        override fun onOpened(camera: CameraDevice) {
            logInfo("Camera device opened")
            cameraDevice = camera
            threadManager.runOnMainThread {
                cameraStateCallback?.onOpened(currentCameraId ?: "")
            }
        }
        
        override fun onDisconnected(camera: CameraDevice) {
            logInfo("Camera device disconnected")
            camera.close()
            cameraDevice = null
            threadManager.runOnMainThread {
                cameraStateCallback?.onDisconnected(currentCameraId ?: "")
            }
        }
        
        override fun onError(camera: CameraDevice, error: Int) {
            logError("Camera device error: $error")
            camera.close()
            cameraDevice = null
            
            val errorCode = when (error) {
                ERROR_CAMERA_IN_USE -> CameraErrorCode.CAMERA_IN_USE
                ERROR_MAX_CAMERAS_IN_USE -> CameraErrorCode.MAX_CAMERAS_IN_USE
                ERROR_CAMERA_DISABLED -> CameraErrorCode.CAMERA_DISABLED
                ERROR_CAMERA_DEVICE -> CameraErrorCode.CAMERA_ERROR
                ERROR_CAMERA_SERVICE -> CameraErrorCode.SYSTEM_SERVICE_ERROR
                else -> CameraErrorCode.CAMERA_ERROR
            }
            
            threadManager.runOnMainThread {
                cameraStateCallback?.onError(errorCode, "Camera device error: $error")
            }
        }
    }
    
    /**
     * CaptureSession状态回调
     */
    private val sessionStateCallback = object : CameraCaptureSession.StateCallback() {
        override fun onConfigured(session: CameraCaptureSession) {
            logInfo("Capture session configured")
            captureSession = session
            
            try {
                val builder = previewRequestBuilder ?: return
                session.setRepeatingRequest(builder.build(), null, threadManager.getCallbackHandler())
                
                threadManager.runOnMainThread {
                    previewCallback?.onPreviewStarted()
                }
            } catch (e: Exception) {
                logError("Error starting repeating request: ${e.message}")
            }
        }
        
        override fun onConfigureFailed(session: CameraCaptureSession) {
            logError("Capture session configure failed")
            threadManager.runOnMainThread {
                cameraStateCallback?.onError(
                    CameraErrorCode.CONFIGURE_FAILED,
                    "Failed to configure capture session"
                )
            }
        }
    }
    
    /**
     * 拍照捕获回调
     */
    private val captureCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            logInfo("Capture completed")
        }
    }
    
    /**
     * ImageReader可用监听器
     */
    private val imageAvailableListener = ImageReader.OnImageAvailableListener { reader ->
        threadManager.runOnIOThread {
            try {
                val image = reader.acquireNextImage()
                
                // 获取图片数据
                val buffer = image.planes[0].buffer
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                
                val imageData = ImageData(
                    data = bytes,
                    width = image.width,
                    height = image.height,
                    format = image.format,
                    timestamp = image.timestamp
                )
                
                image.close()
                
                threadManager.runOnMainThread {
                    captureCallback?.onCaptureCompleted(imageData)
                }
                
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
