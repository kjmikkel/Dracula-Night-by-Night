package com.jensen.draculanightbynight.welcome

import android.net.Uri
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.testApp
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.user.EntryProgress
import com.jensen.draculanightbynight.user.UserState
import com.jensen.draculanightbynight.user.encodeBackup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate

/** Welcome can carry on a saved reading instead of starting one, and says so after a save that was lost (#234). */
@RunWith(RobolectricTestRunner::class)
class WelcomeLoadTest {
    @get:Rule val tmp = TemporaryFolder()
    @get:Rule val compose = createComposeRule()

    private lateinit var app: AppContainer

    private val backup = UserState(onboarded = true, notify = false, progress = mapOf("there" to EntryProgress(readAtMillis = 1)))
        .withMode(ReadingMode.SameTempo(LocalDate.of(2026, 9, 1)))

    @After fun tearDown() {
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
    }

    private fun file(text: String): Uri = Uri.fromFile(tmp.newFile().apply { writeText(text) })

    /** The view model's work runs on the main looper and hops to IO for the file: let both finish. */
    private fun settle() = repeat(20) {
        ShadowLooper.idleMainLooper()
        Thread.sleep(25)
    }

    private fun state() = runBlocking { app.users.state.first() }

    /** Loads [text] on Welcome; returns whether it led on (and with which notification choice), and what it said. */
    private fun load(text: String): Pair<List<Boolean>, List<String>> {
        val viewModel = WelcomeViewModel(app)
        val loaded = mutableListOf<Boolean>()
        val said = mutableListOf<String>()
        val listening = CoroutineScope(Dispatchers.Main).launch { viewModel.messages.collect { said += it } }
        settle()
        viewModel.load(file(text)) { loaded += it }
        settle()
        listening.cancel()
        return loaded to said
    }

    @Test fun aSavedReadingIsLoadedAndTheReaderIsLedOn() {
        app = testApp()
        assertEquals(listOf(false) to emptyList<String>(), load(encodeBackup(backup)))
        assertEquals(backup, state().copy(lastNotifiedAt = null))
    }

    @Test fun aReadingWithNotificationsOnSaysSo() {
        app = testApp()
        assertEquals(listOf(true), load(encodeBackup(backup.copy(notify = true))).first)
    }

    @Test fun aFileThatIsNotABackupIsRefusedAndNothingBegins() {
        app = testApp()
        assertEquals(emptyList<Boolean>() to listOf("That file isn't a Dracula Night by Night backup."), load("""{"hello": "world"}"""))
        assertFalse(state().isOnboarded)
    }

    private fun show() {
        val viewModel = WelcomeViewModel(app)
        compose.setContent { WelcomeScreen(viewModel, onBegun = {}) }
        compose.waitUntil(30_000) { compose.onAllNodes(hasText("Begin")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test fun aNewReaderIsOfferedToLoadButHearsNothingOfALostSave() {
        app = testApp()
        show()
        compose.onNodeWithText("Load your reading").performScrollTo()
        assertFalse(shows("couldn't be read"))
    }

    @Test fun afterALostSaveWelcomeSaysWhatHappened() {
        app = testApp(saved = "not a save")
        show()
        assertTrue(shows("Your saved reading couldn't be read"))
        assertFalse("no copy was kept, so none is promised", shows("is as you left it"))
    }

    @Test fun afterALostSaveAKeptCopyIsNamed() {
        val before = testApp()
        runBlocking {
            before.backups.keepCopy(Uri.fromFile(tmp.newFile("My Dracula.json")))
            before.scope.coroutineContext.job.cancelAndJoin()
        }
        app = testApp(saved = "not a save")
        show()
        assertTrue(shows("My Dracula.json is as you left it"))
    }
}
