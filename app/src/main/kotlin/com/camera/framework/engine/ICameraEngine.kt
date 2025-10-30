package com.camera.framework.engine

import android.util.Size
import android.view.Surface
import com.camera.framework.callback.*
import com.camera.framework.model.*

/**
 * 相机引擎接口
 * 定义统一的相机操作规范，支持Camera1和Camera2的多态实现
 */
interface ICameraEngine {
    
    /**
     * 设置日志开关
     */
    var enableLog: Boolean
    
    /**
     * 设置回调接口
     */
    fun setCameraStateCallback(callback: CameraStateCallback?)
    fun setPreviewCallback(callback: PreviewCallback?)
    fun setCaptureCallback(callback: CaptureCallback?)
    fun setRecordCallback(callback: RecordCallback?)
    fun setFocusCallback(callback: FocusCallback?)
    
    /**
     * 相机生命周期
     */
    fun openCamera(facing: CameraFacing)
    fun closeCamera()
    
    /**
     * 预览控制
     */
    fun startPreview(surface: Surface, previewSize: Size?)
    fun stopPreview()
    
    /**
     * 拍照
     */
    fun takePicture(config: CaptureConfig)
    
    /**
     * 录制
     */
    fun startRecording(config: RecordConfig)
    fun stopRecording()
    
    /**
     * 参数设置
     */
    fun setFlashMode(mode: FlashMode)
    fun setFocusMode(mode: FocusMode)
    fun setZoomRatio(ratio: Float)
    fun setExposureCompensation(value: Int)
    
    /**
     * 分辨率和帧率设置
     */
    fun setPreviewResolution(size: Size?, applyNow: Boolean = false)
    fun setCaptureResolution(size: Size?, applyNow: Boolean = false)
    fun setVideoResolution(size: Size?)
    fun setPreviewFrameRate(fpsRange: android.util.Range<Int>?)
    fun setVideoFrameRate(fps: Int?)
}
