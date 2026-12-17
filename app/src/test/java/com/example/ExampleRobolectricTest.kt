package com.example

import android.content.Context
import android.opengl.Matrix
import androidx.test.core.app.ApplicationProvider
import com.example.ui.render3d.WorldMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Ironcrown", appName)
  }

  @Test
  fun `zero alloc projectWorldToScreenOut matches projectWorldToScreen`() {
    val view = FloatArray(16)
    val proj = FloatArray(16)
    val vp = FloatArray(16)
    Matrix.setLookAtM(view, 0, 0f, 50f, 80f, 0f, 0f, 0f, 0f, 1f, 0f)
    Matrix.perspectiveM(proj, 0, 45f, 16f / 9f, 1f, 500f)
    Matrix.multiplyMM(vp, 0, proj, 0, view, 0)

    val tmpIn = FloatArray(4)
    val tmpOut = FloatArray(4)
    val outScreen = FloatArray(2)
    val ok = WorldMath.projectWorldToScreenOut(4f, 2f, -6f, vp, 1920f, 1080f, tmpIn, tmpOut, outScreen)
    val pair = WorldMath.projectWorldToScreen(4f, 2f, -6f, vp, 1920f, 1080f, tmpIn, tmpOut)
    assertTrue(ok)
    assertNotNull(pair)
    assertEquals(pair!!.first, outScreen[0], 0.001f)
    assertEquals(pair.second, outScreen[1], 0.001f)
  }
}
