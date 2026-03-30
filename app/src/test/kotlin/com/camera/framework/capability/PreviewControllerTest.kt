package com.camera.framework.capability

import org.junit.Test
import org.junit.Assert.*

/**
 * PreviewController 单元测试
 * 验证能力层的设计原则
 */
class PreviewControllerTest {
    
    @Test
    fun testPreviewControllerExists() {
        // 验证PreviewController类存在
        val className = "com.camera.framework.capability.PreviewController"
        try {
            Class.forName(className)
            assertTrue("能力层PreviewController存在", true)
        } catch (e: ClassNotFoundException) {
            fail("能力层PreviewController不存在")
        }
    }
    
    @Test
    fun testCaptureControllerExists() {
        // 验证CaptureController类存在
        val className = "com.camera.framework.capability.CaptureController"
        try {
            Class.forName(className)
            assertTrue("能力层CaptureController存在", true)
        } catch (e: ClassNotFoundException) {
            fail("能力层CaptureController不存在")
        }
    }
    
    @Test
    fun testRecordControllerExists() {
        // 验证RecordController类存在
        val className = "com.camera.framework.capability.RecordController"
        try {
            Class.forName(className)
            assertTrue("能力层RecordController存在", true)
        } catch (e: ClassNotFoundException) {
            fail("能力层RecordController不存在")
        }
    }
}
