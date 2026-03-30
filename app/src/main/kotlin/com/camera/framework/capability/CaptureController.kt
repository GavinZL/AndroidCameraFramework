package com.camera.framework.capability

import com.camera.framework.callback.CaptureCallback
import com.camera.framework.config.ConfigManager
import com.camera.framework.engine.ICameraEngine
import com.camera.framework.error.CameraErrorCode
import com.camera.framework.error.CameraException
import com.camera.framework.error.ErrorHandler
import com.camera.framework.model.CaptureConfig
import com.camera.framework.state.CameraState
import com.camera.framework.state.StateManager
import com.camera.framework.state.StateOperation
import com.camera.framework.thread.ThreadManager

/**
 * 拍照控制器
 * 职责：
 * - 管理拍照流程，包括对焦、拍摄、保存
 * - 支持多种拍照模式（普通拍照、连拍、HDR等）
 * - 处理图片格式转换和保存
 * - 支持拍照前的预拍摄序列
 */
class CaptureController(
    private val stateManager: StateManager,
    private val errorHandler: ErrorHandler,
    private val configManager: ConfigManager,
    private val threadManager: ThreadManager
) {
    companion object {
        private const val TAG = "CaptureController"
    }
    
    var enableLog: Boolean = false
    
    /** 当前拍照配置 */
    private var currentConfig: CaptureConfig? = null
    
    /** 拍照回调 */
    private var captureCallback: CaptureCallback? = null
    
    /**
     * 设置拍照回调
     */
    fun setCaptureCallback(callback: CaptureCallback?) {
        this.captureCallback = callback
    }
    
    /**
     * 拍照
     */
    fun takePicture(engine: ICameraEngine, config: CaptureConfig) {
        logInfo("Taking picture")
        
        if (!stateManager.canExecute(StateOperation.TAKE_PICTURE)) {
            throw CameraException(
                CameraErrorCode.OPERATION_NOT_ALLOWED,
                "Cannot take picture in current state: ${stateManager.getCurrentState()}"
            )
        }
        
        threadManager.runOnCameraThread {
            try {
                currentConfig = config
                stateManager.transitionTo(CameraState.CAPTURING)
                engine.takePicture(config)
            } catch (e: Exception) {
                stateManager.transitionTo(CameraState.PREVIEWING)
                throw errorHandler.handleException(e, "takePicture")
            }
        }
    }
    
    /**
     * 获取当前拍照配置
     */
    fun getCurrentConfig(): CaptureConfig? = currentConfig
    
    /**
     * 重置拍照状态（拍照完成后调用）
     */
    fun resetCaptureState() {
        threadManager.runOnCameraThread {
            if (stateManager.getCurrentState() == CameraState.CAPTURING) {
                stateManager.transitionTo(CameraState.PREVIEWING)
            }
            currentConfig = null
        }
    }
    
    private fun logInfo(message: String) {
        if (enableLog) {
            android.util.Log.i(TAG, message)
        }
    }
    
    private fun logError(message: String) {
        if (enableLog) {
            android.util.Log.e(TAG, message)
        }
    }
}
