package com.jensen.draculanightbynight.timeline

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.jensen.draculanightbynight.domain.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** Changing the mode later offers what Welcome did: the same order, each with what it means (#224). */
@RunWith(RobolectricTestRunner::class)
class ModeDialogTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 10, 14)
    private var chosen: ReadingMode? = null

    private fun show(current: ReadingMode) =
        compose.setContent { ModeDialog(current, today, calendarArrived = 0, total = 0, onDismiss = {}, onChoose = { chosen = it }) }

    @Test fun theModesComeInWelcomesOrderWithTheirMeaning() {
        show(ReadingMode.Free)
        val options = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].map { it.text } }
        assertEquals(
            listOf(
                listOf("In the same tempo", "Today is 3 May: entries arrive with the story's own gaps between them."),
                listOf("On the actual days", "Each entry arrives on its own date, 3 May – 6 November 2026."),
                listOf("Read freely", "Every entry, now. They follow the dates, not the order of the printed book."),
            ),
            options,
        )
    }

    @Test fun theCurrentModeIsSelectedAndDescribedAsItIs() {
        show(ReadingMode.SameTempo(LocalDate.of(2026, 9, 1)))
        compose.onNode(hasText("3 May was 1 September", substring = true)).assertIsSelected()
    }

    @Test fun chooseTakesTheSelectedMode() {
        show(ReadingMode.Free)
        compose.onNodeWithText("On the actual days").performClick()
        compose.onNodeWithText("Choose").performClick()
        assertEquals(ReadingMode.Calendar(2026), chosen)
    }
}
