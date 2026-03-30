package com.camera.framework.capability

import android.util.Size
import android.view.Surface
import com.camera.framework.callback.PreviewCallback
import com.camera.framework.config.ConfigManager
import com.camera.framework.engine.ICameraEngine
import com.camera.framework.error.CameraErrorCode
import com.camera.framework.error.CameraException
import com.camera.framework.error.ErrorHandler
import com.camera.framework.model.PreviewConfig
import com.camera.framework.state.StateManager
import com.camera.framework.state.StateOperation
import com.camera.framework.thread.ThreadManager

/**
 * 预览控制器
 * 职责：
 * - 管理预览Surface的生命周期
 * - 控制预览的启动、停止
 * - 处理预览尺寸的计算和适配
 * - 支持预览数据回调
 */
class PreviewController(
    private val stateManager: StateManager,
    private val errorHandler: ErrorHandler,
    private val configManager: ConfigManager,
    private val threadManager: ThreadManager
) {
    companion object {
        private const val TAG = "PreviewController"
    }
    
    var enableLog: Boolean = false
    
    /** 当前预览配置 */
    private var currentConfig: PreviewConfig? = null
    
    /** 预览回调 */
    private var previewCallback: PreviewCallback? = null
    
    /**
     * 设置预览回调
     */
    fun setPreviewCallback(callback: PreviewCallback?) {
        this.previewCallback = callback
    }
    
    /**
     * 开始预览
     */
    fun startPreview(engine: ICameraEngine, config: PreviewConfig) {
        logInfo("Starting preview")
        
        if (!stateManager.canExecute(StateOperation.START_PREVIEW)) {
            throw CameraException(
                CameraErrorCode.OPERATION_NOT_ALLOWED,
                "Cannot start preview in current state: ${stateManager.getCurrentState()}"
            )
        }
        
        threadManager.runOnCameraThread {
            try {
                currentConfig = config
                engine.startPreview(config.surface, config.previewSize)
            } catch (e: Exception) {
                throw errorHandler.handleException(e, "startPreview")
            }
        }
    }
    
    /**
     * 停止预览
     */
    fun stopPreview(engine: ICameraEngine) {
        logInfo("Stopping preview")
        
        if (!stateManager.canExecute(StateOperation.STOP_PREVIEW)) {
            logError("Cannot stop preview in current state: ${stateManager.getCurrentState()}")
            return
        }
        
        threadManager.runOnCameraThread {
            try {
                engine.stopPreview()
                currentConfig = null
            } catch (e: Exception) {
                logError("Error stopping preview: ${e.message}")
            }
        }
    }
    
    /**
     * 获取当前预览配置
     */
    fun getCurrentConfig(): PreviewConfig? = currentConfig
    
    /**
     * 计算最佳预览尺寸
     * @param supportedSizes 支持的尺寸列表
     * @param viewWidth View宽度
     * @param viewHeight View高度
     * @return 最佳预览尺寸
     */
    fun chooseOptimalPreviewSize(
        supportedSizes: List<Size>,
        viewWidth: Int,
        viewHeight: Int
    ): Size {
        val viewAspectRatio = viewWidth.toFloat() / viewHeight
        
        // 筛选相同宽高比的尺寸
        val sameRatioSizes = supportedSizes.filter { size ->
            val sizeAspectRatio = size.width.toFloat() / size.height
            Math.abs(sizeAspectRatio - viewAspectRatio) < 0.1f
        }
        
        // 如果有相同宽高比的，选择最接近View尺寸的
        if (sameRatioSizes.isNotEmpty()) {
            return sameRatioSizes.minByOrNull { 
                Math.abs(it.width - viewWidth) + Math.abs(it.height - viewHeight)
            } ?: supportedSizes.first()
        }
        
        // 否则选择默认推荐尺寸（1080p或最接近的）
        return supportedSizes.minByOrNull { size ->
            Math.abs(size.width - 1920) + Math.abs(size.height - 1080)
        } ?: supportedSizes.first()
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
