package com.jensen.draculanightbynight.welcome

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jensen.draculanightbynight.AppContainer
import com.jensen.draculanightbynight.domain.ReadingMode
import com.jensen.draculanightbynight.user.OpenedBackup
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WelcomeViewModel(private val app: AppContainer) : ViewModel() {
    val state: StateFlow<WelcomeState?> = combine(
        flow { emit(app.stories.story()) }, app.time.ticks(), app.users.state, app.backups.target,
    ) { story, now, user, copy ->
        buildWelcome(story, now, if (user.saveLost) lostSaveNote(copy?.let { it.name ?: "Your copy" }) else null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Begin: saves the choices, then [onDone] leaves the Welcome screen. */
    private var beginning = false

    fun begin(mode: ReadingMode, notify: Boolean, onDone: () -> Unit) {
        // A double tap on Begin starts once. The guard clears when Begin has finished: if the app left the
        // screen just then, MainActivity skips the navigation, and Begin must work again on return.
        if (beginning) return
        beginning = true
        viewModelScope.launch {
            try {
                app.users.completeOnboarding(mode, notify)
                onDone()
            } finally {
                beginning = false
            }
        }
    }

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Why a file couldn't be loaded, for the snackbar. */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun message(text: String) {
        _messages.tryEmit(text)
    }

    /**
     * Carries on the reading saved in the file at [uri] instead of beginning one (#234). There is nothing here yet to
     * replace, so it doesn't ask. [onLoaded] hears whether that reader wants notifications: this phone may not allow them.
     */
    fun load(uri: Uri, onLoaded: (notify: Boolean) -> Unit) {
        if (beginning) return
        beginning = true
        viewModelScope.launch {
            try {
                when (val opened = app.backups.open(uri)) {
                    is OpenedBackup.Refused -> _messages.emit(opened.why)
                    is OpenedBackup.Reading -> {
                        app.users.restore(opened.state)
                        onLoaded(opened.state.notify)
                    }
                }
            } finally {
                beginning = false
            }
        }
    }

    /** Android's answer about notifications may call for a fresh alarm. */
    fun recheckNotifications() {
        app.scope.launch { app.notifier.reschedule() }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
