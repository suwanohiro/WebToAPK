package com.template.webviewapp

import android.Manifest
import android.webkit.PermissionRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebPermissionHandlerTest {
    @Test
    fun cameraAndMicrophoneAreMappedIndividually() {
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
}
