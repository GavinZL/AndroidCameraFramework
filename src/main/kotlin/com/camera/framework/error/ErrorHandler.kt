package com.camera.framework.error

import android.util.Log

/**
 * 错误恢复策略
 */
enum class RecoveryStrategy {
    /** 无需恢复 */
    NONE,
    /** 自动重试 */
    RETRY,
    /** 降级处理 */
    FALLBACK,
    /** 需要用户介入 */
    USER_ACTION,
    /** 强制清理资源 */
    FORCE_CLEANUP
}

/**
 * 错误处理器
 * 负责错误的捕获、分类、处理和恢复
 */
class ErrorHandler {
    
    companion object {
        private const val TAG = "ErrorHandler"
        private const val MAX_RETRY_COUNT = 3
    }
    
    /** 是否启用日志 */
    var enableLog: Boolean = false
    
    /** 错误监听器 */
    private var errorListener: ErrorListener? = null
    
    /** 重试次数记录 */
    private val retryCountMap = mutableMapOf<String, Int>()
    
    /**
     * 错误监听器接口
     */
    interface ErrorListener {
        fun onError(error: CameraException)
        fun onRecoveryAttempt(error: CameraException, strategy: RecoveryStrategy)
        fun onRecoverySuccess(error: CameraException)
        fun onRecoveryFailed(error: CameraException)
    }
    
    /**
     * 设置错误监听器
     */
    fun setErrorListener(listener: ErrorListener?) {
        this.errorListener = listener
    }
    
    /**
     * 处理错误
     */
    fun handleError(error: CameraException): RecoveryStrategy {
        logError("Handling error: $error")
        
        // 通知监听器
        errorListener?.onError(error)
        
        // 确定恢复策略
        val strategy = determineRecoveryStrategy(error)
        logInfo("Recovery strategy: $strategy")
        
        return strategy
    }
    
    /**
     * 处理异常并转换为CameraException
     */
    fun handleException(throwable: Throwable, context: String = ""): CameraException {
        val error = when (throwable) {
            is CameraException -> throwable
            is SecurityException -> CameraException(
                CameraErrorCode.PERMISSION_DENIED,
                "Camera permission denied: ${throwable.message}",
                throwable
            )
            is IllegalStateException -> CameraException(
                CameraErrorCode.ILLEGAL_STATE_TRANSITION,
                "Illegal state: ${throwable.message}",
                throwable
            )
            is IllegalArgumentException -> CameraException(
                CameraErrorCode.INVALID_PARAMETER,
                "Invalid parameter: ${throwable.message}",
                throwable
            )
            is OutOfMemoryError -> CameraException(
                CameraErrorCode.OUT_OF_MEMORY,
                "Out of memory: ${throwable.message}",
                throwable
            )
            else -> CameraException(
                CameraErrorCode.CAMERA_ERROR,
                "Camera error in $context: ${throwable.message}",
                throwable
            )
        }
        
        return error
    }
    
    /**
     * 确定恢复策略
     */
    private fun determineRecoveryStrategy(error: CameraException): RecoveryStrategy {
        return when (error.errorCode) {
            // 系统错误
            CameraErrorCode.PERMISSION_DENIED,
            CameraErrorCode.PERMISSION_DISABLED -> RecoveryStrategy.USER_ACTION
            
            CameraErrorCode.API_NOT_SUPPORTED -> RecoveryStrategy.FALLBACK
            CameraErrorCode.SYSTEM_SERVICE_ERROR -> RecoveryStrategy.RETRY
            
            // 硬件错误
            CameraErrorCode.CAMERA_IN_USE -> RecoveryStrategy.USER_ACTION
            CameraErrorCode.CAMERA_DISCONNECTED -> RecoveryStrategy.RETRY
            CameraErrorCode.CAMERA_DISABLED -> RecoveryStrategy.USER_ACTION
            CameraErrorCode.CAMERA_ERROR -> RecoveryStrategy.FORCE_CLEANUP
            CameraErrorCode.MAX_CAMERAS_IN_USE -> RecoveryStrategy.USER_ACTION
            
            // 配置错误
            CameraErrorCode.INVALID_PARAMETER -> RecoveryStrategy.FALLBACK
            CameraErrorCode.SIZE_NOT_SUPPORTED -> RecoveryStrategy.FALLBACK
            CameraErrorCode.FORMAT_NOT_SUPPORTED -> RecoveryStrategy.FALLBACK
            CameraErrorCode.CAMERA_ID_NOT_FOUND -> RecoveryStrategy.FALLBACK
            
            // 状态错误
            CameraErrorCode.ILLEGAL_STATE_TRANSITION -> RecoveryStrategy.NONE
            CameraErrorCode.OPERATION_NOT_ALLOWED -> RecoveryStrategy.NONE
            CameraErrorCode.CAMERA_NOT_OPENED -> RecoveryStrategy.NONE
            
            // 操作错误
            CameraErrorCode.OPEN_FAILED -> RecoveryStrategy.RETRY
            CameraErrorCode.CONFIGURE_FAILED -> RecoveryStrategy.FALLBACK
            CameraErrorCode.CAPTURE_FAILED -> RecoveryStrategy.RETRY
            CameraErrorCode.RECORD_START_FAILED -> RecoveryStrategy.USER_ACTION
            CameraErrorCode.FOCUS_FAILED -> RecoveryStrategy.NONE
            
            // 资源错误
            CameraErrorCode.INVALID_SURFACE -> RecoveryStrategy.FORCE_CLEANUP
            CameraErrorCode.OUT_OF_MEMORY -> RecoveryStrategy.FORCE_CLEANUP
            CameraErrorCode.STORAGE_FULL -> RecoveryStrategy.USER_ACTION
            CameraErrorCode.FILE_IO_ERROR -> RecoveryStrategy.USER_ACTION
            
            else -> RecoveryStrategy.NONE
        }
    }
    
    /**
     * 检查是否可以重试
     */
    fun canRetry(operationId: String): Boolean {
        val count = retryCountMap.getOrDefault(operationId, 0)
        return count < MAX_RETRY_COUNT
    }
    
    /**
     * 记录重试
     */
    fun recordRetry(operationId: String) {
        val count = retryCountMap.getOrDefault(operationId, 0)
        retryCountMap[operationId] = count + 1
        logInfo("Retry count for $operationId: ${count + 1}")
    }
    
    /**
     * 重置重试计数
     */
    fun resetRetryCount(operationId: String) {
        retryCountMap.remove(operationId)
        logInfo("Reset retry count for $operationId")
    }
    
    /**
     * 清除所有重试计数
     */
    fun clearRetryCount() {
        retryCountMap.clear()
    }
    
    /**
     * 通知恢复尝试
     */
    fun notifyRecoveryAttempt(error: CameraException, strategy: RecoveryStrategy) {
        errorListener?.onRecoveryAttempt(error, strategy)
    }
    
    /**
     * 通知恢复成功
     */
    fun notifyRecoverySuccess(error: CameraException) {
        errorListener?.onRecoverySuccess(error)
    }
    
    /**
     * 通知恢复失败
     */
    fun notifyRecoveryFailed(error: CameraException) {
        errorListener?.onRecoveryFailed(error)
    }
    
    /**
     * 获取错误描述信息
     */
    fun getErrorMessage(errorCode: Int): String {
        return when (errorCode) {
            CameraErrorCode.PERMISSION_DENIED -> "相机权限被拒绝"
            CameraErrorCode.PERMISSION_DISABLED -> "相机权限被禁用"
            CameraErrorCode.API_NOT_SUPPORTED -> "API不支持"
            CameraErrorCode.SYSTEM_SERVICE_ERROR -> "系统服务异常"
            
            CameraErrorCode.CAMERA_IN_USE -> "相机被占用"
            CameraErrorCode.CAMERA_DISCONNECTED -> "相机断开连接"
            CameraErrorCode.CAMERA_DISABLED -> "相机被禁用"
            CameraErrorCode.CAMERA_ERROR -> "相机硬件错误"
            CameraErrorCode.MAX_CAMERAS_IN_USE -> "超过最大相机数量"
            
            CameraErrorCode.INVALID_PARAMETER -> "参数无效"
            CameraErrorCode.SIZE_NOT_SUPPORTED -> "尺寸不支持"
            CameraErrorCode.FORMAT_NOT_SUPPORTED -> "格式不支持"
            CameraErrorCode.CAMERA_ID_NOT_FOUND -> "相机ID不存在"
            
            CameraErrorCode.ILLEGAL_STATE_TRANSITION -> "非法状态转换"
            CameraErrorCode.OPERATION_NOT_ALLOWED -> "当前状态不允许该操作"
            CameraErrorCode.CAMERA_NOT_OPENED -> "相机未打开"
            
            CameraErrorCode.OPEN_FAILED -> "打开相机失败"
            CameraErrorCode.CONFIGURE_FAILED -> "配置Session失败"
            CameraErrorCode.CAPTURE_FAILED -> "拍照失败"
            CameraErrorCode.RECORD_START_FAILED -> "录像启动失败"
            CameraErrorCode.FOCUS_FAILED -> "对焦失败"
            
            CameraErrorCode.INVALID_SURFACE -> "Surface无效"
            CameraErrorCode.OUT_OF_MEMORY -> "内存不足"
            CameraErrorCode.STORAGE_FULL -> "存储空间不足"
            CameraErrorCode.FILE_IO_ERROR -> "文件读写错误"
            
            else -> "未知错误"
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
