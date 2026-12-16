package com.example.file_converter

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[30],qualifiers="en-rUS-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    @Test fun tabs(){
        rule.onNodeWithText("Choose files").assertIsDisplayed()
        rule.onNodeWithText("Tools").performClick()
        rule.onNodeWithText("Split into pages").assertIsDisplayed()
        rule.onNodeWithText("History").performClick()
        rule.onNodeWithText("Completed files will appear here").assertIsDisplayed()
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.onNodeWithText("Appearance").performClick()
        rule.onNodeWithText("AMOLED").performClick()
        rule.onNodeWithText("Sage").performClick()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Sage").assertIsSelected()
    }
}
