package com.jensen.draculanightbynight.user

import androidx.datastore.core.FileStorage
import androidx.datastore.core.Storage
import androidx.datastore.core.StorageConnection
import androidx.datastore.core.WriteScope
import kotlinx.coroutines.delay
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException

/** The app's own storage in the folder [files], for a test's [com.jensen.draculanightbynight.AppContainer]. */
fun testStorage(files: File): Storage<UserState> = RetryingStorage(FileStorage(UserStateSerializer) { File(files, "user_state.json") })

/**
 * [storage] for tests on Windows, which refuses to replace a file while anything has it open, a virus scanner included.
 * The old file is untouched then, so the save is simply made again. Android and Linux never refuse.
 */
class RetryingStorage<T>(private val storage: Storage<T>) : Storage<T> {
    override fun createConnection(): StorageConnection<T> {
        val connection = storage.createConnection()
        return object : StorageConnection<T> by connection {
            override suspend fun writeScope(block: suspend WriteScope<T>.() -> Unit) {
                repeat(RETRIES) {
                    try {
                        return connection.writeScope(block)
                    } catch (e: IOException) {
                        if (e.cause !is AccessDeniedException) throw e
                    }
                    delay(RETRY_AFTER_MILLIS)
                }
                connection.writeScope(block)
            }
        }
    }

    private companion object {
        const val RETRIES = 200
        const val RETRY_AFTER_MILLIS = 5L
    }
}
