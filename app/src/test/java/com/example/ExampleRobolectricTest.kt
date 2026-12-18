package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `main activity launches and navigates across all studio sections without crashing`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Creative Workspace").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_video").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_import_media_button").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_photo").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_empty_import_button").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_audio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_play_mix_button").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_ai_studio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("AI Creative Studio").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_home").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_settings_top").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Studio Settings").assertIsDisplayed()
    }
}
