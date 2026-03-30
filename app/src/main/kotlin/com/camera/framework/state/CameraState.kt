package com.camera.framework.state

/**
 * 相机状态枚举
 * 定义相机框架的所有可能状态
 */
enum class CameraState {
    /** 未初始化 */
    UNINITIALIZED,
    
    /** 已初始化 */
    INITIALIZED,
    
    /** 打开中 */
    OPENING,
    
    /** 已打开 */
    OPENED,
    
    /** 预览中 */
    PREVIEWING,
    
    /** 拍照中 */
    CAPTURING,
    
    /** 录像中 */
    RECORDING,
    
    /** 录像暂停 */
    RECORD_PAUSED,
    
    /** 关闭中 */
    CLOSING,
    
    /** 错误状态 */
    ERROR,
    
    /** 已释放 */
    RELEASED;
    
    /**
     * 判断是否可以执行打开相机操作
     */
    fun canOpenCamera(): Boolean {
        return this == INITIALIZED
    }
    
    /**
     * 判断是否可以关闭相机
     */
    fun canCloseCamera(): Boolean {
        return this == OPENED || this == PREVIEWING
    }
    
    /**
     * 判断是否可以开始预览
     */
    fun canStartPreview(): Boolean {
        return this == OPENED
    }
    
    /**
     * 判断是否可以停止预览
     */
    fun canStopPreview(): Boolean {
        return this == PREVIEWING
    }
    
    /**
     * 判断是否可以拍照
     */
    fun canTakePicture(): Boolean {
        return this == PREVIEWING
    }
    
    /**
     * 判断是否可以开始录像
     */
    fun canStartRecording(): Boolean {
        return this == PREVIEWING
    }
    
    /**
     * 判断是否可以停止录像
     */
    fun canStopRecording(): Boolean {
        return this == RECORDING || this == RECORD_PAUSED
    }
    
    /**
     * 判断是否可以暂停录像
     */
    fun canPauseRecording(): Boolean {
        return this == RECORDING
    }
    
    /**
     * 判断是否可以恢复录像
     */
    fun canResumeRecording(): Boolean {
        return this == RECORD_PAUSED
    }
    
    /**
     * 判断是否可以设置相机参数
     */
    fun canSetParameters(): Boolean {
        return this == OPENED || this == PREVIEWING || this == RECORDING
    }
    
    /**
     * 判断是否是终止状态
     */
    fun isTerminalState(): Boolean {
        return this == RELEASED
    }
}
