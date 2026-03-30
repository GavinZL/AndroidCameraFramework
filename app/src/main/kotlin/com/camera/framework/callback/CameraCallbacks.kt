package com.camera.framework.callback

import com.camera.framework.model.ImageData

/**
 * 相机状态回调接口
 */
interface CameraStateCallback {
    /**
     * 相机打开成功
     * @param cameraId 相机ID
     */
    fun onOpened(cameraId: String) {}
    
    /**
     * 相机关闭
     * @param cameraId 相机ID
     */
    fun onClosed(cameraId: String) {}
    
    /**
     * 相机错误
     * @param errorCode 错误码
     * @param message 错误信息
     */
    fun onError(errorCode: Int, message: String) {}
    
    /**
     * 相机断开连接
     * @param cameraId 相机ID
     */
    fun onDisconnected(cameraId: String) {}
}

/**
 * 预览回调接口
 */
interface PreviewCallback {
    /**
     * 预览开始
     */
    fun onPreviewStarted() {}
    
    /**
     * 预览停止
     */
    fun onPreviewStopped() {}
    
    /**
     * 预览帧数据回调（可选，需要在配置中启用）
     * @param data 图像数据
     * @param width 宽度
     * @param height 高度
     * @param format 格式
     * @param timestamp 时间戳
     */
    fun onPreviewFrame(data: ByteArray, width: Int, height: Int, format: Int, timestamp: Long) {}
}

/**
 * 拍照回调接口
 */
interface CaptureCallback {
    /**
     * 拍照开始
     */
    fun onCaptureStarted() {}
    
    /**
     * 拍照完成
     * @param imageData 图片数据
     */
    fun onCaptureCompleted(imageData: ImageData) {}
    
    /**
     * 拍照失败
     * @param errorCode 错误码
     * @param message 错误信息
     */
    fun onCaptureFailed(errorCode: Int, message: String) {}
}

/**
 * 录像回调接口
 */
interface RecordCallback {
    /**
     * 录像开始
     * @param outputPath 输出文件路径
     */
    fun onRecordStarted(outputPath: String) {}
    
    /**
     * 录像暂停
     */
    fun onRecordPaused() {}
    
    /**
     * 录像恢复
     */
    fun onRecordResumed() {}
    
    /**
     * 录像停止
     * @param outputPath 输出文件路径
     * @param duration 录像时长（毫秒）
     */
    fun onRecordStopped(outputPath: String, duration: Long) {}
    
    /**
     * 录像错误
     * @param errorCode 错误码
     * @param message 错误信息
     */
    fun onRecordError(errorCode: Int, message: String) {}
}

/**
 * 对焦回调接口
 */
interface FocusCallback {
    /**
     * 对焦开始
     * @param x 对焦点X坐标（相机坐标系）
     * @param y 对焦点Y坐标（相机坐标系）
     */
    fun onFocusStarted(x: Float, y: Float) {}
    
    /**
     * 对焦完成
     * @param success 是否成功
     */
    fun onFocusCompleted(success: Boolean) {}
    
    /**
     * 对焦失败
     * @param errorCode 错误码
     * @param message 错误信息
     */
    fun onFocusFailed(errorCode: Int, message: String) {}
}
