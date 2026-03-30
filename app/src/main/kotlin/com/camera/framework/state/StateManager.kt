package com.camera.framework.state

import android.util.Log

/**
 * 相机状态管理器
 * 负责维护和管理相机框架的状态转换
 */
class StateManager {
    
    companion object {
        private const val TAG = "StateManager"
    }
    
    /** 当前状态 */
    @Volatile
    private var currentState: CameraState = CameraState.UNINITIALIZED
    
    /** 状态监听器列表 */
    private val stateListeners = mutableListOf<StateChangeListener>()
    
    /** 是否启用日志 */
    var enableLog: Boolean = false
    
    /**
     * 状态变化监听器接口
     */
    interface StateChangeListener {
        fun onStateChanged(oldState: CameraState, newState: CameraState)
    }
    
    /**
     * 获取当前状态
     */
    @Synchronized
    fun getCurrentState(): CameraState {
        return currentState
    }
    
    /**
     * 检查是否可以执行指定操作
     */
    @Synchronized
    fun canExecute(operation: StateOperation): Boolean {
        return when (operation) {
            StateOperation.INITIALIZE -> currentState == CameraState.UNINITIALIZED
            StateOperation.OPEN_CAMERA -> currentState.canOpenCamera()
            StateOperation.CLOSE_CAMERA -> currentState.canCloseCamera()
            StateOperation.START_PREVIEW -> currentState.canStartPreview()
            StateOperation.STOP_PREVIEW -> currentState.canStopPreview()
            StateOperation.TAKE_PICTURE -> currentState.canTakePicture()
            StateOperation.START_RECORDING -> currentState.canStartRecording()
            StateOperation.STOP_RECORDING -> currentState.canStopRecording()
            StateOperation.PAUSE_RECORDING -> currentState.canPauseRecording()
            StateOperation.RESUME_RECORDING -> currentState.canResumeRecording()
            StateOperation.SET_PARAMETERS -> currentState.canSetParameters()
            StateOperation.RELEASE -> !currentState.isTerminalState()
        }
    }
    
    /**
     * 转换到新状态
     * @return true表示转换成功，false表示非法转换
     */
    @Synchronized
    fun transitionTo(newState: CameraState): Boolean {
        if (!isValidTransition(currentState, newState)) {
            logError("Invalid state transition: $currentState -> $newState")
            return false
        }
        
        val oldState = currentState
        currentState = newState
        logInfo("State transition: $oldState -> $newState")
        
        // 通知监听器
        notifyStateChanged(oldState, newState)
        
        return true
    }
    
    /**
     * 强制设置状态（仅用于错误恢复）
     */
    @Synchronized
    fun forceSetState(state: CameraState) {
        val oldState = currentState
        currentState = state
        logInfo("Force set state: $oldState -> $state")
        notifyStateChanged(oldState, state)
    }
    
    /**
     * 检查状态转换是否合法
     */
    private fun isValidTransition(from: CameraState, to: CameraState): Boolean {
        // 任何状态都可以转换到ERROR
        if (to == CameraState.ERROR) {
            return true
        }
        
        return when (from) {
            CameraState.UNINITIALIZED -> to == CameraState.INITIALIZED
            CameraState.INITIALIZED -> to == CameraState.OPENING || to == CameraState.RELEASED
            CameraState.OPENING -> to == CameraState.OPENED || to == CameraState.ERROR
            CameraState.OPENED -> to == CameraState.PREVIEWING || to == CameraState.CLOSING
            CameraState.PREVIEWING -> to == CameraState.OPENED || 
                                     to == CameraState.CAPTURING || 
                                     to == CameraState.RECORDING ||
                                     to == CameraState.CLOSING
            CameraState.CAPTURING -> to == CameraState.PREVIEWING
            CameraState.RECORDING -> to == CameraState.PREVIEWING || 
                                    to == CameraState.RECORD_PAUSED
            CameraState.RECORD_PAUSED -> to == CameraState.RECORDING || 
                                        to == CameraState.PREVIEWING
            CameraState.CLOSING -> to == CameraState.INITIALIZED
            CameraState.ERROR -> to == CameraState.INITIALIZED || to == CameraState.RELEASED
            CameraState.RELEASED -> false // 终止状态不能再转换
        }
    }
    
    /**
     * 添加状态监听器
     */
    @Synchronized
    fun addStateListener(listener: StateChangeListener) {
        if (!stateListeners.contains(listener)) {
            stateListeners.add(listener)
        }
    }
    
    /**
     * 移除状态监听器
     */
    @Synchronized
    fun removeStateListener(listener: StateChangeListener) {
        stateListeners.remove(listener)
    }
    
    /**
     * 清除所有状态监听器
     */
    @Synchronized
    fun clearStateListeners() {
        stateListeners.clear()
    }
    
    /**
     * 通知状态改变
     */
    private fun notifyStateChanged(oldState: CameraState, newState: CameraState) {
        stateListeners.toList().forEach { listener ->
            try {
                listener.onStateChanged(oldState, newState)
            } catch (e: Exception) {
                logError("Error in state listener: ${e.message}")
            }
        }
    }
    
    /**
     * 重置到初始化状态
     */
    @Synchronized
    fun reset() {
        if (currentState == CameraState.ERROR) {
            forceSetState(CameraState.INITIALIZED)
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

/**
 * 状态操作枚举
 */
enum class StateOperation {
    INITIALIZE,
    OPEN_CAMERA,
    CLOSE_CAMERA,
    START_PREVIEW,
    STOP_PREVIEW,
    TAKE_PICTURE,
    START_RECORDING,
    STOP_RECORDING,
    PAUSE_RECORDING,
    RESUME_RECORDING,
    SET_PARAMETERS,
    RELEASE
}
