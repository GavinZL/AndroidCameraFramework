package com.camera.framework.core

import android.content.Context
import android.util.Log
import android.util.Size
import com.camera.framework.capability.CaptureController
import com.camera.framework.capability.PreviewController
import com.camera.framework.capability.RecordController
import com.camera.framework.callback.*
import com.camera.framework.config.ConfigManager
import com.camera.framework.engine.CameraEngineFactory
import com.camera.framework.engine.ICameraEngine
import com.camera.framework.error.CameraErrorCode
import com.camera.framework.error.CameraException
import com.camera.framework.error.ErrorHandler
import com.camera.framework.model.*
import com.camera.framework.state.CameraState
import com.camera.framework.state.StateManager
import com.camera.framework.state.StateOperation
import com.camera.framework.thread.ThreadManager

/**
 * 相机管理器 - 统一API入口
 * 职责：
 * - 相机生命周期管理（初始化、打开、关闭、释放）
 * - 引擎选择和切换
 * - 协调各个Controller的工作
 */
class CameraManager(private val context: Context) {
    
    companion object {
        private const val TAG = "CameraManager"
    }
    
    /** 基础组件 */
    private val stateManager = StateManager()
    private val errorHandler = ErrorHandler()
    private val threadManager = ThreadManager()
    private val configManager = ConfigManager(context)
    
    /** 能力层控制器 */
    private val previewController = PreviewController(stateManager, errorHandler, configManager, threadManager)
    private val captureController = CaptureController(stateManager, errorHandler, configManager, threadManager)
    private val recordController = RecordController(stateManager, errorHandler, configManager, threadManager)
    
    /** 引擎（使用接口，支持Camera1和Camera2） */
    private var cameraEngine: ICameraEngine? = null
    
    /** 配置 */
    private var cameraConfig: CameraConfig = CameraConfig()
    
    /** 当前相机朝向 */
    private var currentFacing: CameraFacing = CameraFacing.BACK
    
    /** 回调接口 */
    private var cameraStateCallback: CameraStateCallback? = null
    private var previewCallback: PreviewCallback? = null
    private var captureCallback: CaptureCallback? = null
    private var recordCallback: RecordCallback? = null
    private var focusCallback: FocusCallback? = null
    
    /** 是否启用日志 */
    var enableLog: Boolean
        get() = cameraConfig.enableLog
        set(value) {
            cameraConfig = cameraConfig.copy(enableLog = value)
            stateManager.enableLog = value
            errorHandler.enableLog = value
            threadManager.enableLog = value
            configManager.enableLog = value
            cameraEngine?.enableLog = value
            
            // 设置Controller日志
            previewController.enableLog = value
            captureController.enableLog = value
            recordController.enableLog = value
        }
    
    /**
     * 初始化相机管理器
     */
    fun initialize(config: CameraConfig = CameraConfig()) {
        logInfo("Initializing CameraManager")
        
        if (!stateManager.canExecute(StateOperation.INITIALIZE)) {
            throw CameraException(
                CameraErrorCode.ILLEGAL_STATE_TRANSITION,
                "Cannot initialize in current state: ${stateManager.getCurrentState()}"
            )
        }
        
        this.cameraConfig = config
        this.currentFacing = config.cameraFacing
        
        // 设置日志
        enableLog = config.enableLog
        
        // 初始化线程管理器
        threadManager.initialize()
        
        // 使用工厂创建引擎（根据配置和设备能力选择Camera1或Camera2）
        cameraEngine = CameraEngineFactory.createEngine(
            context,
            config.preferCamera2,
            configManager,
            errorHandler,
            threadManager,
            config.enableLog
        )
        
        // 检查设备是否有相机硬件
        if (cameraEngine == null) {
            logError("No camera hardware available on this device")
            stateManager.transitionTo(CameraState.ERROR)
            throw CameraException(
                CameraErrorCode.CAMERA_NOT_AVAILABLE,
                "This device does not have camera hardware"
            )
        }
        
        // 设置引擎回调
        cameraEngine?.apply {
            setCameraStateCallback(internalCameraStateCallback)
            setPreviewCallback(internalPreviewCallback)
            setCaptureCallback(internalCaptureCallback)
            setRecordCallback(internalRecordCallback)
        }
        
        // 设置Controller回调
        previewController.setPreviewCallback(previewCallback)
        captureController.setCaptureCallback(captureCallback)
        recordController.setRecordCallback(recordCallback)
        
        // 转换状态
        stateManager.transitionTo(CameraState.INITIALIZED)
        
        logInfo("CameraManager initialized")
    }
    
    /**
     * 打开相机
     */
    fun openCamera(facing: CameraFacing = currentFacing) {
        logInfo("Opening camera: $facing")
        
        if (!stateManager.canExecute(StateOperation.OPEN_CAMERA)) {
            throw CameraException(
                CameraErrorCode.OPERATION_NOT_ALLOWED,
                "Cannot open camera in current state: ${stateManager.getCurrentState()}"
            )
        }
        
        currentFacing = facing
        
        threadManager.runOnCameraThread {
            try {
                stateManager.transitionTo(CameraState.OPENING)
                cameraEngine?.openCamera(facing)
            } catch (e: Exception) {
                val error = errorHandler.handleException(e, "openCamera")
                stateManager.transitionTo(CameraState.ERROR)
                threadManager.runOnMainThread {
                    cameraStateCallback?.onError(error.errorCode, error.message ?: "")
                }
            }
        }
    }
    
    /**
     * 关闭相机
     */
    fun closeCamera() {
        logInfo("Closing camera")
        
        if (!stateManager.canExecute(StateOperation.CLOSE_CAMERA)) {
            logError("Cannot close camera in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                stateManager.transitionTo(CameraState.CLOSING)
                cameraEngine?.closeCamera()
                stateManager.transitionTo(CameraState.INITIALIZED)
                
                threadManager.runOnMainThread {
                    cameraStateCallback?.onClosed("")
                }
            } catch (e: Exception) {
                logError("Error closing camera: ${e.message}")
            }
        }
    }
    
    /**
     * 切换摄像头
     */
    fun switchCamera() {
        logInfo("Switching camera")
        
        val newFacing = if (currentFacing == CameraFacing.BACK) {
            CameraFacing.FRONT
        } else {
            CameraFacing.BACK
        }
        
        threadManager.runOnCameraThread {
            try {
                // 停止预览
                if (stateManager.getCurrentState() == CameraState.PREVIEWING) {
                    cameraEngine?.stopPreview()
                }
                
                // 关闭当前相机
                cameraEngine?.closeCamera()
                
                // 打开新相机
                currentFacing = newFacing
                cameraEngine?.openCamera(newFacing)
            } catch (e: Exception) {
                val error = errorHandler.handleException(e, "switchCamera")
                threadManager.runOnMainThread {
                    cameraStateCallback?.onError(error.errorCode, error.message ?: "")
                }
            }
        }
    }
    
    /**
     * 开始预览
     */
    fun startPreview(config: PreviewConfig) {
        logInfo("Starting preview")
        
        val engine = cameraEngine ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera engine is null"
        )
        
        // 委托给PreviewController
        previewController.startPreview(engine, config)
        stateManager.transitionTo(CameraState.PREVIEWING)
    }
    
    /**
     * 停止预览
     */
    fun stopPreview() {
        logInfo("Stopping preview")
        
        val engine = cameraEngine ?: return
        
        // 委托给PreviewController
        previewController.stopPreview(engine)
        stateManager.transitionTo(CameraState.OPENED)
    }
    
    /**
     * 拍照
     */
    fun takePicture(config: CaptureConfig = CaptureConfig()) {
        logInfo("Taking picture")
        
        val engine = cameraEngine ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera engine is null"
        )
        
        // 委托给CaptureController
        captureController.takePicture(engine, config)
    }
    
    /**
     * 开始录制
     */
    fun startRecording(config: RecordConfig) {
        logInfo("Starting recording: ${config.outputPath}")
        
        val engine = cameraEngine ?: throw CameraException(
            CameraErrorCode.CAMERA_NOT_OPENED,
            "Camera engine is null"
        )
        
        // 委托给RecordController
        recordController.startRecording(engine, config)
    }
    
    /**
     * 停止录制
     */
    fun stopRecording() {
        logInfo("Stopping recording")
        
        val engine = cameraEngine ?: return
        
        // 委托给RecordController
        recordController.stopRecording(engine)
    }
    
    /**
     * 设置闪光灯模式
     */
    fun setFlashMode(mode: FlashMode) {
        logInfo("Setting flash mode: $mode")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setFlashMode(mode)
            } catch (e: Exception) {
                logError("Error setting flash mode: ${e.message}")
            }
        }
    }
    
    /**
     * 设置对焦模式
     */
    fun setFocusMode(mode: FocusMode) {
        logInfo("Setting focus mode: $mode")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setFocusMode(mode)
            } catch (e: Exception) {
                logError("Error setting focus mode: ${e.message}")
            }
        }
    }
    
    /**
     * 设置缩放比例
     */
    fun setZoomRatio(ratio: Float) {
        logInfo("Setting zoom ratio: $ratio")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setZoomRatio(ratio)
            } catch (e: Exception) {
                logError("Error setting zoom ratio: ${e.message}")
            }
        }
    }
    
    /**
     * 设置曝光补偿
     */
    fun setExposureCompensation(value: Int) {
        logInfo("Setting exposure compensation: $value")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setExposureCompensation(value)
            } catch (e: Exception) {
                logError("Error setting exposure compensation: ${e.message}")
            }
        }
    }
    
    /**
     * 设置预览分辨率
     * @param size 预览尺寸，传null则自动选择最优尺寸
     * @param applyNow 是否立即应用（重启预览），默认false
     */
    fun setPreviewResolution(size: Size?, applyNow: Boolean = false) {
        logInfo("Setting preview resolution: ${size?.width}x${size?.height}, applyNow: $applyNow")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setPreviewResolution(size, applyNow)
            } catch (e: Exception) {
                logError("Error setting preview resolution: ${e.message}")
            }
        }
    }
    
    /**
     * 设置拍照分辨率
     * @param size 拍照尺寸，传null则自动选择最大尺寸
     * @param applyNow 是否立即应用（重新创建ImageReader），默认false
     */
    fun setCaptureResolution(size: Size?, applyNow: Boolean = false) {
        logInfo("Setting capture resolution: ${size?.width}x${size?.height}, applyNow: $applyNow")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setCaptureResolution(size, applyNow)
            } catch (e: Exception) {
                logError("Error setting capture resolution: ${e.message}")
            }
        }
    }
    
    /**
     * 设置录像分辨率
     * @param size 录像尺寸，传null则自动选择1080p
     */
    fun setVideoResolution(size: Size?) {
        logInfo("Setting video resolution: ${size?.width}x${size?.height}")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setVideoResolution(size)
            } catch (e: Exception) {
                logError("Error setting video resolution: ${e.message}")
            }
        }
    }
    
    /**
     * 设置预览帧率范围
     * @param fpsRange 帧率范围，传null则使用默认值
     */
    fun setPreviewFrameRate(fpsRange: android.util.Range<Int>?) {
        logInfo("Setting preview frame rate: $fpsRange")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setPreviewFrameRate(fpsRange)
            } catch (e: Exception) {
                logError("Error setting preview frame rate: ${e.message}")
            }
        }
    }
    
    /**
     * 设置录像帧率
     * @param fps 帧率，传null则使用默认30fps
     */
    fun setVideoFrameRate(fps: Int?) {
        logInfo("Setting video frame rate: $fps")
        
        if (!stateManager.canExecute(StateOperation.SET_PARAMETERS)) {
            logError("Cannot set parameters in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                cameraEngine?.setVideoFrameRate(fps)
            } catch (e: Exception) {
                logError("Error setting video frame rate: ${e.message}")
            }
        }
    }
    
    /**
     * 获取当前状态
     */
    fun getCurrentState(): CameraState {
        return stateManager.getCurrentState()
    }
    
    /**
     * 获取相机能力信息
     */
    fun getCameraCapabilities(facing: CameraFacing = currentFacing): CameraCapabilities? {
        val cameraId = configManager.findCameraId(facing) ?: return null
        return configManager.getCameraCapabilities(cameraId)
    }
    
    /**
     * 获取支持的预览尺寸列表
     */
    fun getSupportedPreviewResolutions(facing: CameraFacing = currentFacing): List<Size> {
        return getCameraCapabilities(facing)?.supportedPreviewResolutions ?: emptyList()
    }
    
    /**
     * 获取支持的拍照尺寸列表
     */
    fun getSupportedCaptureResolutions(facing: CameraFacing = currentFacing): List<Size> {
        return getCameraCapabilities(facing)?.supportedCaptureResolutions ?: emptyList()
    }
    
    /**
     * 获取支持的录像尺寸列表
     */
    fun getSupportedVideoResolutions(facing: CameraFacing = currentFacing): List<Size> {
        return getCameraCapabilities(facing)?.supportedVideoResolutions ?: emptyList()
    }
    
    /**
     * 获取支持的预览帧率范围
     */
    fun getSupportedPreviewFrameRates(facing: CameraFacing = currentFacing): List<android.util.Range<Int>> {
        return getCameraCapabilities(facing)?.supportedPreviewFrameRates ?: emptyList()
    }
    
    /**
     * 获取支持的录像帧率
     */
    fun getSupportedVideoFrameRates(facing: CameraFacing = currentFacing): List<Int> {
        return getCameraCapabilities(facing)?.supportedVideoFrameRates ?: emptyList()
    }
    
    /**
     * 检查设备是否有相机硬件
     */
    fun hasCameraAvailable(): Boolean {
        return CameraEngineFactory.hasCameraAvailable(context)
    }
    
    /**
     * 检查当前相机引擎是否可用
     */
    fun isCameraEngineAvailable(): Boolean {
        return cameraEngine != null
    }
    
    /**
     * 设置回调接口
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
     * 释放资源
     */
    fun release() {
        logInfo("Releasing CameraManager")
        
        if (!stateManager.canExecute(StateOperation.RELEASE)) {
            logError("Cannot release in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        // 关闭相机
        if (stateManager.getCurrentState() != CameraState.INITIALIZED) {
            cameraEngine?.closeCamera()
        }
        
        // 释放线程
        threadManager.release()
        
        // 清除缓存
        configManager.clearCache()
        
        // 清除回调
        cameraStateCallback = null
        previewCallback = null
        captureCallback = null
        recordCallback = null
        focusCallback = null
        
        // 转换状态
        stateManager.transitionTo(CameraState.RELEASED)
        
        logInfo("CameraManager released")
    }
    
    /**
     * 内部相机状态回调
     */
    private val internalCameraStateCallback = object : CameraStateCallback {
        override fun onOpened(cameraId: String) {
            stateManager.transitionTo(CameraState.OPENED)
            threadManager.runOnMainThread {
                cameraStateCallback?.onOpened(cameraId)
            }
        }
        
        override fun onClosed(cameraId: String) {
            threadManager.runOnMainThread {
                cameraStateCallback?.onClosed(cameraId)
            }
        }
        
        override fun onError(errorCode: Int, message: String) {
            stateManager.transitionTo(CameraState.ERROR)
            threadManager.runOnMainThread {
                cameraStateCallback?.onError(errorCode, message)
            }
        }
        
        override fun onDisconnected(cameraId: String) {
            stateManager.transitionTo(CameraState.ERROR)
            threadManager.runOnMainThread {
                cameraStateCallback?.onDisconnected(cameraId)
            }
        }
    }
    
    /**
     * 内部预览回调
     */
    private val internalPreviewCallback = object : PreviewCallback {
        override fun onPreviewStarted() {
            threadManager.runOnMainThread {
                previewCallback?.onPreviewStarted()
            }
        }
        
        override fun onPreviewStopped() {
            threadManager.runOnMainThread {
                previewCallback?.onPreviewStopped()
            }
        }
    }
    
    /**
     * 内部拍照回调
     */
    private val internalCaptureCallback = object : CaptureCallback {
        override fun onCaptureStarted() {
            threadManager.runOnMainThread {
                captureCallback?.onCaptureStarted()
            }
        }
        
        override fun onCaptureCompleted(imageData: ImageData) {
            // 通知CaptureController重置状态
            captureController.resetCaptureState()
            
            threadManager.runOnMainThread {
                captureCallback?.onCaptureCompleted(imageData)
            }
        }
        
        override fun onCaptureFailed(errorCode: Int, message: String) {
            // 通知CaptureController重置状态
            captureController.resetCaptureState()
            
            threadManager.runOnMainThread {
                captureCallback?.onCaptureFailed(errorCode, message)
            }
        }
    }
    
    private val internalRecordCallback = object : RecordCallback {
        override fun onRecordStarted(outputPath: String) {
            threadManager.runOnMainThread {
                recordCallback?.onRecordStarted(outputPath)
            }
        }
        
        override fun onRecordPaused() {
            threadManager.runOnMainThread {
                recordCallback?.onRecordPaused()
            }
        }
        
        override fun onRecordResumed() {
            threadManager.runOnMainThread {
                recordCallback?.onRecordResumed()
            }
        }
        
        override fun onRecordStopped(outputPath: String, duration: Long) {
            threadManager.runOnMainThread {
                recordCallback?.onRecordStopped(outputPath, duration)
            }
        }
        
        override fun onRecordError(errorCode: Int, message: String) {
            threadManager.runOnMainThread {
                recordCallback?.onRecordError(errorCode, message)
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
