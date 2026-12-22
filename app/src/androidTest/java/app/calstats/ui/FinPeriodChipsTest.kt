package app.calstats.ui

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinPeriodChipsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun selectingWeekUpdatesSelection() {
        rule.setContent {
            var selected by remember { mutableStateOf(FinPeriod.MONTH) }
            FinPeriodChips(selected) { selected = it }
        }
        rule.onNodeWithText("Неделя").performClick()
        rule.onNodeWithText("Неделя").assertIsSelected()
        rule.onNodeWithText("Месяц").assertIsNotSelected()
    }
}
