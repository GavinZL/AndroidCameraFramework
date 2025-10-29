package com.camera.framework.sample

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.os.Bundle
import android.util.Log
import android.view.TextureView
import android.view.View
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.camera.framework.callback.CameraStateCallback
import com.camera.framework.callback.CaptureCallback
import com.camera.framework.callback.PreviewCallback
import com.camera.framework.core.CameraManager
import com.camera.framework.model.*
import java.io.File
import java.io.FileOutputStream

/**
 * 相机框架使用示例
 */
class CameraSampleActivity : AppCompatActivity() {
    
    companion object {
        private const val TAG = "CameraSample"
        private const val REQUEST_CAMERA_PERMISSION = 1001
        private val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    }
    
    // UI组件
    private lateinit var textureView: TextureView
    private lateinit var btnCapture: Button
    private lateinit var btnSwitch: Button
    
    // 相机管理器
    private lateinit var cameraManager: CameraManager
    
    // 当前相机朝向
    private var currentFacing = CameraFacing.BACK
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 初始化UI（实际项目中应该使用布局文件）
        initViews()
        
        // 检查权限
        if (allPermissionsGranted()) {
            initCamera()
        } else {
            requestPermissions()
        }
    }
    
    /**
     * 初始化UI
     */
    private fun initViews() {
        // 这里简化处理，实际项目应使用XML布局
        textureView = TextureView(this)
        btnCapture = Button(this).apply {
            text = "拍照"
            setOnClickListener { takePicture() }
        }
        btnSwitch = Button(this).apply {
            text = "切换"
            setOnClickListener { switchCamera() }
        }
        
        // 设置TextureView监听器
        textureView.surfaceTextureListener = surfaceTextureListener
    }
    
    /**
     * 初始化相机
     */
    private fun initCamera() {
        // 创建相机管理器
        cameraManager = CameraManager(this)
        
        // 配置
        val config = CameraConfig(
            cameraFacing = currentFacing,
            preferCamera2 = true,
            enableLog = true
        )
        
        // 初始化
        cameraManager.initialize(config)
        
        // 设置回调
        setupCallbacks()
        
        // 打开相机
        openCamera()
    }
    
    /**
     * 设置回调
     */
    private fun setupCallbacks() {
        // 相机状态回调
        cameraManager.setCameraStateCallback(object : CameraStateCallback {
            override fun onOpened(cameraId: String) {
                Log.i(TAG, "Camera opened: $cameraId")
                showToast("相机已打开")
            }
            
            override fun onClosed(cameraId: String) {
                Log.i(TAG, "Camera closed: $cameraId")
            }
            
            override fun onError(errorCode: Int, message: String) {
                Log.e(TAG, "Camera error: $errorCode, $message")
                showToast("相机错误: $message")
            }
            
            override fun onDisconnected(cameraId: String) {
                Log.w(TAG, "Camera disconnected: $cameraId")
                showToast("相机断开连接")
            }
        })
        
        // 预览回调
        cameraManager.setPreviewCallback(object : PreviewCallback {
            override fun onPreviewStarted() {
                Log.i(TAG, "Preview started")
                showToast("预览已启动")
                runOnUiThread {
                    btnCapture.isEnabled = true
                    btnSwitch.isEnabled = true
                }
            }
            
            override fun onPreviewStopped() {
                Log.i(TAG, "Preview stopped")
                runOnUiThread {
                    btnCapture.isEnabled = false
                }
            }
        })
        
        // 拍照回调
        cameraManager.setCaptureCallback(object : CaptureCallback {
            override fun onCaptureStarted() {
                Log.i(TAG, "Capture started")
                showToast("拍照中...")
            }
            
            override fun onCaptureCompleted(imageData: ImageData) {
                Log.i(TAG, "Capture completed: ${imageData.width}x${imageData.height}")
                
                // 保存图片
                saveImage(imageData)
                
                showToast("拍照成功")
            }
            
            override fun onCaptureFailed(errorCode: Int, message: String) {
                Log.e(TAG, "Capture failed: $errorCode, $message")
                showToast("拍照失败: $message")
            }
        })
    }
    
    /**
     * 打开相机
     */
    private fun openCamera() {
        try {
            cameraManager.openCamera(currentFacing)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open camera", e)
            showToast("打开相机失败: ${e.message}")
        }
    }
    
    /**
     * 开始预览
     */
    private fun startPreview(surface: android.view.Surface) {
        try {
            val config = PreviewConfig(
                surface = surface,
                previewSize = null // 自动选择最佳尺寸
            )
            cameraManager.startPreview(config)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start preview", e)
            showToast("启动预览失败: ${e.message}")
        }
    }
    
    /**
     * 拍照
     */
    private fun takePicture() {
        try {
            val config = CaptureConfig(
                imageFormat = ImageFormat.JPEG,
                imageQuality = 95,
                captureSize = null, // 使用最大尺寸
                captureMode = CaptureMode.NORMAL
            )
            cameraManager.takePicture(config)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to take picture", e)
            showToast("拍照失败: ${e.message}")
        }
    }
    
    /**
     * 切换摄像头
     */
    private fun switchCamera() {
        currentFacing = if (currentFacing == CameraFacing.BACK) {
            CameraFacing.FRONT
        } else {
            CameraFacing.BACK
        }
        
        cameraManager.switchCamera()
    }
    
    /**
     * 保存图片
     */
    private fun saveImage(imageData: ImageData) {
        try {
            val picturesDir = getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)
            val file = File(picturesDir, "IMG_${System.currentTimeMillis()}.jpg")
            
            FileOutputStream(file).use { output ->
                imageData.data?.let { output.write(it) }
            }
            
            Log.i(TAG, "Image saved: ${file.absolutePath}")
            showToast("图片已保存: ${file.name}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save image", e)
            showToast("保存失败: ${e.message}")
        }
    }
    
    /**
     * TextureView监听器
     */
    private val surfaceTextureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
            Log.i(TAG, "SurfaceTexture available: ${width}x${height}")
            startPreview(android.view.Surface(surface))
        }
        
        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
            Log.i(TAG, "SurfaceTexture size changed: ${width}x${height}")
        }
        
        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            Log.i(TAG, "SurfaceTexture destroyed")
            return true
        }
        
        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
            // 每帧更新时调用，通常不需要处理
        }
    }
    
    /**
     * 检查所有权限是否已授予
     */
    private fun allPermissionsGranted(): Boolean {
        return REQUIRED_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }
    
    /**
     * 请求权限
     */
    private fun requestPermissions() {
        ActivityCompat.requestPermissions(
            this,
            REQUIRED_PERMISSIONS,
            REQUEST_CAMERA_PERMISSION
        )
    }
    
    /**
     * 权限请求结果
     */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            if (allPermissionsGranted()) {
                initCamera()
            } else {
                showToast("权限被拒绝，无法使用相机")
                finish()
            }
        }
    }
    
    /**
     * 显示Toast
     */
    private fun showToast(message: String) {
        runOnUiThread {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // 释放相机资源
        if (::cameraManager.isInitialized) {
            cameraManager.release()
        }
    }
}
