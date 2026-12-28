package com.jensen.draculanightbynight.user

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.a11y.free
import com.jensen.draculanightbynight.a11y.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

/** What happens while the kept copy is being written, with a file whose writes the test can hold open. */
@RunWith(RobolectricTestRunner::class)
class BackupsWritingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val uri = Uri.parse("content://cloud/copy.json")
    private lateinit var app: AppContainer
    private lateinit var backups: Backups

    @Volatile private var content = ""
    @Volatile private var gate = CountDownLatch(0)
    private val openNow = AtomicInteger()
    private val mostOpen = AtomicInteger()
    private val opened = AtomicInteger()

    @Before fun setUp() {
        app = testApp()
        runBlocking { app.free() }
        backups = Backups(context, app.users, app.time, app.scope, copyDelay = Duration.ofMillis(10))
        shadowOf(context.contentResolver).registerOutputStreamSupplier(uri) {
            opened.incrementAndGet()
            mostOpen.accumulateAndGet(openNow.incrementAndGet(), ::maxOf)
            content = "" // opened with "wt": emptied at once
            val held = gate
            object : ByteArrayOutputStream() {
                override fun close() {
                    held.await()
                    content = toString("UTF-8")
                    openNow.decrementAndGet()
                }
            }
        }
    }

    @After fun tearDown() {
        gate.countDown()
        runBlocking { app.scope.coroutineContext.job.cancelAndJoin() }
    }

    private fun eventually(check: () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!check()) {
            check(System.currentTimeMillis() < until) { "timed out" }
            Thread.sleep(5)
        }
    }

    /** Keeps a copy, and holds the update after it open. */
    private suspend fun updateUnderWay() {
        backups.keepCopy(uri)
        gate = CountDownLatch(1)
        app.users.markRead(ENTRY)
        eventually { openNow.get() == 1 }
    }

    private fun hasAccess() = context.contentResolver.persistedUriPermissions.any { it.uri == uri }

    @Test
    fun stoppingWaitsForTheWriteUnderWay() = runBlocking {
        updateUnderWay()
        val stopping = launch(Dispatchers.Default) { backups.stopCopy() }
        eventually { backups.target.value == null } // Settings shows it at once
        Thread.sleep(100)
        assertTrue("still writing", stopping.isActive)
        assertTrue("the write keeps its access", hasAccess())
        gate.countDown()
        stopping.join()
        assertNotNull("a whole file", decodeBackup(content))
        val writes = opened.get()
        app.users.markRead(OTHER)
        Thread.sleep(200)
        assertEquals("nothing more is written", writes, opened.get())
        assertNull(backups.target.value)
    }

    @Test
    fun theFileIsWrittenByOneAtATime() = runBlocking {
        updateUnderWay()
        val keeping = launch(Dispatchers.Default) { backups.keepCopy(uri) }
        Thread.sleep(100)
        gate.countDown()
        keeping.join()
        assertEquals(1, mostOpen.get())
        eventually { decodeBackup(content)?.progressOf(ENTRY)?.readAtMillis != null }
    }

    @Test
    fun choosingTheSameFileWhileStoppingKeepsIt() = runBlocking {
        updateUnderWay()
        val stopping = launch(Dispatchers.Default) { backups.stopCopy() }
        eventually { backups.target.value == null }
        val keeping = launch(Dispatchers.Default) { backups.keepCopy(uri) }
        Thread.sleep(100)
        gate.countDown()
        stopping.join()
        keeping.join()
        assertEquals(uri.toString(), backups.target.value?.uri)
        assertTrue("the app can still write it", hasAccess())
    }

    private companion object {
        const val OTHER = "1893-05-04-jonathan_harker-01"
        const val ENTRY = "1893-05-03-jonathan_harker-01"
    }
}
