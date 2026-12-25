package com.jensen.draculanightbynight.reader

import android.content.ClipboardManager
import android.content.Context
import android.widget.Magnifier
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.withKeyDown
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.Look
import com.jensen.draculanightbynight.a11y.free
import com.jensen.draculanightbynight.a11y.showInLook
import com.jensen.draculanightbynight.a11y.testApp
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** The story's words can be selected, to copy, translate or look up (#232), and the page still scrolls and turns. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ReaderSelectionTest.NoMagnifier::class])
class ReaderSelectionTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer
    private lateinit var viewModel: ReaderViewModel
    private val paragraph = hasText("Left Munich at 8:35", substring = true)

    @Before fun setUp() {
        app = testApp()
        runBlocking { app.free() }
        viewModel = ReaderViewModel(app.stories, app.users, app.time.ticks(), app.scope, ENTRY, false, SavedStateHandle())
        compose.showInLook(Look.LIGHT) { ReaderScreen(remember { viewModel }, onBack = {}) }
        compose.waitUntil(30_000) { compose.onAllNodes(paragraph).fetchSemanticsNodes().isNotEmpty() }
    }

    @After fun tearDown() {
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
    }

    private fun copied(): String {
        // To whatever has focus: after a long press, the selection. (Its handles are windows of their own.)
        compose.onAllNodes(isRoot()).onFirst().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
        compose.waitForIdle()
        val clipboard = ApplicationProvider.getApplicationContext<Context>().getSystemService(ClipboardManager::class.java)
        return clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
    }

    @Test fun aLongPressSelectsAWordToCopy() {
        compose.onNode(paragraph).performTouchInput { longClick(Offset(width * 0.3f, 20f)) }
        compose.waitForIdle()
        val word = copied()
        assertTrue("copied \"$word\"", Regex("[\\p{L}\\d:’.,]+").matches(word))
    }

    @Test fun quickSwipesFromTheSameSpotScrollAndSelectNothing() {
        repeat(4) { compose.onRoot().performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.4f, durationMillis = 60) } }
        compose.waitForIdle()
        assertEquals("", copied())
    }

    @Test fun aSwipeStillTurnsThePage() {
        compose.onNode(paragraph).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertNotEquals(ENTRY, viewModel.currentId.value)
    }

    @Test fun aSwipeUpStillScrolls() {
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.2f) }
        compose.waitForIdle()
        val top = compose.onAllNodes(paragraph).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y ?: -1f
        assertTrue("the first paragraph is at $top", top < 0f)
        assertEquals(ENTRY, viewModel.currentId.value)
    }

    /** Robolectric can't draw Android's magnifier, which shows while selecting. */
    @Implements(Magnifier::class)
    class NoMagnifier {
        @Implementation fun show(x: Float, y: Float) = Unit
        @Implementation fun show(x: Float, y: Float, windowX: Float, windowY: Float) = Unit
        @Implementation fun update() = Unit
        @Implementation fun dismiss() = Unit
    }

    private companion object {
        const val ENTRY = "1893-05-03-jonathan_harker-01"
    }
}
