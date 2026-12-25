package com.jensen.draculanightbynight.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jensen.draculanightbynight.content.Dates
import com.jensen.draculanightbynight.content.typeLabel
import com.jensen.draculanightbynight.reader.OpenPlace
import com.jensen.draculanightbynight.ui.BackButton
import com.jensen.draculanightbynight.ui.notSpoken

/** Finds words in the entries that can be read already, and opens one where they are (#201). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(viewModel: SearchViewModel, onBack: () -> Unit, onOpen: (id: String, place: OpenPlace) -> Unit) {
    val found by viewModel.found.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Search", Modifier.semantics { heading() }) }, navigationIcon = { BackButton(onBack) })
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            SearchField(viewModel)
            val entries = found.entries
            // Said by TalkBack as it changes, since the results appear away from the field.
            Text(
                summary(entries),
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
            LazyColumn(Modifier.fillMaxSize()) {
                entries.orEmpty().forEach { entry ->
                    item(key = entry.row.id) { EntryHeading(entry) }
                    items(entry.places, key = { "${entry.row.id}:${it.block}" }) { place ->
                        Place(place) { onOpen(entry.row.id, OpenPlace(place.block, place.permille)) }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

/** What the search came to: a hint before there is anything to search for (null), else how much was found. */
internal fun summary(entries: List<FoundEntry>?): String {
    if (entries == null) return "Find a name, a place or a few words in the entries you can already read."
    if (entries.isEmpty()) return "Nothing found in the entries you can already read."
    val places = entries.sumOf { it.places.size }
    return "$places ${if (places == 1) "place" else "places"} in ${entries.size} ${if (entries.size == 1) "entry" else "entries"}"
}

@Composable
private fun SearchField(viewModel: SearchViewModel) {
    // The field keeps its own text: one that waited for the saved state to come round could drop letters typed quickly.
    var text by rememberSaveable { mutableStateOf(viewModel.query.value) }
    fun type(typed: String) {
        text = typed
        viewModel.type(typed)
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Ready to type in on opening, but not on coming back from a result.
    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    // Filled, not outlined: the focus ring (#113) runs along the edge, where an outlined field has its label.
    TextField(
        value = text,
        onValueChange = ::type,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
        label = { Text("Words to find") },
        singleLine = true,
        // Results come while typing; Search only puts the keyboard away, so they have the screen.
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        trailingIcon = if (text.isEmpty()) null else {
            {
                IconButton(
                    onClick = { type(""); focus.requestFocus() },
                    modifier = Modifier.semantics { contentDescription = "Clear" },
                ) { Text("✕", Modifier.notSpoken()) }
            }
        },
    )
}

@Composable
private fun EntryHeading(entry: FoundEntry) {
    val row = entry.row
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() }) {
        // The preface has no date of its own (#190).
        if (row.timeLabel.isNotEmpty()) {
            Text("${entry.date.format(Dates.DAY)}, ${row.timeLabel}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Text("${row.authorName} · ${typeLabel(row.type)}", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Place(place: FoundPlace, onOpen: () -> Unit) {
    val style = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Read from here", onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp),
        Alignment.CenterStart,
    ) {
        Text(
            buildAnnotatedString {
                append(place.snippet)
                addStyle(style, place.match.first, place.match.last + 1)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
