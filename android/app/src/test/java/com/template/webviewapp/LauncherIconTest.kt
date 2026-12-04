package com.template.webviewapp

import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.InsetDrawable
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LauncherIconTest {
    @Test
    fun adaptiveForegroundMatchesTheVisibleViewport() {
        val context = RuntimeEnvironment.getApplication()
        for (resource in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val icon = context.getDrawable(resource) as AdaptiveIconDrawable
            for (size in listOf(72, 144)) {
                icon.bounds = Rect(0, 0, size, size)
                val foreground = icon.foreground
                val content = if (foreground is InsetDrawable) requireNotNull(foreground.drawable) else foreground
                val bounds = content.bounds
                assertEquals(size, bounds.width(), 1)
                assertEquals(size, bounds.height(), 1)
                assertEquals(size / 2, bounds.centerX(), 1)
                assertEquals(size / 2, bounds.centerY(), 1)
            }
        }
    }

    @Test
    @Config(sdk = [25])
    fun legacyIconsRemainBitmaps() {
        val context = RuntimeEnvironment.getApplication()
        for (resource in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            assertTrue(context.getDrawable(resource) is BitmapDrawable)
        }
    }

    private fun assertEquals(expected: Int, actual: Int, tolerance: Int) {
        assertTrue("Expected $expected +/- $tolerance, got $actual", kotlin.math.abs(expected - actual) <= tolerance)
    }
}
