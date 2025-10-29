package com.camera.framework.sample

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.TextureView
import android.view.View
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.camera.framework.R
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
        
        // 根据 Android 版本请求不同的权限
        private fun getRequiredPermissions(): Array<String> {
            val permissions = mutableListOf(Manifest.permission.CAMERA)
            
            // Android 10 (API 29) 之前需要外部存储权限
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            
            return permissions.toTypedArray()
        }
    }
    
    // UI组件
    private lateinit var textureView: TextureView
    private lateinit var btnCapture: Button
    private lateinit var btnSwitch: Button
    
    // 相机管理器
    private lateinit var cameraManager: CameraManager
    
    // 当前相机朝向
    private var currentFacing = CameraFacing.BACK
    
    // 保存surface引用，用于在相机打开后启动预览
    private var previewSurface: android.view.Surface? = null
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        try {
            setContentView(R.layout.activity_camera_sample)
            
            // 初始化UI
            initViews()
            
            Log.d(TAG, "onCreate: Activity created, checking permissions...")
            
            // 检查权限
            if (allPermissionsGranted()) {
                Log.d(TAG, "onCreate: All permissions granted, initializing camera")
                initCamera()
            } else {
                Log.d(TAG, "onCreate: Requesting permissions")
                requestPermissions()
            }
        } catch (e: Exception) {
            Log.e(TAG, "onCreate: Error during initialization", e)
            showToast("初始化失败: ${e.message}")
        }
    }
    
    /**
     * 初始化UI
     */
    private fun initViews() {
        textureView = findViewById(R.id.textureView)
        btnCapture = findViewById(R.id.btnCapture)
        btnSwitch = findViewById(R.id.btnSwitch)
        
        btnCapture.setOnClickListener { takePicture() }
        btnSwitch.setOnClickListener { switchCamera() }
        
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
                
                // 相机打开后，如果surface已就绪，则启动预览
                previewSurface?.let { surface ->
                    Log.d(TAG, "Starting preview after camera opened")
                    startPreview(surface)
                }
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
            
            // 保存surface引用
            previewSurface = android.view.Surface(surface)
            
            // 如果相机已初始化，尝试启动预览
            if (::cameraManager.isInitialized) {
                try {
                    Log.d(TAG, "Attempting to start preview from onSurfaceTextureAvailable")
                    startPreview(previewSurface!!)
                } catch (e: Exception) {
                    Log.w(TAG, "Preview will start after camera opens: ${e.message}")
                    // 如果相机还没打开，等待onOpened回调
                }
            }
        }
        
        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
            Log.i(TAG, "SurfaceTexture size changed: ${width}x${height}")
        }
        
        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
            Log.i(TAG, "SurfaceTexture destroyed")
            previewSurface = null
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
        val requiredPermissions = getRequiredPermissions()
        val granted = requiredPermissions.all {
            val result = ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
            Log.d(TAG, "Permission $it: ${if (result) "granted" else "denied"}")
            result
        }
        Log.d(TAG, "allPermissionsGranted: $granted")
        return granted
    }
    
    /**
     * 请求权限
     */
    private fun requestPermissions() {
        val permissions = getRequiredPermissions()
        Log.d(TAG, "Requesting permissions: ${permissions.joinToString(", ")}")
        ActivityCompat.requestPermissions(
            this,
            permissions,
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
        
        Log.d(TAG, "onRequestPermissionsResult: requestCode=$requestCode")
        
        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            // 记录每个权限的结果
            permissions.forEachIndexed { index, permission ->
                val granted = grantResults.getOrNull(index) == PackageManager.PERMISSION_GRANTED
                Log.d(TAG, "Permission result: $permission = ${if (granted) "granted" else "denied"}")
            }
            
            if (allPermissionsGranted()) {
                Log.d(TAG, "All permissions granted, initializing camera")
                initCamera()
            } else {
                Log.w(TAG, "Permissions denied, cannot use camera")
                showToast("需要相机权限才能使用相机功能")
                // 不立即关闭，给用户重新授权的机会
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
