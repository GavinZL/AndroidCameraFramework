package com.camera.framework.capability

import com.camera.framework.callback.RecordCallback
import com.camera.framework.config.ConfigManager
import com.camera.framework.engine.ICameraEngine
import com.camera.framework.error.CameraErrorCode
import com.camera.framework.error.CameraException
import com.camera.framework.error.ErrorHandler
import com.camera.framework.model.RecordConfig
import com.camera.framework.state.CameraState
import com.camera.framework.state.StateManager
import com.camera.framework.state.StateOperation
import com.camera.framework.thread.ThreadManager

/**
 * 录制控制器
 * 职责：
 * - 管理录像的启动、暂停、恢复、停止
 * - 配置视频编码参数（分辨率、码率、帧率等）
 * - 集成MediaRecorder进行视频编码
 * - 支持录像过程中的实时参数调整
 */
class RecordController(
    private val stateManager: StateManager,
    private val errorHandler: ErrorHandler,
    private val configManager: ConfigManager,
    private val threadManager: ThreadManager
) {
    companion object {
        private const val TAG = "RecordController"
    }
    
    var enableLog: Boolean = false
    
    /** 当前录制配置 */
    private var currentConfig: RecordConfig? = null
    
    /** 录制回调 */
    private var recordCallback: RecordCallback? = null
    
    /** 录制开始时间 */
    private var recordStartTime: Long = 0
    
    /**
     * 设置录制回调
     */
    fun setRecordCallback(callback: RecordCallback?) {
        this.recordCallback = callback
    }
    
    /**
     * 开始录制
     */
    fun startRecording(engine: ICameraEngine, config: RecordConfig) {
        logInfo("Starting recording: ${config.outputPath}")
        
        if (!stateManager.canExecute(StateOperation.START_RECORDING)) {
            throw CameraException(
                CameraErrorCode.OPERATION_NOT_ALLOWED,
                "Cannot start recording in current state: ${stateManager.getCurrentState()}"
            )
        }
        
        threadManager.runOnCameraThread {
            try {
                currentConfig = config
                recordStartTime = System.currentTimeMillis()
                stateManager.transitionTo(CameraState.RECORDING)
                engine.startRecording(config)
            } catch (e: Exception) {
                stateManager.transitionTo(CameraState.PREVIEWING)
                currentConfig = null
                throw errorHandler.handleException(e, "startRecording")
            }
        }
    }
    
    /**
     * 停止录制
     */
    fun stopRecording(engine: ICameraEngine) {
        logInfo("Stopping recording")
        
        if (!stateManager.canExecute(StateOperation.STOP_RECORDING)) {
            logError("Cannot stop recording in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                engine.stopRecording()
                stateManager.transitionTo(CameraState.PREVIEWING)
                
                val duration = System.currentTimeMillis() - recordStartTime
                val outputPath = currentConfig?.outputPath ?: ""
                currentConfig = null
                
                threadManager.runOnMainThread {
                    recordCallback?.onRecordStopped(outputPath, duration)
                }
            } catch (e: Exception) {
                logError("Error stopping recording: ${e.message}")
                currentConfig = null
            }
        }
    }
    
    /**
     * 获取当前录制配置
     */
    fun getCurrentConfig(): RecordConfig? = currentConfig
    
    /**
     * 获取录制时长
     */
    fun getRecordDuration(): Long {
        return if (stateManager.getCurrentState() == CameraState.RECORDING) {
            System.currentTimeMillis() - recordStartTime
        } else {
            0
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
