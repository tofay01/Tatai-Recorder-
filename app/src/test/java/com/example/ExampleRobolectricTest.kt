package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppLanguage
import com.example.util.withAppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name matches Tatai Recorder`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Tatai Recorder", appName)
  }

  @Test
  fun `localized strings resolve for Arabic French and English`() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Studio", base.withAppLanguage(AppLanguage.ENGLISH).getString(R.string.nav_studio))
    assertEquals("الاستوديو", base.withAppLanguage(AppLanguage.ARABIC).getString(R.string.nav_studio))
    assertEquals("Studio", base.withAppLanguage(AppLanguage.FRENCH).getString(R.string.nav_studio))
    assertEquals("Paramètres", base.withAppLanguage(AppLanguage.FRENCH).getString(R.string.nav_settings))
    assertEquals("الإعدادات", base.withAppLanguage(AppLanguage.ARABIC).getString(R.string.nav_settings))
  }
}
