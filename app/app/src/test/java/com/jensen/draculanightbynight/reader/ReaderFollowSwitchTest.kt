package com.jensen.draculanightbynight.reader

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.SavedStateHandle
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.free
import com.jensen.draculanightbynight.a11y.showInLook
import com.jensen.draculanightbynight.a11y.testApp
import com.jensen.draculanightbynight.content.DocumentType
import com.jensen.draculanightbynight.domain.EntryFilter
import com.jensen.draculanightbynight.domain.Voice
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** At 200 % text the switch still says the whole of what Previous and Next follow (#223). */
@RunWith(RobolectricTestRunner::class)
class ReaderFollowSwitchTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer

    @After fun tearDown() {
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
    }

    /** What is wrong with how [label] is drawn: cut off, or broken inside a word. */
    private fun problems(label: String): List<String> {
        val node = compose.onNode(hasText(label), useUnmergedTree = true).fetchSemanticsNode()
        val layout = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        val lines = (0 until layout.lineCount).map { label.substring(layout.getLineStart(it), layout.getLineEnd(it, visibleEnd = true)) }
        return buildList {
            // Not hasVisualOverflow: it is also set when a label is given more width than it needs.
            val right = lines.indices.maxOf { layout.getLineRight(it) }
            if (right > layout.size.width || layout.didOverflowHeight) add("$label is cut off at ${layout.size}, ends at $right")
            if (lines.joinToString(" ") != label) add("$label breaks as $lines")
            if (node.boundsInRoot.height < layout.size.height - 1) add("$label shows ${node.boundsInRoot.height} of ${layout.size.height} px")
        }
    }

    @Test fun atLargeTextEveryFilterLabelIsWhole() {
        app = testApp()
        val filters = listOf(
            EntryFilter(types = setOf(DocumentType.TELEGRAM)),
            EntryFilter(types = setOf(DocumentType.NEWSPAPER)),
            EntryFilter(types = setOf(DocumentType.PHONOGRAPH)),
            EntryFilter(voices = setOf(Voice.VAN_HELSING), types = DocumentType.entries.toSet()),
        )
        runBlocking { app.free(); app.users.setFilter(filters.first()) }
        compose.showInLook(Look.LIGHT_LARGE) {
            ReaderScreen(remember { ReaderViewModel(app.stories, app.users, app.time.ticks(), app.scope, ENTRY, true, SavedStateHandle()) }, onBack = {})
        }
        val found = filters.flatMap { filter ->
            // Never blocking here: the reader marks its entry opened from this thread, and the store would wait for that first.
            app.scope.launch { app.users.setFilter(filter) }
            compose.waitUntil(30_000) { compose.onAllNodes(hasText(filter.label), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            problems(filter.label)
        }
        assertEquals(emptyList<String>(), found)
    }

    private companion object {
        const val ENTRY = "1893-05-26-arthur_holmwood-01"
    }
}
