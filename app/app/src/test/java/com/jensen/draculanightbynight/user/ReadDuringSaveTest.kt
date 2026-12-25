package com.jensen.draculanightbynight.user

import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.FileStorage
import androidx.datastore.core.Serializer
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.domain.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import java.time.Clock
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * A screen that starts reading while a save is being written must end up with that save. DataStore 1.2.1 could leave it
 * on the state from before, or on the defaults (the Welcome screen), until the next save.
 *
 * Robolectric because DataStore moves the file differently when there is no Android version to ask for.
 */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class ReadDuringSaveTest {
    @get:Rule
    val tmp = TemporaryFolder()

    /** Stops the next save once it has begun, before the new file takes the old one's place. */
    private class PausingSerializer : Serializer<UserState> by UserStateSerializer {
        var resume: CompletableDeferred<Unit>? = null

        override suspend fun writeTo(t: UserState, output: OutputStream) {
            resume?.await()
            UserStateSerializer.writeTo(t, output)
        }
    }

    private val serializer = PausingSerializer()

    private fun file() = File(tmp.root, "user_state.json")

    private fun repository(scope: CoroutineScope) =
        UserRepository(DataStoreFactory.create(storage = RetryingStorage(FileStorage(serializer, produceFile = ::file)), scope = scope), TimeSource(Clock.systemUTC()))

    /** What a screen is shown when it opens in the middle of a save, [whileOpening] being what it finds. */
    private fun TestScope.shownByAScreenOpenedDuringASave(whileOpening: (open: () -> Unit) -> Unit): List<UserState> {
        val repo = repository(backgroundScope)
        backgroundScope.launch { repo.completeOnboarding(ReadingMode.Free, notify = false) }
        runCurrent()

        val resume = CompletableDeferred<Unit>().also { serializer.resume = it }
        backgroundScope.launch { repo.setTheme(ThemeChoice.DARK) }
        runCurrent()

        val shown = mutableListOf<UserState>()
        whileOpening {
            backgroundScope.launch { repo.state.collect(shown::add) }
            runCurrent()
        }
        assertEquals("the screen opened before the save was done", 1, shown.size)

        resume.complete(Unit)
        runCurrent()
        return shown
    }

    @Test
    fun aScreenOpenedDuringASaveGetsThatSave() = runTest {
        val shown = shownByAScreenOpenedDuringASave { open -> open() }
        assertEquals(ThemeChoice.DARK, shown.last().theme)
    }

    @Test
    fun aScreenThatFoundNoFileDuringASaveDoesNotStayOnTheDefaults() = runTest {
        val shown = shownByAScreenOpenedDuringASave { open ->
            val aside = File(tmp.root, "aside")
            check(file().renameTo(aside))
            open()
            check(aside.renameTo(file()))
        }
        assertEquals(UserState(), shown.first())
        assertEquals(true, shown.last().isOnboarded)
        assertEquals(ThemeChoice.DARK, shown.last().theme)
    }

    /** Looks for the file as fast as it can during many saves; one that is deleted before it is replaced is soon caught. */
    @Test(timeout = 60_000)
    fun theFileIsNeverGoneDuringASave() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val repo = repository(scope)
        val path = file().toPath()
        runBlocking { repo.setTextSize(TextSize.NORMAL); repo.markOpened("first") }

        val done = AtomicBoolean()
        val gone = AtomicInteger()
        val watcher = thread {
            while (!done.get()) {
                try {
                    Files.readAttributes(path, BasicFileAttributes::class.java)
                } catch (_: NoSuchFileException) {
                    gone.incrementAndGet()
                } catch (_: IOException) {
                    // Windows: there, but busy being replaced.
                }
                Thread.yield()
            }
        }
        try {
            runBlocking {
                repeat(SAVES) { repo.savePosition("first", blockIndex = it + 1, blockOffset = 0) }
                assertEquals(SAVES, repo.state.first().progressOf("first").blockIndex)
            }
        } finally {
            done.set(true)
            watcher.join()
            scope.cancel()
        }
        assertEquals("times the file was missing during $SAVES saves", 0, gone.get())
    }

    private companion object {
        const val SAVES = 100
    }
}
