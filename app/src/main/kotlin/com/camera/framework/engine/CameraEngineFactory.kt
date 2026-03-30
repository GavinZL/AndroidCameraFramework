package com.camera.framework.engine

import android.content.Context
import android.os.Build
import android.util.Log
import com.camera.framework.config.ConfigManager
import com.camera.framework.error.ErrorHandler
import com.camera.framework.thread.ThreadManager

/**
 * 相机引擎工厂
 * 职责：
 * - 根据配置和设备能力选择合适的相机引擎
 * - 提供降级策略（Camera2 → Camera1）
 * - 统一引擎创建逻辑
 */
object CameraEngineFactory {
    
    private const val TAG = "CameraEngineFactory"
    
    /**
     * 创建相机引擎
     * @param context Android上下文
     * @param preferCamera2 是否优先使用Camera2
     * @param configManager 配置管理器
     * @param errorHandler 错误处理器
     * @param threadManager 线程管理器
     * @param enableLog 是否启用日志
     * @return 相机引擎实例
     */
    fun createEngine(
        context: Context,
        preferCamera2: Boolean,
        configManager: ConfigManager,
        errorHandler: ErrorHandler,
        threadManager: ThreadManager,
        enableLog: Boolean = false
    ): ICameraEngine? {
        
        val engineType = determineEngineType(context, preferCamera2, enableLog)
        
        return when (engineType) {
            EngineType.CAMERA2 -> {
                logInfo("Creating Camera2Engine", enableLog)
                Camera2Engine(context, configManager, errorHandler, threadManager).apply {
                    this.enableLog = enableLog
                }
            }
            EngineType.CAMERA1 -> {
                logInfo("Creating Camera1Engine", enableLog)
                Camera1Engine(context, configManager, errorHandler, threadManager).apply {
                    this.enableLog = enableLog
                }
            }
            EngineType.NO_CAMERA -> {
                logError("No camera hardware available on this device", enableLog)
                null
            }
        }
    }
    
    /**
     * 确定引擎类型
     */
    private fun determineEngineType(
        context: Context,
        preferCamera2: Boolean,
        enableLog: Boolean
    ): EngineType {
        // 1. 检查是否有相机硬件
        if (!hasCameraHardware(context)) {
            logWarn("No camera hardware found on this device", enableLog)
            return EngineType.NO_CAMERA
        }
        
        // 2. 检查Android版本
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            logInfo("API Level < 21, using Camera1", enableLog)
            return EngineType.CAMERA1
        }
        
        // 3. 如果明确不使用Camera2
        if (!preferCamera2) {
            logInfo("Prefer Camera1 by config", enableLog)
            return EngineType.CAMERA1
        }
        
        // 4. 检查Camera2硬件支持级别
        try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) 
                as? android.hardware.camera2.CameraManager
            
            if (cameraManager == null) {
                logWarn("CameraManager not available, fallback to Camera1", enableLog)
                return EngineType.CAMERA1
            }
            
            // 检查是否有摄像头
            val cameraIds = cameraManager.cameraIdList
            if (cameraIds.isEmpty()) {
                logWarn("No camera found in CameraManager, device has no camera", enableLog)
                return EngineType.NO_CAMERA
            }
            
            // 检查第一个摄像头的硬件支持级别
            val characteristics = cameraManager.getCameraCharacteristics(cameraIds[0])
            val hardwareLevel = characteristics.get(
                android.hardware.camera2.CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL
            )
            
            // LIMITED以上级别才使用Camera2
            val useCamera2 = when (hardwareLevel) {
                android.hardware.camera2.CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL,
                android.hardware.camera2.CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3,
                android.hardware.camera2.CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> true
                else -> {
                    logInfo("Hardware level: $hardwareLevel, fallback to Camera1", enableLog)
                    false
                }
            }
            
            return if (useCamera2) {
                logInfo("Using Camera2 (Hardware Level: $hardwareLevel)", enableLog)
                EngineType.CAMERA2
            } else {
                EngineType.CAMERA1
            }
            
        } catch (e: Exception) {
            logError("Error checking Camera2 support: ${e.message}, fallback to Camera1", enableLog)
            return EngineType.CAMERA1
        }
    }
    
    /**
     * 检查设备是否有相机硬件
     */
    private fun hasCameraHardware(context: Context): Boolean {
        return try {
            // 方法1：通过PackageManager检查
            val hasCamera = context.packageManager.hasSystemFeature(
                android.content.pm.PackageManager.FEATURE_CAMERA_ANY
            )
            
            if (!hasCamera) {
                // 方法2：检查是否有前置或后置摄像头
                val hasFrontCamera = context.packageManager.hasSystemFeature(
                    android.content.pm.PackageManager.FEATURE_CAMERA_FRONT
                )
                val hasBackCamera = context.packageManager.hasSystemFeature(
                    android.content.pm.PackageManager.FEATURE_CAMERA
                )
                return hasFrontCamera || hasBackCamera
            }
            
            // 方法3：尝试获取相机数量
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) 
                    as? android.hardware.camera2.CameraManager
                if (cameraManager != null) {
                    return cameraManager.cameraIdList.isNotEmpty()
                }
            } else {
                @Suppress("DEPRECATION")
                return android.hardware.Camera.getNumberOfCameras() > 0
            }
            
            hasCamera
        } catch (e: Exception) {
            // 如果检测失败，假设无相机
            logError("Error checking no camera: ${e.message}", true)
            false
        }
    }
    
    /**
     * 检查Camera2是否可用
     */
    fun isCamera2Available(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            return false
        }
        
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) 
                as? android.hardware.camera2.CameraManager
            cameraManager != null && cameraManager.cameraIdList.isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * 检查设备是否有任何相机
     */
    fun hasCameraAvailable(context: Context): Boolean {
        return hasCameraHardware(context)
    }
    
    /**
     * 引擎类型
     */
    private enum class EngineType {
        CAMERA1,
        CAMERA2,
        NO_CAMERA  // 无相机硬件
    }
    
    private fun logInfo(message: String, enableLog: Boolean) {
        if (enableLog) {
            Log.i(TAG, message)
        }
    }
    
    private fun logWarn(message: String, enableLog: Boolean) {
        if (enableLog) {
            Log.w(TAG, message)
        }
    }
    
    private fun logError(message: String, enableLog: Boolean) {
        if (enableLog) {
            Log.e(TAG, message)
        }
    }
}
