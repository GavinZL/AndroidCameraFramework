package com.camera.framework.error

/**
 * 相机错误类型
 */
enum class CameraErrorType {
    /** 系统错误 */
    SYSTEM,
    /** 硬件错误 */
    HARDWARE,
    /** 配置错误 */
    CONFIG,
    /** 状态错误 */
    STATE,
    /** 操作错误 */
    OPERATION,
    /** 资源错误 */
    RESOURCE
}

/**
 * 相机错误码定义
 */
object CameraErrorCode {
    
    // 1xxx - 系统错误
    const val PERMISSION_DENIED = 1001
    const val PERMISSION_DISABLED = 1002
    const val API_NOT_SUPPORTED = 1003
    const val SYSTEM_SERVICE_ERROR = 1004
    
    // 2xxx - 硬件错误
    const val CAMERA_NOT_AVAILABLE = 2000  // 设备无相机硬件
    const val CAMERA_IN_USE = 2001
    const val CAMERA_DISCONNECTED = 2002
    const val CAMERA_DISABLED = 2003
    const val CAMERA_ERROR = 2004
    const val MAX_CAMERAS_IN_USE = 2005
    
    // 3xxx - 配置错误
    const val INVALID_PARAMETER = 3001
    const val SIZE_NOT_SUPPORTED = 3002
    const val FORMAT_NOT_SUPPORTED = 3003
    const val CAMERA_ID_NOT_FOUND = 3004
    
    // 4xxx - 状态错误
    const val ILLEGAL_STATE_TRANSITION = 4001
    const val OPERATION_NOT_ALLOWED = 4002
    const val CAMERA_NOT_OPENED = 4003
    
    // 5xxx - 操作错误
    const val OPEN_FAILED = 5001
    const val CONFIGURE_FAILED = 5002
    const val CAPTURE_FAILED = 5003
    const val RECORD_START_FAILED = 5004
    const val FOCUS_FAILED = 5005
    
    // 6xxx - 资源错误
    const val INVALID_SURFACE = 6001
    const val OUT_OF_MEMORY = 6002
    const val STORAGE_FULL = 6003
    const val FILE_IO_ERROR = 6004
    
    /**
     * 根据错误码获取错误类型
     */
    fun getErrorType(errorCode: Int): CameraErrorType {
        return when (errorCode / 1000) {
            1 -> CameraErrorType.SYSTEM
            2 -> CameraErrorType.HARDWARE
            3 -> CameraErrorType.CONFIG
            4 -> CameraErrorType.STATE
            5 -> CameraErrorType.OPERATION
            6 -> CameraErrorType.RESOURCE
            else -> CameraErrorType.OPERATION
        }
    }
}

/**
 * 相机异常类
 */
class CameraException(
    val errorCode: Int,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause) {
    
    val errorType: CameraErrorType = CameraErrorCode.getErrorType(errorCode)
    
    override fun toString(): String {
        return "CameraException(code=$errorCode, type=$errorType, message=$message)"
    }
}
