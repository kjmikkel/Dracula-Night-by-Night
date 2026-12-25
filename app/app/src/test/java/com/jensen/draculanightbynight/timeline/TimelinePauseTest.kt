package com.jensen.draculanightbynight.timeline

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.FIXED_NOW
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.arrived
import com.jensen.draculanightbynight.a11y.showInLook
import com.jensen.draculanightbynight.a11y.tempo
import com.jensen.draculanightbynight.a11y.testApp
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.user.UserState
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.LocalDate
import java.util.TimeZone

/** Pausing and resuming on the timeline. It is 8 May by the story's clock and everything that has arrived is read. */
@RunWith(RobolectricTestRunner::class)
class TimelinePauseTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        app = testApp()
    }

    @After fun tearDown() {
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
    }

    private fun show(seed: suspend AppContainer.() -> Unit = {}) {
        runBlocking { app.tempo(); app.arrived().forEach { app.users.markRead(it) }; app.seed() }
        compose.showInLook(Look.LIGHT) { TimelineScreen(remember { TimelineViewModel(app) }, onOpen = { _, _ -> }, onBookmarks = {}, onSettings = {}) }
        compose.waitUntil(30_000) { compose.onAllNodes(hasText("May", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun count(matcher: SemanticsMatcher) = compose.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun shows(text: String) = count(hasText(text, substring = true)) > 0

    private fun waitFor(text: String) = compose.waitUntil(10_000) { shows(text) }

    private fun toNextCard(text: String) = compose.onNodeWithTag("timeline-list").performScrollToNode(hasText(text))

    private fun tapButton(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()

    /** A text that is a day and time, as the Next card gives an arrival. */
    private val arrivalDate = SemanticsMatcher("is an arrival date") { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { Regex("""\w+day \d+ \w+, \d\d:\d\d""").matches(it.text) }
    }

    private fun user(): UserState = runBlocking { app.users.state.first() }

    /** The test app's clock starts at noon and runs on. */
    private fun pausedAtNoon() = user().pausedAt!! - FIXED_NOW.toEpochMilli() in 0..60_000

    private fun waitForUser(condition: (UserState) -> Boolean) = compose.waitUntil(10_000) { compose.waitForIdle(); condition(user()) }

    @Test fun pausingFromTheNextCardHoldsTheStory() {
        show()
        toNextCard("Pause the story")
        assertEquals(1, count(arrivalDate))
        tapButton("Pause the story")
        waitFor("Paused since 8 May")
        assertTrue(shows("Paused: arrives after you resume"))
        assertEquals(0, count(arrivalDate))
        assertFalse(shows("Pause the story"))
        assertTrue(pausedAtNoon())
    }

    @Test fun resumingFromTheLineAboveTheList() {
        show { users.pause() }
        waitFor("Paused since 8 May")
        app.clock.travelTo(FIXED_NOW.plus(Duration.ofDays(2)).plusSeconds(60)) // the clock ran on before the pause
        app.time.timeChanged()
        tapButton("Resume")
        waitForUser { it.pausedAt == null }
        assertEquals(ReadingMode.SameTempo(LocalDate.of(2026, 5, 5)), user().readingMode)
        compose.waitUntil(10_000) { !shows("Paused") }
    }

    @Test fun resumingFromTheNextCard() {
        show { users.pause() }
        waitFor("Paused since 8 May")
        toNextCard("Paused: arrives after you resume")
        app.clock.travelBy(Duration.ofSeconds(1)) // sooner would count as a double tap
        compose.onAllNodes(hasText("Resume") and hasClickAction()).onLast().performClick()
        waitForUser { it.pausedAt == null }
        compose.waitUntil(10_000) { shows("Pause the story") }
    }

    @Test fun readingAheadWorksWhilePaused() {
        show { users.pause() }
        waitFor("Paused since 8 May")
        toNextCard("Read it now")
        tapButton("Read it now")
        waitFor("Read it now?")
        compose.onAllNodes(hasText("Read it now") and hasClickAction()).onLast().performClick()
        waitForUser { it.skipAheadMinutes > 0 }
        assertTrue(pausedAtNoon())
    }

    @Test fun resumeIsThereWhenEverythingHasArrived() {
        show { users.setSkipAhead(Duration.ofDays(400).toMinutes()); users.pause() }
        waitFor("Paused since 8 May")
        assertTrue(shows("Resume"))
    }

    @Test fun onTheActualDaysThereIsNoPause() {
        show { users.setMode(ReadingMode.Calendar(2026)) }
        toNextCard("Read it now")
        assertEquals(1, count(arrivalDate))
        assertFalse(shows("Pause the story"))
    }
}
