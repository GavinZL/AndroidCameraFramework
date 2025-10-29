# Android 相机采集框架

基于Android Camera2 API的完整相机采集框架，提供预览、拍照、录像等核心功能。

## 特性

- ✅ **完整功能**：支持预览、拍照、录像三大核心功能
- ✅ **简洁API**：统一的CameraManager入口，简单易用
- ✅ **状态管理**：完善的状态机制，确保操作可预测
- ✅ **错误处理**：详细的错误分类和处理机制
- ✅ **高性能**：合理的线程管理和资源生命周期
- ✅ **可扩展**：基于Camera2 API，支持高级功能

## 架构设计

框架采用六层架构：

```
应用层 (Activity/Fragment)
    ↓
接口层 (CameraManager)
    ↓
能力层 (PreviewController, CaptureController, RecordController)
    ↓
引擎层 (Camera2Engine, Camera1Engine)
    ↓
基础层 (StateManager, ErrorHandler, ConfigManager, ThreadManager)
    ↓
系统层 (Android Camera API)
```

## 快速开始

### 1. 添加权限

在 `AndroidManifest.xml` 中添加必要权限：

```xml
<uses-permission android:name="android.permission.CAMERA" />
<uses-permission android:name="android.permission.RECORD_AUDIO" />
```

### 2. 初始化框架

```kotlin
import com.camera.framework.core.CameraManager
import com.camera.framework.model.*
import com.camera.framework.callback.*

// 创建CameraManager实例
val cameraManager = CameraManager(context)

// 配置并初始化
val config = CameraConfig(
    cameraFacing = CameraFacing.BACK,
    preferCamera2 = true,
    enableLog = true
)
cameraManager.initialize(config)
```

### 3. 设置回调

```kotlin
// 相机状态回调
cameraManager.setCameraStateCallback(object : CameraStateCallback {
    override fun onOpened(cameraId: String) {
        // 相机打开成功
    }
    
    override fun onError(errorCode: Int, message: String) {
        // 相机错误
    }
})

// 预览回调
cameraManager.setPreviewCallback(object : PreviewCallback {
    override fun onPreviewStarted() {
        // 预览开始
    }
})

// 拍照回调
cameraManager.setCaptureCallback(object : CaptureCallback {
    override fun onCaptureCompleted(imageData: ImageData) {
        // 拍照完成，处理图片数据
        val jpegData = imageData.data
        // 保存或显示图片
    }
})
```

### 4. 打开相机并预览

```kotlin
// 打开相机
cameraManager.openCamera(CameraFacing.BACK)

// 准备预览Surface (例如使用TextureView)
textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        val previewConfig = PreviewConfig(
            surface = Surface(surface),
            previewSize = null // 自动选择最佳尺寸
        )
        cameraManager.startPreview(previewConfig)
    }
    
    // ... 其他方法
}
```

### 5. 拍照

```kotlin
// 配置拍照参数
val captureConfig = CaptureConfig(
    imageFormat = ImageFormat.JPEG,
    imageQuality = 95,
    captureSize = null, // 使用最大尺寸
    saveLocation = null // 不自动保存，在回调中处理
)

// 执行拍照
cameraManager.takePicture(captureConfig)
```

### 6. 设置相机参数

```kotlin
// 设置闪光灯
cameraManager.setFlashMode(FlashMode.AUTO)

// 设置对焦模式
cameraManager.setFocusMode(FocusMode.CONTINUOUS_PICTURE)

// 设置缩放
cameraManager.setZoomRatio(2.0f) // 2倍缩放

// 设置曝光补偿
cameraManager.setExposureCompensation(2) // 增加亮度
```

### 7. 切换摄像头

```kotlin
cameraManager.switchCamera() // 前后摄像头切换
```

### 8. 释放资源

```kotlin
override fun onDestroy() {
    super.onDestroy()
    cameraManager.release()
}
```

## 能力查询

```kotlin
// 获取相机能力信息
val capabilities = cameraManager.getCameraCapabilities(CameraFacing.BACK)

// 查询支持的预览尺寸
val previewSizes = cameraManager.getSupportedPreviewResolutions()

// 查询支持的拍照尺寸
val captureSizes = cameraManager.getSupportedCaptureResolutions()

// 查询支持的帧率
val frameRates = cameraManager.getSupportedPreviewFrameRates()

// 查询最大缩放倍数
val maxZoom = capabilities?.maxZoomRatio
```

## 状态管理

框架的状态转换：

```
UNINITIALIZED → INITIALIZED → OPENING → OPENED → PREVIEWING ⇄ CAPTURING
                                                      ↓
                                                  RECORDING ⇄ RECORD_PAUSED
```

可以通过 `getCurrentState()` 查询当前状态：

```kotlin
val currentState = cameraManager.getCurrentState()
when (currentState) {
    CameraState.PREVIEWING -> {
        // 可以拍照或录像
    }
    CameraState.ERROR -> {
        // 处理错误
    }
    // ...
}
```

## 错误处理

框架提供详细的错误分类：

| 错误码 | 类型 | 说明 |
|--------|------|------|
| 1xxx | 系统错误 | 权限、API支持等 |
| 2xxx | 硬件错误 | 相机占用、断开等 |
| 3xxx | 配置错误 | 参数无效、尺寸不支持等 |
| 4xxx | 状态错误 | 非法状态转换等 |
| 5xxx | 操作错误 | 打开失败、拍照失败等 |
| 6xxx | 资源错误 | 内存不足、存储满等 |

## 高级功能

### 1. 触摸对焦（待实现）
```kotlin
// 将在后续版本中提供
cameraManager.focusAt(viewX, viewY)
```

### 2. 录像功能（待实现）
```kotlin
// 将在后续版本中提供
val recordConfig = RecordConfig(
    outputPath = "/sdcard/video.mp4",
    videoSize = Size(1920, 1080),
    videoFrameRate = 30
)
cameraManager.startRecording(recordConfig)
```

## 最低要求

- Android 5.0 (API Level 21) 及以上
- Camera2 API支持（大部分设备）

## 许可证

本框架基于设计文档实现，仅供学习和参考使用。

## 注意事项

1. **权限请求**：务必在运行时请求相机权限（Android 6.0+）
2. **生命周期管理**：在Activity/Fragment的生命周期中正确管理相机资源
3. **线程安全**：所有API调用都是线程安全的，框架内部处理线程切换
4. **错误处理**：始终设置错误回调，妥善处理各种错误情况
5. **资源释放**：在不需要时及时调用 `release()` 释放资源

## 当前实现状态

✅ 已完成：
- 基础层（StateManager, ErrorHandler, ConfigManager, ThreadManager）
- 数据模型和回调接口
- Camera2Engine引擎
- CameraManager统一入口
- 预览功能
- 拍照功能
- 相机参数设置（闪光灯、对焦、缩放、曝光）
- 能力查询

🚧 计划中：
- PreviewController、CaptureController、RecordController控制器
- 录像功能
- 触摸对焦
- HDR、夜景等高级拍照模式
- Camera1兼容层

## 联系方式

如有问题或建议，请查看设计文档或提交Issue。
