package com.jensen.draculanightbynight.settings

import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.showInLook
import com.jensen.draculanightbynight.a11y.tempo
import com.jensen.draculanightbynight.a11y.testApp
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.util.TimeZone

/** Pausing and resuming from Settings, on 8 May. */
@RunWith(RobolectricTestRunner::class)
class SettingsPauseTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        app = testApp()
    }

    @After fun tearDown() {
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
    }

    private fun waitFor(text: String) =
        compose.waitUntil(30_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun pausedAt() = runBlocking { app.users.state.first().pausedAt }

    @Test fun pausingAndResumingFromSettings() {
        runBlocking { app.tempo() }
        compose.showInLook(Look.LIGHT) { SettingsScreen(remember { SettingsViewModel(app) }, onBack = {}, onAbout = {}) }
        waitFor("Nothing new arrives until you resume")
        compose.onNodeWithText("Pause the story").performClick()
        waitFor("Paused since 8 May")
        assertNotNull(pausedAt())
        app.clock.travelBy(Duration.ofSeconds(1)) // sooner would count as a double tap
        compose.onNodeWithText("Resume the story").performClick()
        waitFor("Pause the story")
        assertNull(pausedAt())
    }
}
