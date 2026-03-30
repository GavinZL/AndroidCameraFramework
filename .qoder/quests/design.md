
# Android 相机采集框架设计

## 1. 概述

本框架为Android应用提供完整的相机采集解决方案，基于Camera2 API设计，支持预览、拍照、录像功能，同时兼容Camera1 API。

### 1.1 设计目标
- 功能完整：预览、拍照、录像三大核心功能
- 接口简洁：易用的API，隐藏复杂实现
- 状态可控：完善的状态机制
- 错误可追踪：详细的错误分类和处理
- 扩展性强：支持Camera1/Camera2切换
- 性能优化：合理管理资源生命周期

### 1.2 技术选型
- 主要实现：Camera2 API (API 21+)
- 开发语言：Kotlin
- 扩展支持：Camera1 API
- 最低版本：Android 5.0

## 2. 整体架构

采用六层架构设计：应用层 → 接口层 → 能力层 → 引擎层 → 基础层 → 系统层

| 层级 | 核心组件 | 职责 |
|------|---------|------|
| 应用层 | Activity/Fragment | UI交互 |
| 接口层 | CameraManager | 统一API入口 |
| 能力层 | PreviewController、CaptureController、RecordController | 业务能力实现 |
| 引擎层 | Camera2Engine、Camera1Engine | Camera API封装 |
| 基础层 | StateManager、ErrorHandler、ConfigManager、ThreadManager | 基础能力 |
| 系统层 | Android Camera API | 原生接口 |

## 3. 核心组件设计

### 3.1 CameraManager（统一管理入口）

#### 核心能力

| 能力类别 | 方法 | 说明 |
|---------|------|------|
| 生命周期 | initialize、release | 初始化和释放 |
| 相机控制 | openCamera、closeCamera、switchCamera | 相机操作 |
| 预览控制 | startPreview、stopPreview | 预览管理 |
| 拍照控制 | takePicture | 拍照 |
| 录像控制 | startRecording、stopRecording、pauseRecording、resumeRecording | 录像管理 |
| 分辨率设置 | setPreviewResolution、setCaptureResolution、setVideoResolution | 分辨率配置 |
| 帧率设置 | setPreviewFrameRate、setVideoFrameRate | 帧率配置 |
| 参数设置 | setFlashMode、setFocusMode、setExposureCompensation、setWhiteBalance、setZoomRatio | 相机参数 |
| 高级功能 | focusAt、lockExposure、unlockExposure | 手动控制 |
| 能力查询 | getSupportedPreviewResolutions、getSupportedCaptureResolutions、getSupportedVideoResolutions、getSupportedPreviewFrameRates、getSupportedVideoFrameRates | 能力查询 |

#### 回调接口

| 接口 | 方法 | 说明 |
|------|------|------|
| CameraStateCallback | onOpened、onClosed、onError、onDisconnected | 相机状态 |
| PreviewCallback | onPreviewStarted、onPreviewStopped、onPreviewFrame | 预览状态 |
| CaptureCallback | onCaptureStarted、onCaptureCompleted、onCaptureFailed | 拍照状态 |
| RecordCallback | onRecordStarted、onRecordPaused、onRecordResumed、onRecordStopped、onRecordError | 录像状态 |
| FocusCallback | onFocusStarted、onFocusCompleted、onFocusFailed | 对焦状态 |

### 3.2 StateManager（状态管理器）

#### 状态枚举

| 状态 | 说明 | 允许操作 |
|------|------|---------|
| UNINITIALIZED | 未初始化 | initialize |
| INITIALIZED | 已初始化 | openCamera, release |
| OPENING | 打开中 | 等待回调 |
| OPENED | 已打开 | startPreview, closeCamera, 参数设置 |
| PREVIEWING | 预览中 | stopPreview, takePicture, startRecording, 参数设置 |
| CAPTURING | 拍照中 | 等待完成 |
| RECORDING | 录像中 | stopRecording, pauseRecording, 参数设置 |
| RECORD_PAUSED | 录像暂停 | resumeRecording, stopRecording |
| CLOSING | 关闭中 | 等待回调 |
| ERROR | 错误状态 | reset, release |
| RELEASED | 已释放 | 终止 |

### 3.3 ConfigManager（配置管理器）

#### 分辨率配置

**预览分辨率**

| 分辨率 | 尺寸 | 宽高比 | 适用场景 |
|--------|------|--------|---------|
| 480p | 640x480 | 4:3 | 低端设备、省电 |
| 720p | 1280x720 | 16:9 | 标准预览 |
| 1080p | 1920x1080 | 16:9 | 高清预览 |
| 自定义 | 动态 | - | View适配 |

**拍照分辨率**

| 分辨率 | 尺寸 | 像素数 | 适用场景 |
|--------|------|--------|---------|
| 2MP | 1600x1200 | 200万 | 快速拍照 |
| 5MP | 2592x1944 | 500万 | 标准拍照 |
| 8MP | 3264x2448 | 800万 | 高质量 |
| 12MP | 4000x3000 | 1200万 | 超高清 |
| 最大 | 传感器最大 | - | 最佳质量 |

**录像分辨率**

| 分辨率 | 尺寸 | 适用场景 | 码率建议 |
|--------|------|---------|---------|
| 480p | 640x480 | 低质量 | 2-4 Mbps |
| 720p | 1280x720 | 标清 | 5-8 Mbps |
| 1080p | 1920x1080 | 全高清 | 10-15 Mbps |
| 4K | 3840x2160 | 超高清 | 40-60 Mbps |

#### 帧率配置

**预览帧率**

| 帧率 | 说明 | 适用场景 | 功耗 |
|------|------|---------|------|
| 15fps | 低帧率 | 省电、弱光 | 低 |
| 24fps | 电影帧率 | 艺术效果 | 中低 |
| 30fps | 标准帧率 | 日常预览（推荐） | 中 |
| 60fps | 高帧率 | 运动场景 | 高 |
| 自动 | 自适应 | 智能调节 | 动态 |

**录像帧率**

| 帧率 | 说明 | 适用场景 |
|------|------|---------|
| 24fps | 电影帧率 | 电影感 |
| 25fps | PAL标准 | 欧洲地区 |
| 30fps | NTSC标准 | 标准录像（推荐） |
| 60fps | 高帧率 | 运动录像 |
| 120fps | 超高帧率 | 慢动作（需硬件支持） |
| 240fps | 极高帧率 | 超慢动作（需硬件支持） |

#### 分辨率设置接口

**setPreviewResolution(resolution: Size): Boolean**
- 功能：设置预览分辨率
- 验证：检查是否在支持列表中
- 策略：不支持时选择最接近的分辨率
- 时机：OPENED或PREVIEWING状态

**setCaptureResolution(resolution: Size): Boolean**
# Android 相机采集框架设计

## 1. 概述

### 1.1 项目背景
本框架旨在为Android应用提供一套完整、易用、可扩展的相机采集解决方案，支持预览、拍照、录像等核心功能。基于Android Camera2 API设计，同时保留对Camera1 API的扩展兼容能力。

### 1.2 设计目标
- **功能完整性**：提供预览、拍照、录像三大核心功能
- **接口简洁性**：对外暴露简单易用的API，隐藏复杂的底层实现
- **状态可控性**：实现完善的状态机制，确保相机操作的可预测性
- **错误可追踪性**：提供详细的错误分类和处理机制
- **扩展性**：支持多版本Camera API的兼容和切换
- **性能优化**：合理管理资源生命周期，避免内存泄漏

### 1.3 技术选型
- **主要实现**：Android Camera2 API (API Level 21+)
- **开发语言**：Kotlin
- **扩展支持**：Camera1 API (API Level < 21 或降级场景)
- **最低支持版本**：Android 5.0 (API Level 21)

## 2. 整体架构

### 2.1 架构分层

```mermaid
graph TB
    subgraph "应用层 Application Layer"
        A[UI组件<br/>Activity/Fragment]
    end
    
    subgraph "接口层 API Layer"
        B[CameraManager<br/>统一管理入口]
    end
    
    subgraph "能力层 Capability Layer"
        C1[PreviewController<br/>预览控制器]
        C2[CaptureController<br/>拍照控制器]
        C3[RecordController<br/>录像控制器]
    end
    
    subgraph "引擎层 Engine Layer"
        D1[Camera2Engine<br/>Camera2实现]
        D2[Camera1Engine<br/>Camera1实现]
    end
    
    subgraph "基础层 Foundation Layer"
        E1[StateManager<br/>状态管理器]
        E2[ErrorHandler<br/>错误处理器]
        E3[ConfigManager<br/>配置管理器]
        E4[ThreadManager<br/>线程管理器]
    end
    
    subgraph "系统层 System Layer"
        F[Android Camera2/Camera1 API]
    end
    
    A --> B
    B --> C1
    B --> C2
    B --> C3
    C1 --> D1
    C1 --> D2
    C2 --> D1
    C2 --> D2
    C3 --> D1
    C3 --> D2
    D1 --> E1
    D1 --> E2
    D1 --> E3
    D1 --> E4
    D2 --> E1
    D2 --> E2
    D2 --> E3
    D2 --> E4
    D1 --> F
    D2 --> F
```

### 2.2 架构说明

| 层级 | 职责 | 核心组件 |
|------|------|----------|
| **应用层** | UI交互、用户操作响应 | Activity、Fragment、ViewModel |
| **接口层** | 提供统一的API入口，屏蔽底层实现细节 | CameraManager |
| **能力层** | 实现预览、拍照、录像等具体业务能力 | PreviewController、CaptureController、RecordController |
| **引擎层** | 封装Camera API调用逻辑，实现具体相机操作 | Camera2Engine、Camera1Engine |
| **基础层** | 提供状态管理、错误处理、配置管理等基础能力 | StateManager、ErrorHandler、ConfigManager、ThreadManager |
| **系统层** | Android原生Camera API | Camera2/Camera1 |

## 3. 核心组件设计

### 3.1 CameraManager（统一管理入口）

#### 3.1.1 职责定义
- 作为框架唯一对外入口，提供相机的初始化、配置、释放等生命周期管理
- 协调各个Controller的工作，确保操作的串行化和互斥性
- 管理相机引擎的选择和切换逻辑

#### 3.1.2 核心能力

| 能力类别 | 方法名称 | 说明 |
|---------|---------|------|
| **生命周期** | initialize | 初始化相机管理器，选择合适的引擎 |
| | release | 释放所有资源 |
| **相机控制** | openCamera | 打开指定相机（前置/后置） |
| | closeCamera | 关闭相机 |
| | switchCamera | 切换摄像头 |
| **预览控制** | startPreview | 开始预览 |
| | stopPreview | 停止预览 |
| **拍照控制** | takePicture | 拍照 |
| **录像控制** | startRecording | 开始录像 |
| | stopRecording | 停止录像 |
| | pauseRecording | 暂停录像 |
| | resumeRecording | 恢复录像 |
| **参数设置** | setFlashMode | 设置闪光灯模式 |
| | setFocusMode | 设置对焦模式 |
| | setExposureCompensation | 设置曝光补偿 |
| | setWhiteBalance | 设置白平衡 |
| | setZoomRatio | 设置缩放比例 |
| **状态查询** | getCurrentState | 获取当前状态 |
| | getCameraCapabilities | 获取相机能力信息 |

#### 3.1.3 接口设计

**初始化配置**
| 配置项 | 类型 | 说明 | 默认值 |
|--------|------|------|--------|
| context | Context | Android上下文 | 必填 |
| preferCamera2 | Boolean | 优先使用Camera2 | true |
| defaultCameraFacing | CameraFacing | 默认相机方向 | BACK |
| enableLog | Boolean | 启用日志 | false |
| backgroundThreadName | String | 后台线程名称 | "CameraThread" |

**回调接口定义**
| 回调接口 | 方法 | 说明 |
|---------|------|------|
| **CameraStateCallback** | onOpened | 相机打开成功 |
| | onClosed | 相机关闭 |
| | onError | 相机错误 |
| | onDisconnected | 相机断开连接 |
| **PreviewCallback** | onPreviewStarted | 预览开始 |
| | onPreviewStopped | 预览停止 |
| | onPreviewFrame | 预览帧数据回调（可选） |
| **CaptureCallback** | onCaptureStarted | 拍照开始 |
| | onCaptureCompleted | 拍照完成 |
| | onCaptureFailed | 拍照失败 |
| **RecordCallback** | onRecordStarted | 录像开始 |
| | onRecordPaused | 录像暂停 |
| | onRecordResumed | 录像恢复 |
| | onRecordStopped | 录像停止 |
| | onRecordError | 录像错误 |

### 3.2 Camera2Engine（Camera2引擎）

#### 3.2.1 核心职责
- 封装Camera2 API的具体调用逻辑
- 管理CameraDevice、CameraCaptureSession的生命周期
- 处理Camera2特有的异步回调机制

#### 3.2.2 关键组件交互

```mermaid
sequenceDiagram
    participant App as 应用层
    participant Manager as CameraManager
    participant Engine as Camera2Engine
    participant SysCM as CameraManager(系统)
    participant Device as CameraDevice
    participant Session as CameraCaptureSession
    
    App->>Manager: openCamera(BACK)
    Manager->>Engine: open(cameraId)
    Engine->>SysCM: getCameraCharacteristics(cameraId)
    SysCM-->>Engine: CameraCharacteristics
    Engine->>SysCM: openCamera(cameraId, stateCallback)
    SysCM-->>Engine: StateCallback.onOpened(device)
    Engine->>Device: createCaptureSession(outputs, callback)
    Device-->>Engine: StateCallback.onConfigured(session)
    Engine-->>Manager: onCameraOpened()
    Manager-->>App: CameraStateCallback.onOpened()
```

#### 3.2.3 核心流程设计

**相机打开流程**
```mermaid
flowchart TD
    Start([开始打开相机]) --> CheckPerm{检查权限}
    CheckPerm -->|无权限| Error1[返回权限错误]
    CheckPerm -->|有权限| GetCM[获取CameraManager]
    GetCM --> GetId[获取CameraId]
    GetId --> GetChar[获取CameraCharacteristics]
    GetChar --> CheckAvail{相机可用?}
    CheckAvail -->|不可用| Error2[返回设备不可用错误]
    CheckAvail -->|可用| OpenDevice[调用openCamera]
    OpenDevice --> WaitCallback{等待StateCallback}
    WaitCallback -->|onOpened| Success[相机打开成功]
    WaitCallback -->|onError| Error3[返回打开错误]
    WaitCallback -->|onDisconnected| Error4[返回断开连接错误]
    Success --> End([结束])
    Error1 --> End
    Error2 --> End
    Error3 --> End
    Error4 --> End
```

**预览启动流程**
```mermaid
flowchart TD
    Start([开始预览]) --> CheckState{相机已打开?}
    CheckState -->|未打开| Error1[返回状态错误]
    CheckState -->|已打开| PrepSurface[准备Surface]
    PrepSurface --> CheckSurface{Surface有效?}
    CheckSurface -->|无效| Error2[返回Surface错误]
    CheckSurface -->|有效| CreateSession[创建CaptureSession]
    CreateSession --> WaitSession{等待Session回调}
    WaitSession -->|onConfigured| BuildRequest[构建预览Request]
    WaitSession -->|onConfigureFailed| Error3[返回配置失败错误]
    BuildRequest --> SetRepeating[设置RepeatingRequest]
    SetRepeating --> WaitCapture{等待Capture回调}
    WaitCapture -->|onCaptureStarted| Success[预览启动成功]
    WaitCapture -->|onCaptureFailed| Error4[返回捕获失败错误]
    Success --> End([结束])
    Error1 --> End
    Error2 --> End
    Error3 --> End
    Error4 --> End
```

#### 3.2.4 内部组件

| 组件名称 | 职责 |
|---------|------|
| **DeviceStateHandler** | 处理CameraDevice.StateCallback回调 |
| **SessionStateHandler** | 处理CameraCaptureSession.StateCallback回调 |
| **CaptureResultHandler** | 处理CameraCaptureSession.CaptureCallback回调 |
| **SurfaceManager** | 管理预览、拍照、录像所需的Surface |
| **RequestBuilder** | 构建各种CaptureRequest |
| **CharacteristicsCache** | 缓存相机特性信息 |

### 3.3 PreviewController（预览控制器）

#### 3.3.1 职责定义
- 管理预览Surface的生命周期
- 控制预览的启动、停止、暂停、恢复
- 处理预览尺寸的计算和适配
- 支持预览数据回调（用于AR、人脸检测等场景）

#### 3.3.2 预览配置

| 配置项 | 类型 | 说明 |
|--------|------|------|
| previewSurface | Surface/SurfaceTexture | 预览输出目标 |
| previewSize | Size | 预览尺寸 |
| outputFormat | Int | 输出格式（仅在需要数据回调时） |
| enableFrameCallback | Boolean | 是否启用帧回调 |
| frameCallbackFormat | ImageFormat | 帧回调格式 (YUV_420_888/NV21) |
| frameCallbackSize | Size | 帧回调尺寸 |

#### 3.3.3 预览尺寸选择策略
```mermaid
flowchart TD
    Start([开始选择尺寸]) --> GetSupported[获取支持的尺寸列表]
    GetSupported --> GetViewSize[获取预览View尺寸]
    GetViewSize --> CalcAspect[计算View宽高比]
    CalcAspect --> FilterAspect[筛选相同宽高比的尺寸]
    FilterAspect --> HasMatch{有匹配的?}
    HasMatch -->|是| SelectClosest[选择最接近View尺寸的]
    HasMatch -->|否| SelectDefault[选择默认推荐尺寸]
    SelectClosest --> CheckOrientation{检查设备方向}
    SelectDefault --> CheckOrientation
    CheckOrientation -->|竖屏| MaybeSwap1[可能交换宽高]
    CheckOrientation -->|横屏| MaybeSwap2[可能交换宽高]
    MaybeSwap1 --> Result([返回最终尺寸])
    MaybeSwap2 --> Result
```

### 3.4 CaptureController（拍照控制器）

#### 3.4.1 职责定义
- 管理拍照流程，包括对焦、拍摄、保存
- 支持多种拍照模式（普通拍照、连拍、HDR等）
- 处理图片格式转换和保存
- 支持拍照前的预拍摄序列（对焦、测光、白平衡锁定）

#### 3.4.2 拍照配置

| 配置项 | 类型 | 说明 | 默认值 |
|--------|------|------|--------|
| imageFormat | ImageFormat | 图片格式 | JPEG |
| imageQuality | Int | JPEG质量(0-100) | 95 |
| captureSize | Size | 拍照尺寸 | 最大支持尺寸 |
| enableAutoFocus | Boolean | 启用自动对焦 | true |
| enableAutoExposure | Boolean | 启用自动曝光 | true |
| enableAutoWhiteBalance | Boolean | 启用自动白平衡 | true |
| saveLocation | String | 保存路径 | null |
| captureMode | CaptureMode | 拍照模式 | NORMAL |

#### 3.4.3 拍照模式定义

| 模式 | 说明 | 特点 |
|------|------|------|
| **NORMAL** | 普通拍照 | 单次对焦后拍摄一张 |
| **BURST** | 连拍模式 | 快速连续拍摄多张 |
| **HDR** | HDR模式 | 拍摄多张不同曝光合成 |
| **NIGHT** | 夜景模式 | 长曝光或多帧合成 |
| **MANUAL** | 手动模式 | 完全手动控制参数 |

#### 3.4.4 拍照流程设计

```mermaid
sequenceDiagram
    participant App as 应用层
    participant Ctrl as CaptureController
    participant Engine as Camera2Engine
    participant Session as CaptureSession
    participant Reader as ImageReader
    
    App->>Ctrl: takePicture(config)
    Ctrl->>Ctrl: 检查状态
    
    alt 需要触发对焦
        Ctrl->>Engine: triggerAutoFocus()
        Engine->>Session: capture(afRequest)
        Session-->>Engine: onCaptureProgressing
        Engine-->>Ctrl: 对焦中
        Session-->>Engine: onCaptureCompleted
        Engine-->>Ctrl: 对焦完成
    end
    
    Ctrl->>Engine: captureStillImage()
    Engine->>Session: capture(captureRequest)
    Session-->>Reader: onImageAvailable
    Reader-->>Engine: Image对象
    Engine->>Engine: 处理图片数据
    
    alt 需要保存到文件
        Engine->>Engine: 保存到指定路径
    end
    
    Engine-->>Ctrl: 拍照完成(ImageData)
    Ctrl-->>App: onCaptureCompleted(ImageData)
```

#### 3.4.5 三次捕获流程（Camera2标准流程）

Camera2 API推荐的拍照流程包含三个阶段：

```mermaid
stateDiagram-v2
    [*] --> Idle: 初始状态
    Idle --> PreCapture: 1.触发预拍摄
    PreCapture --> WaitAE: AE预捕获触发
    WaitAE --> WaitAEConverged: 等待AE收敛
    WaitAEConverged --> Capture: 2.执行拍摄
    Capture --> WaitCapture: 等待拍摄完成
    WaitCapture --> Processing: 3.后处理
    Processing --> Idle: 完成
    
    note right of PreCapture
        阶段1：预拍摄序列
        - 触发自动对焦(AF)
        - 触发自动曝光(AE)
        - 等待AE/AF收敛
    end note
    
    note right of Capture
        阶段2：实际拍摄
        - 停止预览
        - 发送拍照请求
        - 等待ImageReader回调
    end note
    
    note right of Processing
        阶段3：后处理
        - 获取图片数据
        - 格式转换
        - 保存文件
        - 恢复预览
    end note
```

### 3.5 RecordController（录像控制器）

#### 3.5.1 职责定义
- 管理录像的启动、暂停、恢复、停止
- 配置视频编码参数（分辨率、码率、帧率等）
- 集成MediaRecorder或MediaCodec进行视频编码
- 支持录像过程中的实时参数调整

#### 3.5.2 录像配置

| 配置项 | 类型 | 说明 | 默认值 |
|--------|------|------|--------|
| videoSize | Size | 视频分辨率 | 1080p |
| videoEncoder | Int | 视频编码器 | H264 |
| audioEncoder | Int | 音频编码器 | AAC |
| videoFrameRate | Int | 视频帧率 | 30 |
| videoBitRate | Int | 视频码率 | 10Mbps |
| audioBitRate | Int | 音频码率 | 128Kbps |
| audioSampleRate | Int | 音频采样率 | 44100Hz |
| outputFormat | Int | 输出格式 | MPEG_4 |
| outputPath | String | 输出文件路径 | 必填 |
| maxDuration | Long | 最大录制时长(ms) | -1(无限制) |
| maxFileSize | Long | 最大文件大小(bytes) | -1(无限制) |
| enableAudio | Boolean | 启用音频录制 | true |

#### 3.5.3 录像流程设计

```mermaid
sequenceDiagram
    participant App as 应用层
    participant Ctrl as RecordController
    participant Engine as Camera2Engine
    participant Recorder as MediaRecorder
    participant Session as CaptureSession
    
    App->>Ctrl: startRecording(config)
    Ctrl->>Ctrl: 检查状态和权限
    Ctrl->>Recorder: 配置MediaRecorder
    Recorder->>Recorder: setVideoSource/setAudioSource
    Recorder->>Recorder: setOutputFormat
    Recorder->>Recorder: setVideoEncoder/setAudioEncoder
    Recorder->>Recorder: setVideoSize/setVideoFrameRate
    Recorder->>Recorder: setOutputFile
    Recorder->>Recorder: prepare()
    
    Ctrl->>Engine: createRecordSession(surfaces)
    Engine->>Session: 创建包含Recorder Surface的Session
    Session-->>Engine: onConfigured
    Engine->>Recorder: start()
    Engine-->>Ctrl: 录像已启动
    Ctrl-->>App: onRecordStarted()
    
    Note over App,Session: 录像进行中...
    
    App->>Ctrl: stopRecording()
    Ctrl->>Recorder: stop()
    Ctrl->>Recorder: release()
    Ctrl->>Engine: recreatePreviewSession()
    Engine-->>Ctrl: 预览恢复
    Ctrl-->>App: onRecordStopped(filePath)
```

#### 3.5.4 录像状态管理

```mermaid
stateDiagram-v2
    [*] --> Idle: 初始化
    Idle --> Preparing: startRecording()
    Preparing --> Recording: MediaRecorder准备完成
    Recording --> Paused: pauseRecording()
    Paused --> Recording: resumeRecording()
    Recording --> Stopping: stopRecording()
    Paused --> Stopping: stopRecording()
    Stopping --> Idle: 资源释放完成
    
    Recording --> Error: 录像错误
    Paused --> Error: 录像错误
    Error --> Idle: 重置
    
    note right of Preparing
        - 配置MediaRecorder
        - 创建录像Session
        - 启动录像
    end note
    
    note right of Recording
        - 视频编码中
        - 可调整参数
        - 监控文件大小/时长
    end note
    
    note right of Paused
        - API 24+ 支持
        - 暂停编码
        - 保持Session
    end note
```

### 3.6 StateManager（状态管理器）

#### 3.6.1 职责定义
- 维护相机框架的全局状态机
- 确保状态转换的合法性和一致性
- 提供状态查询和监听能力
- 协调各Controller的状态同步

#### 3.6.2 状态定义

```mermaid
stateDiagram-v2
    [*] --> UNINITIALIZED: 创建
    UNINITIALIZED --> INITIALIZED: initialize()
    INITIALIZED --> OPENING: openCamera()
    OPENING --> OPENED: 打开成功
    OPENING --> ERROR: 打开失败
    OPENED --> PREVIEWING: startPreview()
    PREVIEWING --> OPENED: stopPreview()
    PREVIEWING --> CAPTURING: takePicture()
    CAPTURING --> PREVIEWING: 拍照完成
    PREVIEWING --> RECORDING: startRecording()
    RECORDING --> PREVIEWING: stopRecording()
    RECORDING --> RECORD_PAUSED: pauseRecording()
    RECORD_PAUSED --> RECORDING: resumeRecording()
    OPENED --> CLOSING: closeCamera()
    PREVIEWING --> CLOSING: closeCamera()
    CLOSING --> INITIALIZED: 关闭完成
    ERROR --> INITIALIZED: reset()
    INITIALIZED --> RELEASED: release()
    RELEASED --> [*]
    
    note right of UNINITIALIZED
        未初始化状态
        等待框架初始化
    end note
    
    note right of OPENED
        相机已打开
        可进行预览/拍照/录像
    end note
    
    note right of PREVIEWING
        预览中
        可进行拍照/录像
    end note
    
    note right of CAPTURING
        拍照中
        暂时阻塞其他操作
    end note
    
    note right of RECORDING
        录像中
        不可拍照，可调整参数
    end note
```

#### 3.6.3 状态枚举定义

| 状态 | 说明 | 允许的操作 |
|------|------|-----------|
| **UNINITIALIZED** | 未初始化 | initialize |
| **INITIALIZED** | 已初始化 | openCamera, release |
| **OPENING** | 打开中 | - (等待回调) |
| **OPENED** | 已打开 | startPreview, closeCamera, 参数设置 |
| **PREVIEWING** | 预览中 | stopPreview, takePicture, startRecording, 参数设置 |
| **CAPTURING** | 拍照中 | - (等待完成) |
| **RECORDING** | 录像中 | stopRecording, pauseRecording, 参数设置 |
| **RECORD_PAUSED** | 录像暂停 | resumeRecording, stopRecording |
| **CLOSING** | 关闭中 | - (等待回调) |
| **ERROR** | 错误状态 | reset, release |
| **RELEASED** | 已释放 | - (终止状态) |

#### 3.6.4 状态转换规则

**合法转换表**
| 当前状态 | 目标状态 | 触发条件 |
|---------|---------|---------|
| UNINITIALIZED | INITIALIZED | initialize()成功 |
| INITIALIZED | OPENING | openCamera()调用 |
| OPENING | OPENED | 相机打开回调成功 |
| OPENING | ERROR | 相机打开失败 |
| OPENED | PREVIEWING | startPreview()成功 |
| PREVIEWING | CAPTURING | takePicture()调用 |
| CAPTURING | PREVIEWING | 拍照完成 |
| PREVIEWING | RECORDING | startRecording()成功 |
| RECORDING | RECORD_PAUSED | pauseRecording()成功 |
| RECORD_PAUSED | RECORDING | resumeRecording()成功 |
| RECORDING | PREVIEWING | stopRecording()成功 |
| PREVIEWING | OPENED | stopPreview()成功 |
| OPENED/PREVIEWING | CLOSING | closeCamera()调用 |
| CLOSING | INITIALIZED | 关闭完成 |
| ERROR | INITIALIZED | reset()成功 |
| 任意状态 | ERROR | 发生错误 |
| INITIALIZED | RELEASED | release()调用 |

### 3.7 ErrorHandler（错误处理器）

#### 3.7.1 职责定义
- 定义统一的错误分类和错误码
- 提供错误的捕获、分类、上报机制
- 支持错误的自动恢复和降级策略
- 记录错误日志用于调试和分析

#### 3.7.2 错误分类

```mermaid
graph TB
    Error[CameraError] --> SystemError[系统错误]
    Error --> HardwareError[硬件错误]
    Error --> ConfigError[配置错误]
    Error --> StateError[状态错误]
    Error --> OperationError[操作错误]
    Error --> ResourceError[资源错误]
    
    SystemError --> SE1[权限不足]
    SystemError --> SE2[API不支持]
    SystemError --> SE3[系统服务异常]
    
    HardwareError --> HE1[相机占用]
    HardwareError --> HE2[设备断开]
    HardwareError --> HE3[硬件故障]
    HardwareError --> HE4[相机不可用]
    
    ConfigError --> CE1[参数无效]
    ConfigError --> CE2[尺寸不支持]
    ConfigError --> CE3[格式不支持]
    
    StateError --> STE1[状态转换非法]
    StateError --> STE2[操作时机错误]
    
    OperationError --> OE1[打开失败]
    OperationError --> OE2[拍照失败]
    OperationError --> OE3[录像失败]
    OperationError --> OE4[对焦失败]
    
    ResourceError --> RE1[Surface无效]
    ResourceError --> RE2[内存不足]
    ResourceError --> RE3[存储空间不足]
```

#### 3.7.3 错误码定义

| 错误码 | 错误类型 | 说明 | 恢复策略 |
|--------|---------|------|---------|
| **1xxx - 系统错误** |
| 1001 | PERMISSION_DENIED | 相机权限被拒绝 | 引导用户授权 |
| 1002 | PERMISSION_DISABLED | 相机权限被禁用 | 跳转系统设置 |
| 1003 | API_NOT_SUPPORTED | API级别不支持 | 降级到Camera1 |
| 1004 | SYSTEM_SERVICE_ERROR | 系统服务异常 | 重试或提示重启 |
| **2xxx - 硬件错误** |
| 2001 | CAMERA_IN_USE | 相机被占用 | 等待释放或提示关闭其他应用 |
| 2002 | CAMERA_DISCONNECTED | 相机断开 | 尝试重新连接 |
| 2003 | CAMERA_DISABLED | 相机被禁用 | 提示用户 |
| 2004 | CAMERA_ERROR | 相机硬件错误 | 重启应用或设备 |
| 2005 | MAX_CAMERAS_IN_USE | 超过最大相机数量 | 释放其他相机 |
| **3xxx - 配置错误** |
| 3001 | INVALID_PARAMETER | 参数无效 | 使用默认值 |
| 3002 | SIZE_NOT_SUPPORTED | 尺寸不支持 | 选择最接近的支持尺寸 |
| 3003 | FORMAT_NOT_SUPPORTED | 格式不支持 | 使用默认格式 |
| 3004 | CAMERA_ID_NOT_FOUND | 相机ID不存在 | 使用默认相机 |
| **4xxx - 状态错误** |
| 4001 | ILLEGAL_STATE_TRANSITION | 非法状态转换 | 提示当前状态 |
| 4002 | OPERATION_NOT_ALLOWED | 当前状态不允许操作 | 等待状态就绪 |
| 4003 | CAMERA_NOT_OPENED | 相机未打开 | 先打开相机 |
| **5xxx - 操作错误** |
| 5001 | OPEN_FAILED | 打开相机失败 | 重试 |
| 5002 | CONFIGURE_FAILED | 配置Session失败 | 重试或降级配置 |
| 5003 | CAPTURE_FAILED | 拍照失败 | 重试 |
| 5004 | RECORD_START_FAILED | 录像启动失败 | 检查配置 |
| 5005 | FOCUS_FAILED | 对焦失败 | 继续拍摄或重试 |
| **6xxx - 资源错误** |
| 6001 | INVALID_SURFACE | Surface无效 | 重新创建Surface |
| 6002 | OUT_OF_MEMORY | 内存不足 | 释放资源 |
| 6003 | STORAGE_FULL | 存储空间不足 | 提示清理空间 |
| 6004 | FILE_IO_ERROR | 文件读写错误 | 检查权限和路径 |

#### 3.7.4 错误处理流程

```mermaid
flowchart TD
    Start([错误发生]) --> Capture[捕获错误]
    Capture --> Classify[错误分类]
    Classify --> Log[记录日志]
    Log --> Notify[通知上层]
    Notify --> Analyze{可自动恢复?}
    
    Analyze -->|是| AutoRecover[执行恢复策略]
    AutoRecover --> CheckResult{恢复成功?}
    CheckResult -->|成功| Resume[恢复正常流程]
    CheckResult -->|失败| ReportFail[上报恢复失败]
    
    Analyze -->|否| CheckCritical{严重错误?}
    CheckCritical -->|是| ForceClean[强制清理资源]
    CheckCritical -->|否| GracefulHandle[优雅处理]
    
    ForceClean --> ReportCritical[上报严重错误]
    GracefulHandle --> ReportNormal[上报普通错误]
    
    Resume --> End([结束])
    ReportFail --> End
    ReportCritical --> End
    ReportNormal --> End
```

### 3.8 ConfigManager（配置管理器）

#### 3.8.1 职责定义
- 管理相机参数的配置和持久化
- 提供参数验证和边界检查
- 支持配置的导入导出
- 缓存相机能力特性，提供能力查询接口

#### 3.8.2 配置类型

| 配置类别 | 配置项 | 说明 |
|---------|-------|------|
| **基础配置** | cameraFacing | 相机方向（前置/后置） |
| | preferCamera2 | 优先使用Camera2 |
| **预览配置** | previewSize | 预览尺寸 |
| | previewFormat | 预览格式 |
| **拍照配置** | captureSize | 拍照尺寸 |
| | imageFormat | 图片格式 |
| | imageQuality | 图片质量 |
| **录像配置** | videoSize | 视频尺寸 |
| | videoFrameRate | 视频帧率 |
| | videoBitRate | 视频码率 |
| | audioEnabled | 启用音频 |
| **相机参数** | flashMode | 闪光灯模式 |
| | focusMode | 对焦模式 |
| | exposureCompensation | 曝光补偿 |
| | whiteBalance | 白平衡模式 |
| | zoomRatio | 缩放比例 |
| | sceneMode | 场景模式 |
| | colorEffect | 色彩效果 |
| | antibanding | 抗闪烁模式 |

#### 3.8.3 相机参数设计

**闪光灯模式**
| 模式 | Camera2对应值 | 说明 |
|------|--------------|------|
| OFF | FLASH_MODE_OFF | 关闭 |
| ON | FLASH_MODE_SINGLE | 强制开启 |
| AUTO | FLASH_MODE_AUTO | 自动 |
| TORCH | FLASH_MODE_TORCH | 常亮（手电筒） |
| RED_EYE | FLASH_MODE_RED_EYE | 防红眼 |

**对焦模式**
| 模式 | Camera2对应值 | 说明 |
|------|--------------|------|
| AUTO | AF_MODE_AUTO | 自动对焦 |
| CONTINUOUS_PICTURE | AF_MODE_CONTINUOUS_PICTURE | 连续对焦（拍照） |
| CONTINUOUS_VIDEO | AF_MODE_CONTINUOUS_VIDEO | 连续对焦（录像） |
| MACRO | AF_MODE_MACRO | 微距 |
| OFF | AF_MODE_OFF | 关闭（手动） |

**白平衡模式**
| 模式 | Camera2对应值 | 说明 |
|------|--------------|------|
| AUTO | AWB_MODE_AUTO | 自动 |
| INCANDESCENT | AWB_MODE_INCANDESCENT | 白炽灯 |
| FLUORESCENT | AWB_MODE_FLUORESCENT | 荧光灯 |
| DAYLIGHT | AWB_MODE_DAYLIGHT | 日光 |
| CLOUDY | AWB_MODE_CLOUDY_DAYLIGHT | 阴天 |
| SHADE | AWB_MODE_SHADE | 阴影 |

**场景模式**
| 模式 | Camera2对应值 | 说明 |
|------|--------------|------|
| DISABLED | SCENE_MODE_DISABLED | 禁用场景模式 |
| PORTRAIT | SCENE_MODE_PORTRAIT | 人像 |
| LANDSCAPE | SCENE_MODE_LANDSCAPE | 风景 |
| NIGHT | SCENE_MODE_NIGHT | 夜景 |
| NIGHT_PORTRAIT | SCENE_MODE_NIGHT_PORTRAIT | 夜间人像 |
| SPORTS | SCENE_MODE_SPORTS | 运动 |
| SUNSET | SCENE_MODE_SUNSET | 日落 |
| FIREWORKS | SCENE_MODE_FIREWORKS | 烟花 |

#### 3.8.4 参数验证流程

```mermaid
flowchart TD
    Start([设置参数]) --> CheckState{相机状态检查}
    CheckState -->|状态不允许| Error1[返回状态错误]
    CheckState -->|状态允许| GetCapability[获取相机能力]
    GetCapability --> CheckSupport{参数支持检查}
    CheckSupport -->|不支持| Error2[返回不支持错误]
    CheckSupport -->|支持| CheckRange{范围检查}
    CheckRange -->|超出范围| Adjust[调整到有效范围]
    CheckRange -->|范围内| Apply
    Adjust --> Apply[应用参数]
    Apply --> UpdateRequest[更新CaptureRequest]
    UpdateRequest --> Success[设置成功]
    Success --> End([结束])
    Error1 --> End
    Error2 --> End
```

### 3.9 ThreadManager（线程管理器）

#### 3.9.1 职责定义
- 管理相机操作相关的后台线程
- 提供Handler用于Camera2回调处理
- 确保线程的正确启动和停止
- 避免主线程阻塞

#### 3.9.2 线程模型

```mermaid
graph TB
    MainThread[主线程 UI Thread] 
    CameraThread[相机线程 Camera Thread]
    CallbackThread[回调线程 Callback Thread]
    IOThread[IO线程 IO Thread]
    
    MainThread -->|UI操作| UI[用户界面更新]
    MainThread -->|调用API| API[CameraManager API]
    
    CameraThread -->|相机操作| DeviceOp[设备操作]
    CameraThread -->|Session管理| SessionOp[Session操作]
    
    CallbackThread -->|处理回调| StateCallback[StateCallback]
    CallbackThread -->|处理回调| CaptureCallback[CaptureCallback]
    
    IOThread -->|图片保存| SaveImage[保存图片]
    IOThread -->|文件读写| FileIO[文件IO]
    
    API -.->|异步调用| CameraThread
    DeviceOp -.->|回调| CallbackThread
    CaptureCallback -.->|保存任务| IOThread
    CallbackThread -.->|结果通知| MainThread
```

#### 3.9.3 线程职责

| 线程 | 职责 | 优先级 |
|------|------|--------|
| **主线程** | UI更新、用户交互、API调用入口 | NORMAL |
| **相机线程** | CameraDevice/Session操作、Request发送 | HIGH |
| **回调线程** | 处理Camera2各种Callback | HIGH |
| **IO线程** | 图片/视频文件保存、读取 | BACKGROUND |

## 4. 高级功能设计

### 4.1 手动对焦（触摸对焦）

#### 4.1.1 功能流程

```mermaid
sequenceDiagram
    participant User as 用户
    participant View as PreviewView
    participant Manager as CameraManager
    participant Engine as Camera2Engine
    participant Session as CaptureSession
    
    User->>View: 触摸屏幕(x, y)
    View->>View: 转换为相机坐标系
    View->>Manager: focusAt(x, y)
    Manager->>Engine: triggerFocusAt(x, y)
    Engine->>Engine: 构建AF区域MeteringRectangle
    Engine->>Session: capture(afRequest with AF_TRIGGER_START)
    Session-->>Engine: onCaptureStarted
    Session-->>Engine: onCaptureProgressing (AF_STATE_ACTIVE_SCAN)
    Session-->>Engine: onCaptureCompleted (AF_STATE_FOCUSED_LOCKED)
    Engine-->>Manager: onFocusCompleted(success)
    Manager->>View: 显示对焦成功指示器
    View-->>User: 对焦框变绿
```

#### 4.1.2 坐标转换

触摸坐标需要从View坐标系转换到相机传感器坐标系：

**转换步骤**
1. 获取View触摸坐标 (viewX, viewY)
2. 考虑View的缩放和偏移
3. 根据设备方向旋转坐标
4. 转换到传感器Active Array坐标系
5. 构建MeteringRectangle（对焦区域）

**MeteringRectangle参数**
| 参数 | 说明 | 推荐值 |
|------|------|--------|
| x, y | 矩形中心坐标 | 触摸点对应的传感器坐标 |
| width, height | 矩形尺寸 | 传感器分辨率的10%-15% |
| weight | 权重 | 1000（最大） |

### 4.2 手动曝光调整

#### 4.2.1 曝光补偿

通过调整`CONTROL_AE_EXPOSURE_COMPENSATION`参数实现：

| 参数 | 说明 |
|------|------|
| 范围 | 从CameraCharacteristics获取（通常-6到+6） |
| 步长 | 从CameraCharacteristics获取（通常1/3 EV或1/2 EV） |
| 效果 | 正值增加亮度，负值降低亮度 |

#### 4.2.2 曝光锁定

```mermaid
stateDiagram-v2
    [*] --> AutoExposure: 初始状态
    AutoExposure --> Locked: lockExposure()
    Locked --> AutoExposure: unlockExposure()
    
    note right of AutoExposure
        AE_LOCK = false
        相机自动调整曝光
    end note
    
    note right of Locked
        AE_LOCK = true
        曝光参数固定
    end note
```

### 4.3 缩放控制

#### 4.3.1 数字缩放

Camera2通过裁剪传感器区域实现数字缩放：

**实现方式**
- 修改`SCALER_CROP_REGION`参数
- 缩小裁剪区域实现放大效果

**缩放范围计算**
| 参数 | 获取方式 |
|------|---------|
| maxZoom | CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM |
| activeArray | CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE |
| cropRegion | 根据zoomRatio计算裁剪区域 |

**缩放公式**
```
cropWidth = activeArrayWidth / zoomRatio
cropHeight = activeArrayHeight / zoomRatio
cropX = (activeArrayWidth - cropWidth) / 2
cropY = (activeArrayHeight - cropHeight) / 2
```

#### 4.3.2 平滑缩放

为提供流畅的缩放体验，需要：
1. 监听用户手势（双指缩放）
2. 逐步调整SCALER_CROP_REGION
3. 限制缩放速度，避免突变

### 4.4 人脸检测

#### 4.4.1 启用人脸检测

**配置参数**
| 参数 | 值 | 说明 |
|------|-----|------|
| STATISTICS_FACE_DETECT_MODE | FACE_DETECT_MODE_SIMPLE | 简单检测（位置） |
| | FACE_DETECT_MODE_FULL | 完整检测（位置+特征点） |

#### 4.4.2 获取人脸信息

从`CaptureResult`中获取：
- `STATISTICS_FACES`: Face对象数组
- Face包含：矩形区域、置信度、特征点（眼睛、嘴巴）

#### 4.4.3 应用场景
- 自动对焦到人脸
- 美颜处理
- 人像模式景深效果

### 4.5 RAW格式拍摄

#### 4.5.1 RAW格式支持检测

检查`CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES`是否包含`REQUEST_AVAILABLE_CAPABILITIES_RAW`

#### 4.5.2 RAW拍摄流程

1. 创建RAW格式的ImageReader (ImageFormat.RAW_SENSOR)
2. 将RAW ImageReader的Surface加入Session
3. 拍照时同时输出JPEG和RAW
4. 使用DngCreator将RAW数据保存为DNG格式

**RAW拍摄配置**
| 配置项 | 说明 |
|--------|------|
| 格式 | ImageFormat.RAW_SENSOR |
| 尺寸 | 传感器原始分辨率 |
| 输出 | DNG文件（包含RAW数据和元数据） |

## 5. 兼容性设计

### 5.1 Camera1兼容

#### 5.1.1 兼容策略

```mermaid
flowchart TD
    Start([应用启动]) --> CheckAPI{API Level >= 21?}
    CheckAPI -->|是| PreferCamera2{用户偏好Camera2?}
    CheckAPI -->|否| UseCamera1[使用Camera1Engine]
    
    PreferCamera2 -->|是| CheckSupport{设备支持Camera2?}
    PreferCamera2 -->|否| UseCamera1
    
    CheckSupport -->|完全支持| UseCamera2[使用Camera2Engine]
    CheckSupport -->|部分支持| CheckLevel{支持级别}
    CheckSupport -->|不支持| UseCamera1
    
    CheckLevel -->|LEGACY| UseCamera1
    CheckLevel -->|LIMITED| Decide{根据功能需求}
    CheckLevel -->|FULL/LEVEL_3| UseCamera2
    
    Decide -->|需要高级功能| UseCamera2
    Decide -->|基础功能| UseCamera1
    
    UseCamera2 --> End([初始化完成])
    UseCamera1 --> End
```

#### 5.1.2 Camera2支持级别

| 级别 | 说明 | 建议 |
|------|------|------|
| **LEGACY** | 仅向后兼容Camera1，功能受限 | 使用Camera1 |
| **LIMITED** | 部分Camera2功能，不支持手动控制 | 根据需求选择 |
| **FULL** | 完整Camera2功能，支持手动控制 | 使用Camera2 |
| **LEVEL_3** | 最高级别，支持YUV重处理、RAW等 | 使用Camera2 |

#### 5.1.3 Camera1Engine设计

**核心接口映射**
| 功能 | Camera2实现 | Camera1实现 |
|------|------------|------------|
| 打开相机 | CameraManager.openCamera | Camera.open |
| 设置预览 | CaptureSession.setRepeatingRequest | Camera.setPreviewDisplay + startPreview |
| 拍照 | Session.capture | Camera.takePicture |
| 录像 | MediaRecorder + Session | MediaRecorder + Camera |
| 对焦 | AF_TRIGGER_START | Camera.autoFocus |
| 闪光灯 | FLASH_MODE | Parameters.setFlashMode |

**局限性**
- Camera1不支持细粒度的手动控制
- 回调机制较简单，状态管理需自行实现
- 性能和灵活性不如Camera2

### 5.2 不同Android版本适配

#### 5.2.1 版本特性差异

| Android版本 | API Level | Camera2新增特性 |
|------------|-----------|----------------|
| **5.0** | 21 | Camera2 API引入 |
| **6.0** | 23 | 运行时权限 |
| **7.0** | 24 | MediaRecorder暂停/恢复录像 |
| **9.0** | 28 | 多摄像头支持、逻辑相机 |
| **10.0** | 29 | 动态深度、超广角失真校正 |
| **11.0** | 30 | ConcurrentCamera、Extensions API |
| **12.0** | 31 | 改进的夜景模式、10-bit HDR |

#### 5.2.2 权限适配

**Android 6.0+运行时权限**
```mermaid
flowchart TD
    Start([请求相机权限]) --> Check{检查权限}
    Check -->|已授权| Success[权限已获得]
    Check -->|未授权| ShouldShow{需要说明?}
    ShouldShow -->|是| ShowRationale[显示权限说明]
    ShouldShow -->|否| RequestPerm[请求权限]
    ShowRationale --> RequestPerm
    RequestPerm --> WaitResult{用户选择}
    WaitResult -->|同意| Success
    WaitResult -->|拒绝| CheckNever{勾选不再询问?}
    CheckNever -->|是| GotoSettings[引导到系统设置]
    CheckNever -->|否| Denied[权限被拒绝]
    Success --> End([继续流程])
    Denied --> End
    GotoSettings --> End
```

**所需权限列表**
| 权限 | 说明 | 必需性 |
|------|------|--------|
| CAMERA | 相机访问 | 必需 |
| RECORD_AUDIO | 录音（录像时） | 录像必需 |
| WRITE_EXTERNAL_STORAGE | 写入存储（API<29） | 可选 |
| READ_EXTERNAL_STORAGE | 读取存储（API<29） | 可选 |

### 5.3 设备碎片化处理

#### 5.3.1 常见问题及对策

| 问题 | 表现 | 解决方案 |
|------|------|---------|
| **Surface尺寸限制** | 某些设备不支持某些尺寸组合 | 遍历支持列表，选择最接近的 |
| **预览旋转错误** | 预览画面旋转90度 | 正确计算displayRotation和sensorOrientation |
| **帧率不稳定** | 预览卡顿 | 降低预览分辨率，优化处理逻辑 |
| **对焦速度慢** | 对焦时间过长 | 优化AF区域大小，使用CONTINUOUS模式 |
| **相机占用未释放** | 再次打开失败 | 确保所有Session和Device正确关闭 |
| **内存溢出** | 拍照或录像时OOM | 及时释放Bitmap，限制图片尺寸 |

#### 5.3.2 设备测试矩阵

建议覆盖的测试维度：
- **品牌**：Samsung、Huawei、Xiaomi、OPPO、VIVO、Google Pixel
- **Android版本**：5.0、6.0、7.0、8.0、9.0、10.0、11.0、12.0+
- **Camera2支持级别**：LEGACY、LIMITED、FULL、LEVEL_3
- **屏幕方向**：竖屏、横屏
- **相机类型**：前置、后置、多摄

## 6. 性能优化

### 6.1 内存优化

#### 6.1.1 优化策略

| 策略 | 说明 | 效果 |
|------|------|------|
| **及时释放资源** | CameraDevice、Session、ImageReader用完立即关闭 | 避免资源泄漏 |
| **复用对象** | 复用CaptureRequest.Builder | 减少对象创建 |
| **控制ImageReader缓冲** | maxImages设为2-3 | 平衡性能和内存 |
| **异步处理** | 图片保存放到IO线程 | 避免主线程阻塞 |
| **Bitmap优化** | 使用inSampleSize缩放，及时recycle | 降低内存峰值 |
| **YUV处理优化** | 使用RenderScript或原生代码 | 提高处理效率 |

#### 6.1.2 内存监控

关键监控点：
- ImageReader缓冲区占用
- Bitmap内存占用
- Native层内存（Camera HAL）
- 总内存使用趋势

### 6.2 启动速度优化

#### 6.2.1 优化目标

| 阶段 | 目标耗时 | 优化措施 |
|------|---------|---------|
| **权限检查** | <10ms | 缓存权限状态 |
| **相机打开** | <300ms | 异步打开，显示加载动画 |
| **Session配置** | <200ms | 预创建Surface，减少配置项 |
| **首帧显示** | <500ms | 优化预览尺寸选择 |

#### 6.2.2 延迟加载

非关键功能延迟初始化：
- 人脸检测（预览稳定后启用）
- 录像组件（真正需要时初始化）
- 高级图像处理（按需加载）

### 6.3 功耗优化

| 优化项 | 说明 |
|--------|------|
| **降低帧率** | 预览帧率降到30fps或更低 |
| **减少重复Request** | 只在参数变化时更新Request |
| **关闭不用的功能** | 不用人脸检测、HDR时关闭 |
| **及时停止预览** | 应用进入后台立即停止预览 |
| **避免连续拍照** | 限制拍照频率 |

### 6.4 帧率优化

#### 6.4.1 预览帧率控制

通过`CONTROL_AE_TARGET_FPS_RANGE`设置目标帧率范围：

| 场景 | 推荐帧率 | 说明 |
|------|---------|------|
| 普通预览 | 30fps | 平衡流畅度和功耗 |
| 高帧率预览 | 60fps | 运动场景，消耗更多资源 |
| 省电模式 | 15-24fps | 降低功耗 |
| 慢动作录像 | 120/240fps | 需要硬件支持 |

#### 6.4.2 帧率稳定性

确保帧率稳定的措施：
- 选择设备支持的帧率范围
- 避免预览回调中的耗时操作
- 使用合适的预览尺寸
- 减少渲染复杂度

## 7. 测试策略

### 7.1 单元测试

#### 7.1.1 测试范围

| 测试对象 | 测试要点 |
|---------|---------|
| **StateManager** | 状态转换逻辑、非法转换拦截 |
| **ConfigManager** | 参数验证、边界检查、默认值 |
| **ErrorHandler** | 错误分类、错误码映射、恢复策略 |
| **工具类** | 坐标转换、尺寸计算、格式转换 |

#### 7.1.2 测试框架
- **JUnit**: 基础单元测试
- **Mockito**: Mock Camera API依赖
- **Robolectric**: Android组件测试

### 7.2 集成测试

#### 7.2.1 测试场景

| 场景 | 验证点 |
|------|--------|
| **相机生命周期** | 打开→预览→拍照→关闭 |
| **切换摄像头** | 前后摄像头切换流程 |
| **预览+拍照** | 预览中拍照，拍照后恢复预览 |
| **预览+录像** | 预览中录像，录像中调参数 |
| **错误恢复** | 相机占用、断开连接后恢复 |
| **并发控制** | 快速连续操作不崩溃 |

#### 7.2.2 测试工具
- **Espresso**: UI自动化测试
- **UIAutomator**: 跨应用测试

### 7.3 性能测试

#### 7.3.1 测试指标

| 指标 | 目标值 | 测量方法 |
|------|--------|---------|
| **首帧延迟** | <500ms | 从openCamera到首帧显示 |
| **拍照延迟** | <300ms | 从点击到图片保存 |
| **内存占用** | <100MB | 运行时最大内存 |
| **帧率** | ≥30fps | 预览帧率监控 |
| **CPU占用** | <20% | 预览时平均CPU |

#### 7.3.2 测试工具
- **Android Profiler**: CPU、内存、网络监控
- **Systrace**: 系统级性能分析
- **Perfetto**: 新一代性能追踪工具

### 7.4 兼容性测试

#### 7.4.1 测试矩阵

重点测试组合：
- 不同Camera2支持级别设备
- 不同Android版本
- 不同屏幕分辨率和DPI
- 不同传感器方向
- 前置/后置摄像头

#### 7.4.2 测试平台
- **Firebase Test Lab**: 云端真机测试
- **本地真机**: 覆盖主流品牌型号

## 8. API使用示例

### 8.1 基础使用流程

**初始化框架**
```
步骤1：创建CameraManager实例
- 传入Application Context
- 配置preferCamera2=true
- 设置日志开关

步骤2：设置回调监听器
- 设置CameraStateCallback监听相机状态
- 设置PreviewCallback监听预览状态
- 设置CaptureCallback监听拍照结果
- 设置RecordCallback监听录像状态

步骤3：初始化
- 调用initialize()方法
- 等待初始化完成回调
```

**打开相机并预览**
```
步骤1：准备预览Surface
- 在布局中放置TextureView或SurfaceView
- 等待Surface可用

步骤2：打开相机
- 调用openCamera(CameraFacing.BACK)
- 等待onOpened回调

步骤3：启动预览
- 传入预览Surface
- 调用startPreview(surface)
- 等待onPreviewStarted回调
```

**拍照**
```
步骤1：配置拍照参数
- 设置imageFormat、imageQuality、captureSize
- 设置保存路径

步骤2：执行拍照
- 调用takePicture(config)
- 监听onCaptureStarted、onCaptureCompleted回调

步骤3：处理结果
- 从回调中获取图片数据或文件路径
- 显示或分享图片
```

**录像**
```
步骤1：配置录像参数
- 设置videoSize、frameRate、bitRate
- 设置输出文件路径
- 选择是否启用音频

步骤2：开始录像
- 调用startRecording(config)
- 监听onRecordStarted回调

步骤3：停止录像
- 调用stopRecording()
- 监听onRecordStopped回调，获取视频文件路径
```

**释放资源**
```
步骤1：停止预览
- 调用stopPreview()

步骤2：关闭相机
- 调用closeCamera()

步骤3：释放框架
- 调用release()
- 所有资源被清理
```

### 8.2 高级功能示例

**触摸对焦**
```
步骤1：监听PreviewView触摸事件
- 获取触摸坐标(viewX, viewY)

步骤2：触发对焦
- 调用focusAt(viewX, viewY)
- 坐标会自动转换为相机坐标系

步骤3：显示对焦指示器
- 监听onFocusStarted回调，显示对焦框
- 监听onFocusCompleted回调，更新对焦框状态（成功/失败）
```

**调整曝光**
```
步骤1：获取曝光范围
- 调用getCameraCapabilities()
- 获取exposureCompensationRange

步骤2：设置曝光补偿
- 调用setExposureCompensation(value)
- value在支持范围内，正值增加亮度

步骤3：锁定曝光
- 调用lockExposure()
- 曝光参数固定，不再自动调整
- 调用unlockExposure()恢复自动曝光
```

**缩放控制**
```
步骤1：获取最大缩放倍数
- 调用getCameraCapabilities()
- 获取maxZoomRatio（如10.0表示最大10倍）

步骤2：设置缩放
- 调用setZoomRatio(ratio)
- ratio在1.0到maxZoomRatio之间

步骤3：平滑缩放（手势）
- 监听双指缩放手势
- 逐步调用setZoomRatio更新缩放
```

**切换摄像头**
```
步骤1：检查是否有多个摄像头
- 调用getCameraCapabilities()
- 检查是否同时有前置和后置

步骤2：切换
- 调用switchCamera()
- 自动停止当前预览，切换相机，恢复预览

步骤3：监听状态
- onClosed回调表示旧相机关闭
- onOpened回调表示新相机打开
- onPreviewStarted回调表示新预览启动
```

### 8.3 错误处理示例

**处理相机打开失败**
```
场景：相机被其他应用占用

监听：CameraStateCallback.onError(errorCode, message)
判断：errorCode == CAMERA_IN_USE
处理：
1. 提示用户："相机正被其他应用使用，请关闭后重试"
2. 提供重试按钮
3. 或降级到Camera1（如果支持）
```

**处理权限被拒绝**
```
场景：用户拒绝相机权限

监听：CameraStateCallback.onError(errorCode, message)
判断：errorCode == PERMISSION_DENIED
处理：
1. 检查是否勾选"不再询问"
2. 如果是，引导用户到系统设置
3. 如果否，显示权限说明并再次请求
```

**处理拍照失败**
```
场景：拍照时出现错误

监听：CaptureCallback.onCaptureFailed(errorCode, message)
判断：errorCode == CAPTURE_FAILED
处理：
1. 提示用户："拍照失败，请重试"
2. 记录错误日志用于分析
3. 自动重试一次（可选）
```

## 9. 关键流程时序图

### 9.1 完整拍照流程

```mermaid
sequenceDiagram
    participant App as 应用
    participant Manager as CameraManager
    participant Preview as PreviewController
    participant Capture as CaptureController
    participant Engine as Camera2Engine
    participant State as StateManager
    participant Session as CaptureSession
    participant Reader as ImageReader
    
    App->>Manager: initialize()
    Manager->>State: 初始化状态机
    Manager->>Engine: 创建引擎
    State-->>App: 初始化完成
    
    App->>Manager: openCamera(BACK)
    Manager->>State: 检查状态
    State-->>Manager: 允许
    Manager->>Engine: open(cameraId)
    State->>State: INITIALIZED → OPENING
    Engine-->>Manager: onOpened
    State->>State: OPENING → OPENED
    Manager-->>App: CameraStateCallback.onOpened()
    
    App->>Manager: startPreview(surface)
    Manager->>State: 检查状态
    State-->>Manager: 允许
    Manager->>Preview: startPreview(surface)
    Preview->>Engine: createPreviewSession(surface)
    Engine->>Session: createCaptureSession
    Session-->>Engine: onConfigured
    Engine->>Session: setRepeatingRequest(previewRequest)
    State->>State: OPENED → PREVIEWING
    Preview-->>Manager: onPreviewStarted
    Manager-->>App: PreviewCallback.onPreviewStarted()
    
    App->>Manager: takePicture(config)
    Manager->>State: 检查状态
    State-->>Manager: 允许
    Manager->>Capture: takePicture(config)
    State->>State: PREVIEWING → CAPTURING
    
    Capture->>Engine: triggerAutoFocus()
    Engine->>Session: capture(afTriggerRequest)
    Session-->>Engine: AF_STATE_ACTIVE_SCAN
    Session-->>Engine: AF_STATE_FOCUSED_LOCKED
    Engine-->>Capture: onFocusLocked
    
    Capture->>Engine: triggerPrecapture()
    Engine->>Session: capture(aePrecaptureRequest)
    Session-->>Engine: AE_STATE_PRECAPTURE
    Session-->>Engine: AE_STATE_CONVERGED
    Engine-->>Capture: onAEConverged
    
    Capture->>Engine: captureStillImage()
    Engine->>Session: capture(stillCaptureRequest)
    Session-->>Reader: onImageAvailable
    Reader-->>Engine: Image对象
    Engine->>Engine: 保存图片到文件
    Engine-->>Capture: ImageData
    
    Capture->>Engine: unlockFocusAndResumePreview()
    Engine->>Session: setRepeatingRequest(previewRequest)
    State->>State: CAPTURING → PREVIEWING
    Capture-->>Manager: onCaptureCompleted
    Manager-->>App: CaptureCallback.onCaptureCompleted(ImageData)
```

### 9.2 录像流程

```mermaid
sequenceDiagram
    participant App as 应用
    participant Manager as CameraManager
    participant Record as RecordController
    participant Engine as Camera2Engine
    participant State as StateManager
    participant Recorder as MediaRecorder
    participant Session as CaptureSession
    
    Note over App,Session: 假设相机已打开并预览中
    
    App->>Manager: startRecording(config)
    Manager->>State: 检查状态
    State-->>Manager: 允许（当前PREVIEWING）
    Manager->>Record: startRecording(config)
    
    Record->>Recorder: 配置MediaRecorder
    Recorder->>Recorder: setVideoSource(SURFACE)
    Recorder->>Recorder: setAudioSource(MIC)
    Recorder->>Recorder: setOutputFormat(MPEG_4)
    Recorder->>Recorder: setVideoEncoder(H264)
    Recorder->>Recorder: setAudioEncoder(AAC)
    Recorder->>Recorder: setVideoSize/FrameRate/BitRate
    Recorder->>Recorder: setOutputFile(path)
    Recorder->>Recorder: prepare()
    
    Record->>Engine: createRecordSession(previewSurface, recorderSurface)
    Engine->>Session: 重新创建Session（包含两个Surface）
    Session-->>Engine: onConfigured
    
    Engine->>Session: setRepeatingRequest(包含previewTarget和recordTarget)
    Engine->>Recorder: start()
    State->>State: PREVIEWING → RECORDING
    Record-->>Manager: onRecordStarted
    Manager-->>App: RecordCallback.onRecordStarted()
    
    Note over App,Session: 录像进行中，可调整参数...
    
    App->>Manager: pauseRecording()
    Manager->>Record: pauseRecording()
    Record->>Recorder: pause() [API 24+]
    State->>State: RECORDING → RECORD_PAUSED
    Record-->>App: RecordCallback.onRecordPaused()
    
    App->>Manager: resumeRecording()
    Manager->>Record: resumeRecording()
    Record->>Recorder: resume()
    State->>State: RECORD_PAUSED → RECORDING
    Record-->>App: RecordCallback.onRecordResumed()
    
    App->>Manager: stopRecording()
    Manager->>Record: stopRecording()
    Record->>Recorder: stop()
    Record->>Recorder: release()
    
    Record->>Engine: recreatePreviewSession(previewSurface)
    Engine->>Session: 重新创建仅包含preview的Session
    Session-->>Engine: onConfigured
    Engine->>Session: setRepeatingRequest(previewRequest)
    State->>State: RECORDING → PREVIEWING
    Record-->>Manager: onRecordStopped(filePath)
    Manager-->>App: RecordCallback.onRecordStopped(filePath)
```

### 9.3 错误处理流程

```mermaid
sequenceDiagram
    participant Engine as Camera2Engine
    participant Error as ErrorHandler
    participant State as StateManager
    participant Manager as CameraManager
    participant App as 应用
    
    Engine->>Engine: 检测到错误
    Engine->>Error: handleError(exception)
    
    Error->>Error: 分类错误类型
    Error->>Error: 映射错误码
    Error->>Error: 记录日志
    
    alt 严重错误（相机断开/硬件故障）
        Error->>State: 转换到ERROR状态
        Error->>Engine: 强制清理资源
        Engine->>Engine: 关闭CameraDevice
        Engine->>Engine: 释放Session
        Error->>Manager: onCriticalError(errorCode, message)
        Manager->>App: CameraStateCallback.onError(errorCode, message)
        
    else 可恢复错误（拍照失败/对焦失败）
        Error->>Error: 判断恢复策略
        
        alt 自动重试
            Error->>Engine: retry()
            Engine->>Engine: 重新执行操作
            alt 重试成功
                Engine-->>Manager: 操作成功
                Manager-->>App: 正常回调
            else 重试失败
                Error->>Manager: onRecoverableFailed(errorCode)
                Manager->>App: 对应错误回调
            end
            
        else 降级处理
            Error->>Engine: fallback()
            Engine->>Engine: 使用降级方案
            Engine-->>Manager: 操作完成（降级）
            Manager-->>App: 正常回调+降级提示
            
        else 需用户介入
            Error->>Manager: onUserActionRequired(errorCode, message)
            Manager->>App: 显示错误提示
            App->>App: 用户操作（重试/取消/设置）
        end
    end
```

## 10. 数据模型

### 10.1 配置对象

**CameraConfig（相机配置）**
| 字段 | 类型 | 说明 |
|------|------|------|
| cameraFacing | CameraFacing | 相机方向 |
| preferCamera2 | Boolean | 优先Camera2 |
| enableLog | Boolean | 启用日志 |

**PreviewConfig（预览配置）**
| 字段 | 类型 | 说明 |
|------|------|------|
| surface | Surface | 预览Surface |
| previewSize | Size | 预览尺寸 |
| enableFrameCallback | Boolean | 启用帧回调 |
| frameFormat | Int | 帧格式 |

**CaptureConfig（拍照配置）**
| 字段 | 类型 | 说明 |
|------|------|------|
| imageFormat | Int | 图片格式 |
| imageQuality | Int | JPEG质量 |
| captureSize | Size | 拍照尺寸 |
| captureMode | CaptureMode | 拍照模式 |
| saveLocation | String? | 保存路径 |
| enableAutoFocus | Boolean | 自动对焦 |

**RecordConfig（录像配置）**
| 字段 | 类型 | 说明 |
|------|------|------|
| surface | Surface | 录像Surface |
| previewSize | Size | 预览尺寸 |
| recordSize | Size | 录像尺寸 |
| frameRate | Int | 帧率 |
| bitRate | Long | 位率 |
| enableAudio | Boolean | 启用音频 |
