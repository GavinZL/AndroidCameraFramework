package com.camera.framework.utils

import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.params.MeteringRectangle
import android.util.Size
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 相机工具类
 */
object CameraUtils {
    
    /**
     * 选择最佳预览尺寸
     * @param supportedSizes 支持的尺寸列表
     * @param viewWidth 预览View宽度
     * @param viewHeight 预览View高度
     * @return 最佳尺寸
     */
    fun chooseOptimalPreviewSize(
        supportedSizes: List<Size>,
        viewWidth: Int,
        viewHeight: Int
    ): Size {
        if (supportedSizes.isEmpty()) {
            throw IllegalArgumentException("Supported sizes is empty")
        }
        
        // 计算View的宽高比
        val viewAspectRatio = viewWidth.toFloat() / viewHeight.toFloat()
        
        // 筛选出相同宽高比的尺寸
        val sameSizes = supportedSizes.filter {
            val aspectRatio = it.width.toFloat() / it.height.toFloat()
            abs(aspectRatio - viewAspectRatio) < 0.1f
        }
        
        // 如果有相同宽高比的尺寸，选择最接近View尺寸的
        if (sameSizes.isNotEmpty()) {
            return sameSizes.minByOrNull {
                abs(it.width - viewWidth) + abs(it.height - viewHeight)
            } ?: sameSizes.first()
        }
        
        // 否则选择最接近的尺寸
        return supportedSizes.minByOrNull {
            abs(it.width - viewWidth) + abs(it.height - viewHeight)
        } ?: supportedSizes.first()
    }
    
    /**
     * 选择最大的拍照尺寸
     * @param supportedSizes 支持的尺寸列表
     * @return 最大尺寸
     */
    fun chooseMaxCaptureSize(supportedSizes: List<Size>): Size {
        if (supportedSizes.isEmpty()) {
            throw IllegalArgumentException("Supported sizes is empty")
        }
        
        return supportedSizes.maxByOrNull { it.width * it.height } ?: supportedSizes.first()
    }
    
    /**
     * 选择最接近指定尺寸的尺寸
     * @param supportedSizes 支持的尺寸列表
     * @param targetSize 目标尺寸
     * @return 最接近的尺寸
     */
    fun chooseClosestSize(supportedSizes: List<Size>, targetSize: Size): Size {
        if (supportedSizes.isEmpty()) {
            throw IllegalArgumentException("Supported sizes is empty")
        }
        
        return supportedSizes.minByOrNull {
            abs(it.width - targetSize.width) + abs(it.height - targetSize.height)
        } ?: supportedSizes.first()
    }
    
    /**
     * 将View坐标转换为相机传感器坐标
     * @param viewX View坐标X
     * @param viewY View坐标Y
     * @param viewWidth View宽度
     * @param viewHeight View高度
     * @param activeArraySize 传感器活动区域
     * @param sensorOrientation 传感器方向
     * @param displayRotation 显示旋转角度
     * @return 传感器坐标点
     */
    fun convertViewToSensorCoordinates(
        viewX: Float,
        viewY: Float,
        viewWidth: Int,
        viewHeight: Int,
        activeArraySize: Rect,
        sensorOrientation: Int,
        displayRotation: Int
    ): Pair<Int, Int> {
        // 归一化到[0, 1]
        val normalizedX = viewX / viewWidth
        val normalizedY = viewY / viewHeight
        
        // 根据设备方向转换坐标
        val rotatedX: Float
        val rotatedY: Float
        
        val totalRotation = (sensorOrientation + displayRotation * 90) % 360
        when (totalRotation) {
            0 -> {
                rotatedX = normalizedX
                rotatedY = normalizedY
            }
            90 -> {
                rotatedX = normalizedY
                rotatedY = 1 - normalizedX
            }
            180 -> {
                rotatedX = 1 - normalizedX
                rotatedY = 1 - normalizedY
            }
            270 -> {
                rotatedX = 1 - normalizedY
                rotatedY = normalizedX
            }
            else -> {
                rotatedX = normalizedX
                rotatedY = normalizedY
            }
        }
        
        // 转换到传感器坐标系
        val sensorX = (rotatedX * activeArraySize.width()).toInt()
        val sensorY = (rotatedY * activeArraySize.height()).toInt()
        
        return Pair(sensorX, sensorY)
    }
    
    /**
     * 创建对焦区域
     * @param centerX 中心点X坐标
     * @param centerY 中心点Y坐标
     * @param activeArraySize 传感器活动区域
     * @param regionSize 区域大小（比例，0.0-1.0）
     * @return 对焦区域
     */
    fun createMeteringRectangle(
        centerX: Int,
        centerY: Int,
        activeArraySize: Rect,
        regionSize: Float = 0.1f
    ): MeteringRectangle {
        val halfWidth = (activeArraySize.width() * regionSize / 2).toInt()
        val halfHeight = (activeArraySize.height() * regionSize / 2).toInt()
        
        val left = max(0, centerX - halfWidth)
        val top = max(0, centerY - halfHeight)
        val right = min(activeArraySize.width(), centerX + halfWidth)
        val bottom = min(activeArraySize.height(), centerY + halfHeight)
        
        return MeteringRectangle(
            left,
            top,
            right - left,
            bottom - top,
            MeteringRectangle.METERING_WEIGHT_MAX
        )
    }
    
    /**
     * 计算缩放裁剪区域
     * @param zoomRatio 缩放比例
     * @param activeArraySize 传感器活动区域
     * @return 裁剪区域
     */
    fun calculateZoomCropRegion(zoomRatio: Float, activeArraySize: Rect): Rect {
        val cropWidth = (activeArraySize.width() / zoomRatio).toInt()
        val cropHeight = (activeArraySize.height() / zoomRatio).toInt()
        val cropX = (activeArraySize.width() - cropWidth) / 2
        val cropY = (activeArraySize.height() - cropHeight) / 2
        
        return Rect(cropX, cropY, cropX + cropWidth, cropY + cropHeight)
    }
    
    /**
     * 检查帧率是否在支持的范围内
     * @param targetFrameRate 目标帧率
     * @param supportedRanges 支持的帧率范围列表
     * @return 最匹配的帧率范围，如果不支持则返回null
     */
    fun findFrameRateRange(
        targetFrameRate: Int,
        supportedRanges: List<android.util.Range<Int>>
    ): android.util.Range<Int>? {
        // 优先查找固定帧率
        val fixedRange = supportedRanges.find {
            it.lower == targetFrameRate && it.upper == targetFrameRate
        }
        if (fixedRange != null) {
            return fixedRange
        }
        
        // 查找包含目标帧率的范围
        val containingRanges = supportedRanges.filter {
            targetFrameRate >= it.lower && targetFrameRate <= it.upper
        }
        
        // 选择范围最小的
        return containingRanges.minByOrNull { it.upper - it.lower }
    }
    
    /**
     * 根据显示旋转角度计算JPEG旋转角度
     * @param sensorOrientation 传感器方向
     * @param displayRotation 显示旋转角度
     * @param isFrontCamera 是否是前置摄像头
     * @return JPEG旋转角度
     */
    fun calculateJpegOrientation(
        sensorOrientation: Int,
        displayRotation: Int,
        isFrontCamera: Boolean
    ): Int {
        val degrees = displayRotation * 90
        
        return if (isFrontCamera) {
            (sensorOrientation - degrees + 360) % 360
        } else {
            (sensorOrientation + degrees) % 360
        }
    }
    
    /**
     * 比较两个尺寸的宽高比是否相似
     * @param size1 尺寸1
     * @param size2 尺寸2
     * @param tolerance 容差
     * @return 是否相似
     */
    fun isSimilarAspectRatio(size1: Size, size2: Size, tolerance: Float = 0.1f): Boolean {
        val ratio1 = size1.width.toFloat() / size1.height.toFloat()
        val ratio2 = size2.width.toFloat() / size2.height.toFloat()
        return abs(ratio1 - ratio2) < tolerance
    }
    
    /**
     * 获取尺寸的宽高比
     */
    fun getAspectRatio(size: Size): Float {
        return size.width.toFloat() / size.height.toFloat()
    }
    
    /**
     * 根据宽高比筛选尺寸列表
     * @param sizes 尺寸列表
     * @param targetAspectRatio 目标宽高比
     * @param tolerance 容差
     * @return 筛选后的列表
     */
    fun filterSizesByAspectRatio(
        sizes: List<Size>,
        targetAspectRatio: Float,
        tolerance: Float = 0.1f
    ): List<Size> {
        return sizes.filter {
            abs(getAspectRatio(it) - targetAspectRatio) < tolerance
        }
    }
}
