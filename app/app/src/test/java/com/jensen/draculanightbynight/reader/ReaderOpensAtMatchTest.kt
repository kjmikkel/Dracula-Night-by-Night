package com.jensen.draculanightbynight.reader

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.SavedStateHandle
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.free
import com.jensen.draculanightbynight.a11y.showInLook
import com.jensen.draculanightbynight.a11y.testApp
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.domain.ReadingSettings
import com.jensen.draculanightbynight.search.StorySearch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.ZoneOffset

/** A search result opens the reader with the words found on screen (#201), however long their paragraph is. */
@RunWith(RobolectricTestRunner::class)
class ReaderOpensAtMatchTest {
    @get:Rule val compose = createComposeRule()

    /** The entry's text, not the pager round it. */
    private val textList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private var app: AppContainer? = null

    @After fun tearDown() {
        app?.let { runBlocking { it.scope.coroutineContext.job.cancelAndJoin() } }
    }

    private fun place(app: AppContainer, words: String) = runBlocking {
        StorySearch(app.stories.story())
            .find(words, app.users.state.first(), ReadingSettings(ReadingMode.Free), Instant.EPOCH, ZoneOffset.UTC)
            .single { it.row.id == ENTRY }.places.first()
    }

    private fun show(look: Look, words: String?): Pair<AppContainer, ReaderViewModel> {
        val app = testApp().also { this.app = it }
        // Left near the top before, which opening at a match must not go back to.
        runBlocking { app.free(); app.users.savePosition(ENTRY, 1, blockOffset = 0, blockPermille = 0) }
        val at = words?.let { place(app, it) }
        val vm = ReaderViewModel(
            app.stories, app.users, app.time.ticks(), app.scope, ENTRY, false, SavedStateHandle(),
            startPlace = at?.let { OpenPlace(it.block, it.permille) },
        )
        compose.showInLook(look) { ReaderScreen(remember { vm }, onBack = {}) }
        return app to vm
    }

    /** Whether the line holding [words] is inside the reader's list. */
    private fun onScreen(words: String): Boolean {
        val node = compose.onAllNodes(hasText(words, substring = true)).fetchSemanticsNodes().singleOrNull() ?: return false
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.single()
        val line = layout.getLineForOffset(layout.layoutInput.text.text.indexOf(words))
        val list = compose.onNode(textList).fetchSemanticsNode().boundsInRoot
        val top = node.positionInRoot.y
        return top + layout.getLineTop(line) >= list.top && top + layout.getLineBottom(line) <= list.bottom
    }

    private fun opensAt(look: Look, words: String) {
        show(look, words)
        compose.waitUntil(30_000) { onScreen(words) }
        // And stays there, once the reader has settled and saved.
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        assertTrue(onScreen(words))
    }

    @Test fun deepInALongParagraph() = opensAt(Look.LIGHT, DEEP)

    @Test fun deepInALongParagraphAtLargeText() = opensAt(Look.LIGHT_LARGE, DEEP)

    @Test fun aSecondRequestForTheOpenEntryMovesIt() {
        val (app, vm) = show(Look.LIGHT, words = null)
        compose.waitUntil(30_000) { compose.onAllNodes(textList).fetchSemanticsNodes().isNotEmpty() }
        val at = place(app, DEEP)
        compose.runOnIdle { vm.open(OpenEntry(ENTRY, filtered = false, seq = 1, place = OpenPlace(at.block, at.permille))) }
        compose.waitUntil(30_000) { onScreen(DEEP) }
        // The same request again, as after a rotation, leaves the reader where they have scrolled to since.
        compose.onNode(textList).performScrollToIndex(0)
        compose.runOnIdle { vm.open(OpenEntry(ENTRY, filtered = false, seq = 1, place = OpenPlace(at.block, at.permille))) }
        compose.waitForIdle()
        assertEquals(false, onScreen(DEEP))
    }

    private companion object {
        const val ENTRY = "1893-05-05-jonathan_harker-01"
        const val DEEP = "two atmospheres"
    }
}
