package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("SplitTrail", appName)
  }

  @Test
  fun `launch MainActivity on Android 11 without crashing`() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    assertNotNull(controller.get())
  }

  @Test
  fun `parseGoogleServicesJson extracts project config and web client id`() {
    val sampleJson = """
      {
        "project_info": {
          "project_number": "123456",
          "project_id": "sample-project",
          "storage_bucket": "sample-project.appspot.com"
        },
        "client": [
          {
            "client_info": {
              "mobilesdk_app_id": "1:123456:android:abcdef",
              "android_client_info": {
                "package_name": "com.aistudio.splittrail.kmpvxq"
              }
            },
            "oauth_client": [
              {
                "client_id": "123456-web.apps.googleusercontent.com",
                "client_type": 3
              }
            ],
            "api_key": [
              {
                "current_key": "test-api-key-value"
              }
            ]
          }
        ]
      }
    """.trimIndent()
    val parsed = com.example.data.FirebaseConfigStore
      .parseGoogleServicesJson(sampleJson, "com.aistudio.splittrail.kmpvxq")
      .getOrThrow()
    assertEquals("sample-project", parsed.projectId)
    assertEquals("1:123456:android:abcdef", parsed.applicationId)
    assertEquals("test-api-key-value", parsed.apiKey)
    assertEquals("123456-web.apps.googleusercontent.com", parsed.webClientId)
  }
}
