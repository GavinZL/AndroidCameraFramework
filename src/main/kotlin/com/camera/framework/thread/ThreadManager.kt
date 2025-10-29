package com.camera.framework.thread

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import java.util.concurrent.Executors

/**
 * 线程管理器
 * 负责管理相机操作相关的后台线程
 */
class ThreadManager {
    
    companion object {
        private const val TAG = "ThreadManager"
        private const val CAMERA_THREAD_NAME = "CameraThread"
        private const val CALLBACK_THREAD_NAME = "CameraCallbackThread"
        private const val IO_THREAD_NAME = "CameraIOThread"
    }
    
    /** 相机操作线程 */
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    
    /** 回调处理线程 */
    private var callbackThread: HandlerThread? = null
    private var callbackHandler: Handler? = null
    
    /** IO线程池 */
    private val ioExecutor = Executors.newFixedThreadPool(2)
    
    /** 主线程Handler */
    private val mainHandler = Handler(Looper.getMainLooper())
    
    /** 是否启用日志 */
    var enableLog: Boolean = false
    
    /**
     * 初始化线程
     */
    fun initialize() {
        logInfo("Initializing threads...")
        
        // 创建相机线程
        cameraThread = HandlerThread(CAMERA_THREAD_NAME, Thread.MAX_PRIORITY).apply {
            start()
            cameraHandler = Handler(looper)
        }
        
        // 创建回调线程
        callbackThread = HandlerThread(CALLBACK_THREAD_NAME, Thread.MAX_PRIORITY).apply {
            start()
            callbackHandler = Handler(looper)
        }
        
        logInfo("Threads initialized")
    }
    
    /**
     * 获取相机Handler
     */
    fun getCameraHandler(): Handler {
        return cameraHandler ?: throw IllegalStateException("ThreadManager not initialized")
    }
    
    /**
     * 获取回调Handler
     */
    fun getCallbackHandler(): Handler {
        return callbackHandler ?: throw IllegalStateException("ThreadManager not initialized")
    }
    
    /**
     * 获取主线程Handler
     */
    fun getMainHandler(): Handler {
        return mainHandler
    }
    
    /**
     * 在相机线程执行任务
     */
    fun runOnCameraThread(task: () -> Unit) {
        cameraHandler?.post(task) ?: throw IllegalStateException("ThreadManager not initialized")
    }
    
    /**
     * 在回调线程执行任务
     */
    fun runOnCallbackThread(task: () -> Unit) {
        callbackHandler?.post(task) ?: throw IllegalStateException("ThreadManager not initialized")
    }
    
    /**
     * 在主线程执行任务
     */
    fun runOnMainThread(task: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task()
        } else {
            mainHandler.post(task)
        }
    }
    
    /**
     * 在IO线程执行任务
     */
    fun runOnIOThread(task: () -> Unit) {
        ioExecutor.execute {
            try {
                task()
            } catch (e: Exception) {
                logError("Error in IO thread: ${e.message}")
            }
        }
    }
    
    /**
     * 延迟在相机线程执行任务
     */
    fun postDelayedOnCameraThread(task: () -> Unit, delayMillis: Long) {
        cameraHandler?.postDelayed(task, delayMillis)
    }
    
    /**
     * 延迟在主线程执行任务
     */
    fun postDelayedOnMainThread(task: () -> Unit, delayMillis: Long) {
        mainHandler.postDelayed(task, delayMillis)
    }
    
    /**
     * 移除相机线程的所有任务
     */
    fun removeAllCameraThreadTasks() {
        cameraHandler?.removeCallbacksAndMessages(null)
    }
    
    /**
     * 移除回调线程的所有任务
     */
    fun removeAllCallbackThreadTasks() {
        callbackHandler?.removeCallbacksAndMessages(null)
    }
    
    /**
     * 检查是否在相机线程
     */
    fun isOnCameraThread(): Boolean {
        return Thread.currentThread() == cameraThread
    }
    
    /**
     * 检查是否在主线程
     */
    fun isOnMainThread(): Boolean {
        return Looper.myLooper() == Looper.getMainLooper()
    }
    
    /**
     * 释放线程资源
     */
    fun release() {
        logInfo("Releasing threads...")
        
        // 清除所有待处理任务
        cameraHandler?.removeCallbacksAndMessages(null)
        callbackHandler?.removeCallbacksAndMessages(null)
        mainHandler.removeCallbacksAndMessages(null)
        
        // 退出线程
        cameraThread?.quitSafely()
        callbackThread?.quitSafely()
        
        // 关闭IO线程池
        ioExecutor.shutdown()
        
        cameraThread = null
        cameraHandler = null
        callbackThread = null
        callbackHandler = null
        
        logInfo("Threads released")
    }
    
    private fun logInfo(message: String) {
        if (enableLog) {
            Log.i(TAG, message)
        }
    }
    
    private fun logError(message: String) {
        if (enableLog) {
            Log.e(TAG, message)
        }
    }
}
