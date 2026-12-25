package com.jensen.draculanightbynight.timeline

import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.showInLook
import com.jensen.draculanightbynight.a11y.tempo
import com.jensen.draculanightbynight.a11y.testApp
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The timeline and the Tonight card say about how long an entry takes, in words for TalkBack (#202). */
@RunWith(RobolectricTestRunner::class)
class TimelineReadingTimeTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer

    @After fun tearDown() {
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
    }

    @Test fun rowsAndTheCardSayHowLongAnEntryTakes() {
        app = testApp()
        runBlocking { app.tempo(); app.users.markRead("undated-unknown-01") }
        compose.showInLook(Look.LIGHT) { TimelineScreen(remember { TimelineViewModel(app) }, onOpen = { _, _ -> }, onBookmarks = {}, onSettings = {}) }
        // Jonathan's first entry: 1,288 words.
        val row = hasText("Jonathan Harker · Journal · 5 min", substring = true) and hasContentDescription("5 minutes to read", substring = true)
        val inCard = hasAnyAncestor(hasTestTag("tonight-card"))
        compose.waitUntil(30_000) { compose.onAllNodes(hasTestTag("tonight-card")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("the card", compose.onAllNodes(row and inCard, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue("the row", compose.onAllNodes(row and !inCard, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
