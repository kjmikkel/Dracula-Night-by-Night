package com.jensen.draculanightbynight.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jensen.draculanightbynight.content.StoryRepository
import com.jensen.draculanightbynight.user.UserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.ZonedDateTime

/** What was found for [query]; [entries] is null while there is too little to search for. */
data class SearchUi(val query: String, val entries: List<FoundEntry>?)

/** @param ticks the current time and zone, re-emitted as time passes ([com.jensen.draculanightbynight.domain.TimeSource.ticks]). */
class SearchViewModel(
    stories: StoryRepository,
    users: UserRepository,
    ticks: Flow<ZonedDateTime>,
    private val saved: SavedStateHandle,
) : ViewModel() {
    /** What is typed, kept in the saved state so coming back from an entry finds the same results. */
    val query: StateFlow<String> = saved.getStateFlow(KEY_QUERY, "")

    /** Searched off the main thread; a search still running when more is typed is dropped. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val found: StateFlow<SearchUi> =
        combine(flow { emit(StorySearch(stories.story())) }, users.state, ticks, query) { search, user, now, typed ->
            {
                val settings = user.settings
                val entries = if (settings == null || searchWords(typed).length < StorySearch.MIN_QUERY) null
                else search.find(typed, user, settings, now.toInstant(), now.zone)
                SearchUi(typed, entries)
            }
        }.mapLatest { search -> search() }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SearchUi("", null))

    fun type(text: String) {
        saved[KEY_QUERY] = text
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val KEY_QUERY = "query"
    }
}
