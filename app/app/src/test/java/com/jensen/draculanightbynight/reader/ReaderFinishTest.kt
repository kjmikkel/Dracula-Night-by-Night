package com.jensen.draculanightbynight.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.InLook
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.free
import com.jensen.draculanightbynight.a11y.testApp
import com.jensen.draculanightbynight.user.EntryProgress
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** An entry has been read once its end has been on screen, not when it is opened (#229). */
@RunWith(RobolectricTestRunner::class)
class ReaderFinishTest {
    @get:Rule val compose = createComposeRule()

    private var app: AppContainer? = null

    @After fun tearDown() {
        app?.let { runBlocking { it.scope.coroutineContext.job.cancelAndJoin() } }
    }

    private fun progress(id: String): EntryProgress = runBlocking { app!!.users.state.first().progressOf(id) }

    /** Opens [id] on a phone-sized screen and waits until it counts as opened. */
    private fun open(id: String, text: String) {
        val app = testApp().also { this.app = it }
        runBlocking { app.free() }
        compose.setContent {
            InLook(Look.LIGHT) {
                Box(Modifier.size(400.dp, 800.dp)) {
                    ReaderScreen(remember { ReaderViewModel(app.stories, app.users, app.time.ticks(), app.scope, id, false, SavedStateHandle()) }, onBack = {})
                }
            }
        }
        compose.waitUntil(30_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        // Opening is recorded from the main thread, so let that work between looks at the save.
        compose.waitUntil(10_000) { compose.waitForIdle(); progress(id).readAtMillis != null }
        settle()
    }

    /** Lets anything the screen is about to record be recorded. */
    private fun settle() {
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        Thread.sleep(300) // the save runs off the test's clock
    }

    /** Swipes up on the text, clear of the bars: a swipe that starts on the bottom bar scrolls nothing. */
    private fun swipeText() = compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.2f, durationMillis = 100) }

    @Test fun aLongEntryIsReadOnlyWhenItsEndHasBeenOnScreen() {
        open(LONG, "The grey of the morning")
        assertFalse("just opened", progress(LONG).isRead)
        swipeText()
        settle()
        assertFalse("partway", progress(LONG).isRead)
        compose.waitUntil("its place is saved, so it counts as left partway", 10_000) { compose.waitForIdle(); progress(LONG).isStarted }
        var swipes = 0
        while (!progress(LONG).isRead && swipes++ < 80) {
            swipeText()
            compose.waitForIdle()
        }
        settle()
        assertTrue("at its end", progress(LONG).isRead)
    }

    @Test fun anEntryThatFitsOnTheScreenIsReadAtOnce() {
        open(TELEGRAM, "Count me in every time")
        assertTrue(progress(TELEGRAM).isRead)
    }

    @Test fun anEntryOnlyPeekedAtIsNotRead() {
        open(AFTER_TELEGRAM, "28 May")
        // Drag the page halfway aside, so the telegram before it shows whole, and hold it there.
        compose.onRoot().performTouchInput {
            down(Offset(width * 0.1f, height / 2f))
            repeat(8) { moveBy(Offset(width * 0.05f, 0f)) }
        }
        settle()
        assertTrue("the telegram shows", compose.onAllNodes(hasText("Count me in every time", substring = true)).fetchSemanticsNodes().isNotEmpty())
        assertFalse(progress(TELEGRAM).isRead)
        assertNull(progress(TELEGRAM).readAtMillis)
    }

    private companion object {
        const val LONG = "1893-05-05-jonathan_harker-01"
        const val TELEGRAM = "1893-05-26-arthur_holmwood-01"
        const val AFTER_TELEGRAM = "1893-05-28-jonathan_harker-01"
    }
}
