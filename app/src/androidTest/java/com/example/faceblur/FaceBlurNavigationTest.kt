package com.example.faceblur

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaceBlurNavigationTest {
    @Test fun bottomTabsOpenExistingDestinations() {
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.btn_import)).check(matches(isDisplayed()))
            onView(withId(R.id.RecentsFragment)).perform(click())
            onView(withId(R.id.et_search)).check(matches(isDisplayed()))
            onView(withId(R.id.SettingsFragment)).perform(click())
            onView(withId(R.id.tv_settings_title)).check(matches(isDisplayed()))
            onView(withId(R.id.FirstFragment)).perform(click())
            onView(withId(R.id.btn_import)).check(matches(isDisplayed()))
        }
    }
}