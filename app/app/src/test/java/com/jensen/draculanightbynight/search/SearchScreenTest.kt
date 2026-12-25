package com.jensen.draculanightbynight.search

import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.showInLook
import com.jensen.draculanightbynight.a11y.tempo
import com.jensen.draculanightbynight.a11y.testApp
import com.jensen.draculanightbynight.reader.OpenPlace
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.TimeZone

/** Finding a passage again among the entries that have arrived (#201). */
@RunWith(RobolectricTestRunner::class)
class SearchScreenTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer
    private val opened = mutableListOf<Pair<String, OpenPlace>>()
    private val defaultZone = TimeZone.getDefault()

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        app = testApp()
        runBlocking { app.tempo() }
        compose.showInLook(Look.LIGHT) {
            SearchScreen(remember { SearchViewModel(app.stories, app.users, app.time.ticks(), SavedStateHandle()) }, onBack = {}, onOpen = { id, place -> opened += id to place })
        }
    }

    @After fun tearDown() {
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
        TimeZone.setDefault(defaultZone)
    }

    private fun waitFor(text: String) =
        compose.waitUntil(30_000) { compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun itOpensReadyToTypeIn() {
        compose.waitUntil(30_000) { compose.onAllNodes(hasSetTextAction() and isFocused()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aResultOpensItsEntryAtTheMatch() {
        compose.onNode(hasSetTextAction()).performTextInput("two atmospheres")
        waitFor("1 place in 1 entry")
        compose.onNode(hasText("separated two atmospheres", substring = true)).performClick()
        val (id, place) = opened.single()
        assertEquals("1893-05-05-jonathan_harker-01", id)
        assertEquals(7, place.block)
        assertTrue("${place.permille}‰", place.permille > 500)
    }

    @Test fun nothingStillToComeIsFound() {
        // Renfield first appears on 25 May; it is 8 May.
        compose.onNode(hasSetTextAction()).performTextInput("Renfield")
        waitFor("Nothing found")
    }

    @Test fun clearEmptiesTheField() {
        compose.onNode(hasSetTextAction()).performTextInput("Bistritz")
        waitFor("Jonathan Harker")
        compose.onNodeWithContentDescription("Clear").performClick()
        waitFor("Find a name")
        compose.onNodeWithContentDescription("Clear").assertDoesNotExist()
        compose.onNodeWithText("Bistritz", substring = true).assertDoesNotExist()
    }

    @Test fun moreTypingNarrowsTheResults() {
        compose.onNode(hasSetTextAction()).performTextInput("Bistritz")
        waitFor("places in")
        compose.onNode(hasSetTextAction()).performTextReplacement("Bistritz zzz")
        waitFor("Nothing found")
        assertTrue(compose.onAllNodes(hasText("Jonathan Harker", substring = true)).fetchSemanticsNodes().isEmpty())
    }
}
