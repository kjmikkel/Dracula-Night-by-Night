package com.jensen.draculanightbynight.timeline

import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.arrived
import com.jensen.draculanightbynight.a11y.showInLook
import com.jensen.draculanightbynight.a11y.tempo
import com.jensen.draculanightbynight.a11y.testApp
import com.jensen.draculanightbynight.domain.ReadingMode
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.util.TimeZone

/** "Carry on from here" on the Tonight card (#231). It is 8 May by the story's clock, and entries from 3 May on have arrived. */
@RunWith(RobolectricTestRunner::class)
class TimelineCarryOnTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        app = testApp()
    }

    @After fun tearDown() {
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
    }

    private fun show(seed: suspend AppContainer.() -> Unit) {
        runBlocking { app.tempo(); app.seed() }
        compose.showInLook(Look.LIGHT) { TimelineScreen(remember { TimelineViewModel(app) }, onOpen = { _, _ -> }, onBookmarks = {}, onSettings = {}) }
        waitFor("Read")
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(30_000) { shows(text) }

    private fun start() = runBlocking { (app.users.state.first().readingMode as ReadingMode.SameTempo).startDate }

    @Test fun carryingOnMovesTheStoryToToday() {
        show { users.markRead("undated-unknown-01") }
        compose.onNodeWithText("Carry on from here").performClick()
        waitFor("Carry on from here?")
        compose.onNodeWithText("Carry on").performClick()
        compose.waitUntil(10_000) { compose.waitForIdle(); start() == LocalDate.of(2026, 5, 8) }
        compose.waitUntil(10_000) { !shows("Carry on") }
    }

    @Test fun cancellingChangesNothing() {
        show { users.markRead("undated-unknown-01") }
        compose.onNodeWithText("Carry on from here").performClick()
        waitFor("Carry on from here?")
        compose.onNodeWithText("Cancel").performClick()
        compose.waitUntil(10_000) { !shows("Carry on from here?") }
        assertEquals(LocalDate.of(2026, 5, 3), start())
    }

    @Test fun aReaderWhoKeepsUpIsNotAsked() {
        show { arrived().dropLast(1).forEach { users.markRead(it) } }
        assertFalse(shows("Carry on"))
    }
}
