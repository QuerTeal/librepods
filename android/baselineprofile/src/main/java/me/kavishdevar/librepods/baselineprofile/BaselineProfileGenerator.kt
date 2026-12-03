package me.kavishdevar.librepods.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records which classes and methods LibrePods uses while it starts and while the main screen is used,
 * so they ship precompiled instead of being interpreted/JIT-compiled on every cold start.
 *
 * Run with a phone attached (Android 13+):
 *   ./gradlew :app:generateBaselineProfile
 *
 * The phone should already have LibrePods set up (onboarding finished) with the same signing key,
 * so the run covers the AirPods screen. On a fresh install it still records startup and onboarding.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        val packageName = InstrumentationRegistry.getArguments().getString("targetAppId")
            ?: error("targetAppId not passed as instrumentation runner arg")

        rule.collect(
            packageName = packageName,
            // Startup is what matters most, so mark those rules as startup-critical too.
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()

            scrollMainList()
            openAndCloseSettings()
        }
    }

    private fun MacrobenchmarkScope.scrollMainList() {
        val list = device.wait(Until.findObject(By.scrollable(true)), 3_000) ?: return
        list.setGestureMargin(device.displayWidth / 5)
        repeat(2) {
            list.fling(Direction.DOWN)
            device.waitForIdle()
        }
        list.fling(Direction.UP)
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.openAndCloseSettings() {
        // The settings button is an icon with a localized description (only ko and zh-TW translate it).
        val settings = device.findObject(By.desc(SETTINGS_DESC)) ?: return
        settings.click()
        device.wait(Until.gone(By.desc(SETTINGS_DESC)), 3_000)
        device.waitForIdle()
        device.findObject(By.scrollable(true))?.let {
            it.setGestureMargin(device.displayWidth / 5)
            it.fling(Direction.DOWN)
            device.waitForIdle()
        }
        device.pressBack()
        device.waitForIdle()
    }

    private companion object {
        val SETTINGS_DESC: Pattern = Pattern.compile("Settings|설정|設定")
    }
}
