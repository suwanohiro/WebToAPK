package com.template.webviewapp

import android.Manifest
import android.webkit.PermissionRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test

class WebPermissionHandlerTest {
    @Test
    fun cameraAndMicrophoneAreMappedIndividually() {
        assumeTrue(BuildConfig.ENABLE_CAMERA && BuildConfig.ENABLE_MICROPHONE)
        assertEquals(
            mapOf(
                PermissionRequest.RESOURCE_VIDEO_CAPTURE to Manifest.permission.CAMERA,
                PermissionRequest.RESOURCE_AUDIO_CAPTURE to Manifest.permission.RECORD_AUDIO
            ),
            mediaPermissions(listOf(
                PermissionRequest.RESOURCE_VIDEO_CAPTURE,
                PermissionRequest.RESOURCE_AUDIO_CAPTURE
            ))
        )
    }

    @Test
    fun unknownOrEmptyRequestsAreRejected() {
        assertNull(mediaPermissions(emptyList()))
        assertNull(mediaPermissions(listOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE, "unknown")))
    }

    @Test
    fun disabledMediaResourcesAreRejected() {
        if (!BuildConfig.ENABLE_CAMERA) {
            assertNull(mediaPermissions(listOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE)))
        }
        if (!BuildConfig.ENABLE_MICROPHONE) {
            assertNull(mediaPermissions(listOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)))
        }
    }
}
