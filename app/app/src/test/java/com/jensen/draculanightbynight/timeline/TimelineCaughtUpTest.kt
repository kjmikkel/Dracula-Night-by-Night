package com.jensen.draculanightbynight.timeline

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.InLook
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.arrived
import com.jensen.draculanightbynight.a11y.tempo
import com.jensen.draculanightbynight.a11y.testApp
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a returning reader sees first: the newest entry when caught up (#230), or the one they left partway (#229). */
@RunWith(RobolectricTestRunner::class)
class TimelineCaughtUpTest {
    @get:Rule val compose = createComposeRule()

    private var app: AppContainer? = null

    @After fun tearDown() {
        app?.let { runBlocking { it.scope.coroutineContext.job.cancelAndJoin() } }
    }

    private fun show(windowHeightDp: Int, look: Look = Look.LIGHT, seed: suspend AppContainer.() -> Unit) {
        val app = testApp().also { this.app = it }
        runBlocking { app.tempo(); app.seed() }
        compose.setContent {
            val density = LocalDensity.current
            val window = remember {
                object : WindowInfo {
                    override val isWindowFocused = true
                    override val containerSize: IntSize
                        get() = with(density) { IntSize(400.dp.roundToPx(), windowHeightDp.dp.roundToPx()) }
                }
            }
            CompositionLocalProvider(LocalWindowInfo provides window) {
                InLook(look) {
                    Box(Modifier.size(400.dp, windowHeightDp.dp)) {
                        TimelineScreen(remember { TimelineViewModel(app) }, onOpen = { _, _ -> }, onBookmarks = {}, onSettings = {})
                    }
                }
            }
        }
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("timeline-list").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    @Test fun aCaughtUpReaderSeesWhatArrivesNext() {
        show(600) { arrived().forEach { users.markRead(it) } }
        compose.onNodeWithText("Next").assertIsDisplayed()
    }

    @Test fun aCaughtUpReaderSeesWhatArrivesNextInAShortWindow() {
        show(420) { arrived().forEach { users.markRead(it) } }
        compose.onNodeWithText("Next").assertIsDisplayed()
    }

    @Test fun anEntryLeftPartwayIsOfferedFirst() {
        show(800) {
            arrived().dropLast(2).forEach { users.markRead(it) }
            arrived().takeLast(2).first().let { users.markOpened(it); users.savePosition(it, 3, 20, 100) }
        }
        compose.onNodeWithText("Continue reading").assertIsDisplayed()
        compose.onNodeWithContentDescription("Continue Jonathan Harker, Journal").assertIsDisplayed()
        compose.onNodeWithContentDescription("Unfinished").assertIsDisplayed()
    }
}
