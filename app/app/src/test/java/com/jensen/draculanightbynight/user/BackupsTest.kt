package com.jensen.draculanightbynight.user

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.free
import com.jensen.draculanightbynight.a11y.testApp
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.settings.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.Duration
import java.time.LocalDate

/** The copy kept up to date, through Android's content resolver (#205). */
@RunWith(RobolectricTestRunner::class)
class BackupsTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var app: AppContainer
    private lateinit var backups: Backups

    @Before fun setUp() {
        app = testApp()
        runBlocking { app.free() }
        backups = Backups(ApplicationProvider.getApplicationContext(), app.users, app.time, app.scope, copyDelay = Duration.ofMillis(10))
    }

    @After fun tearDown() {
        runBlocking { (restarted + app).forEach { it.scope.coroutineContext.job.cancelAndJoin() } }
    }

    private fun eventually(check: () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!check()) {
            check(System.currentTimeMillis() < until) { "timed out" }
            Thread.sleep(20)
        }
    }

    private fun saved(file: File): UserState? = file.takeIf { it.exists() }?.let { decodeBackup(it.readText()) }

    @Test
    fun choosingAFileWritesTheReadingAtOnce() = runBlocking {
        val file = tmp.newFile("copy.json")
        val before = app.time.millis()
        backups.keepCopy(Uri.fromFile(file))
        assertEquals(app.users.state.first(), saved(file))
        val target = backups.target.value!!
        assertEquals(Uri.fromFile(file).toString(), target.uri)
        assertFalse(target.failed)
        // The app's clock keeps running in tests: saved now, not at some fixed instant.
        assertTrue(target.savedAtMillis!! in before..app.time.millis())
    }

    @Test
    fun theCopyFollowsTheReading() = runBlocking {
        val file = tmp.newFile("copy.json")
        backups.keepCopy(Uri.fromFile(file))
        app.users.markRead(ENTRY)
        eventually { saved(file)?.progressOf(ENTRY)?.readAtMillis != null }
    }

    @Test
    fun aFileThatCanNoLongerBeWrittenIsReported() = runBlocking {
        backups.keepCopy(Uri.fromFile(File(tmp.root, "gone/copy.json")))
        assertTrue(backups.target.value!!.failed)
        assertNull(backups.target.value!!.savedAtMillis)
    }

    @Test
    fun stoppingLeavesTheFileAndWritesNoMore() = runBlocking {
        val file = tmp.newFile("copy.json")
        backups.keepCopy(Uri.fromFile(file))
        backups.stopCopy()
        assertNull(backups.target.value)
        val before = file.readText()
        app.users.markRead(ENTRY)
        Thread.sleep(300)
        assertEquals(before, file.readText())
    }

    @Test
    fun theChoiceIsRememberedAcrossRestarts() = runBlocking {
        // A scope that never runs: the kept-copy collector would otherwise store a newer time between the two reads.
        val stopped = CoroutineScope(Job().apply { cancel() })
        val before = Backups(ApplicationProvider.getApplicationContext(), app.users, app.time, stopped)
        before.keepCopy(Uri.fromFile(tmp.newFile("copy.json")))
        val again = Backups(ApplicationProvider.getApplicationContext(), app.users, app.time, stopped)
        assertEquals(before.target.value, again.target.value)
    }

    @Test
    fun aSavedFileLoadsBack() = runBlocking {
        val file = tmp.newFile("saved.json")
        assertTrue(backups.save(Uri.fromFile(file)))
        assertEquals(app.users.state.first(), decodeBackup(backups.read(Uri.fromFile(file))!!))
    }

    /** The app started again over a saved state it cannot read, with [copy] kept up to date until then. */
    private suspend fun startedOverACorruptSave(copy: File): AppContainer {
        app.users.markRead(ENTRY)
        backups.keepCopy(Uri.fromFile(copy))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val files = tmp.newFolder().also { File(it, "user_state.json").writeText("{ broken") }
        val own = object : ContextWrapper(context) {
            override fun getFilesDir() = files
        }
        val again = AppContainer(own, testStorage(files))
        restarted += again
        copies = Backups(context, again.users, again.time, again.scope, copyDelay = Duration.ofMillis(10))
        return again
    }

    private val restarted = mutableListOf<AppContainer>()
    private lateinit var copies: Backups

    @Test
    fun aSaveThatCannotBeReadLeavesTheCopyAsItWas() = runBlocking {
        val file = tmp.newFile("copy.json")
        val again = startedOverACorruptSave(file)
        val before = file.readText()
        assertNull(again.users.state.first().readingMode) // the reader is back at Welcome
        Thread.sleep(300)
        assertEquals(before, file.readText())
        // Beginning again and reading on are changes like any other, but the copy may be all that is left.
        again.users.completeOnboarding(ReadingMode.Free, notify = false)
        again.users.markRead(OTHER)
        again.users.startOver(removeBookmarks = false, tempoStart = LocalDate.of(2026, 10, 14))
        Thread.sleep(300)
        assertEquals(before, file.readText())
    }

    @Test
    fun loadingTheCopyBringsTheReadingBackAndKeepsItUpToDateAgain() = runBlocking {
        val file = tmp.newFile("copy.json")
        val again = startedOverACorruptSave(file)
        again.users.completeOnboarding(ReadingMode.Free, notify = false)
        again.users.restore(decodeBackup(copies.read(Uri.fromFile(file))!!)!!)
        again.users.markRead(OTHER)
        eventually { saved(file)?.progressOf(OTHER)?.readAtMillis != null }
        assertTrue(saved(file)!!.progressOf(ENTRY).readAtMillis != null)
    }

    @Test
    fun choosingAFileAfterwardsKeepsThatOneUpToDate() = runBlocking {
        val old = tmp.newFile("copy.json")
        val again = startedOverACorruptSave(old)
        val before = old.readText()
        val new = tmp.newFile("new.json")
        copies.keepCopy(Uri.fromFile(new))
        again.users.markRead(OTHER)
        eventually { saved(new)?.progressOf(OTHER)?.readAtMillis != null }
        assertEquals(before, old.readText())
    }

    @Test
    fun settingsSaysTheCopyIsPausedAndHowToGetTheReadingBack() {
        val again = runBlocking { startedOverACorruptSave(tmp.newFile("copy.json")) }
        val viewModel = SettingsViewModel(again)
        again.scope.launch { viewModel.copy.collect {} }
        eventually {
            ShadowLooper.idleMainLooper()
            viewModel.copy.value.second.let { it.startsWith("Paused") && "copy.json" in it && "Load it" in it }
        }
    }

    private companion object {
        const val OTHER = "1893-05-04-jonathan_harker-01"
        const val ENTRY = "1893-05-03-jonathan_harker-01"
    }
}
